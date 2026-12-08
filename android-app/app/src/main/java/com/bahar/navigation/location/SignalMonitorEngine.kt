package com.bahar.navigation.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthCdma
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthWcdma
import android.telephony.ServiceState
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.CellularNetworkType
import com.bahar.navigation.data.local.SignalLevel
import com.bahar.navigation.data.local.SignalSpotEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CellularSignalReading(
    val level: SignalLevel,
    val networkType: CellularNetworkType,
    val rawBars: Int,
    val hasDataConnection: Boolean
)

class SignalMonitorEngine(context: Context) {

    private val appContext = context.applicationContext
    private val telephonyManager =
        appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val sampleMutex = Mutex()
    private var lastSampleTimeMs: Long = 0L
    private var lastSampleLat: Double? = null
    private var lastSampleLon: Double? = null

    fun resetCadence() {
        lastSampleTimeMs = 0L
        lastSampleLat = null
        lastSampleLon = null
    }

    /**
     * Checks cellular/internet availability for messaging (WhatsApp / SMS).
     */
    fun hasAnyMessagingCoverage(): Boolean {
        if (isAirplaneModeOn()) return false
        val hasInternet = hasActiveInternetCapability()
        val hasVoiceOrSmsSignal = readCurrentCellularSignal() != null
        return hasInternet || hasVoiceOrSmsSignal
    }

    fun hasActiveInternetCapability(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }.getOrDefault(false)
    }

    /**
     * Lightweight, battery-safe check every 60 seconds or 250 meters during a trip.
     * Merges with existing Room spots within 150 meters.
     */
    suspend fun sampleAndPersistIfDue(
        lat: Double,
        lon: Double,
        db: AppDatabase,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (lat == 0.0 && lon == 0.0) return false
        return sampleMutex.withLock {
            val prevLat = lastSampleLat
            val prevLon = lastSampleLon
            val timeDue = lastSampleTimeMs == 0L || (nowMs - lastSampleTimeMs) >= SAMPLE_INTERVAL_MS
            val distDue = prevLat == null || prevLon == null ||
                OfflineGpsEngine.distanceMeters(prevLat, prevLon, lat, lon) >= SAMPLE_DISTANCE_METERS

            if (!timeDue && !distDue) return@withLock false

            lastSampleTimeMs = nowMs
            lastSampleLat = lat
            lastSampleLon = lon

            val reading = readCurrentCellularSignal() ?: return@withLock false
            persistMergedSpot(
                db = db,
                lat = lat,
                lon = lon,
                reading = reading,
                nowMs = nowMs
            )
            true
        }
    }

    private suspend fun persistMergedSpot(
        db: AppDatabase,
        lat: Double,
        lon: Double,
        reading: CellularSignalReading,
        nowMs: Long
    ) {
        val dao = db.signalSpotDao()
        val existingSpots = dao.getAll()
        var nearestSpot: SignalSpotEntity? = null
        var nearestDist = Double.MAX_VALUE

        for (spot in existingSpots) {
            val d = OfflineGpsEngine.distanceMeters(spot.latitude, spot.longitude, lat, lon)
            if (d < MERGE_RADIUS_METERS && d < nearestDist) {
                nearestDist = d
                nearestSpot = spot
            }
        }

        if (nearestSpot != null) {
            val keepRecentStronger = (nowMs - nearestSpot.timestampMs) < 30 * 60_000L &&
                nearestSpot.signalLevel.score > reading.level.score
            val mergedLevel = if (keepRecentStronger) nearestSpot.signalLevel else reading.level
            val mergedNet = if (reading.networkType != CellularNetworkType.UNKNOWN) {
                reading.networkType
            } else {
                nearestSpot.networkType
            }
            dao.update(
                nearestSpot.copy(
                    latitude = (nearestSpot.latitude * 0.6) + (lat * 0.4),
                    longitude = (nearestSpot.longitude * 0.6) + (lon * 0.4),
                    signalLevel = mergedLevel,
                    networkType = mergedNet,
                    timestampMs = nowMs
                )
            )
        } else {
            dao.insert(
                SignalSpotEntity(
                    latitude = lat,
                    longitude = lon,
                    signalLevel = reading.level,
                    networkType = reading.networkType,
                    timestampMs = nowMs
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun readCurrentCellularSignal(): CellularSignalReading? {
        if (isAirplaneModeOn()) return null
        val tm = telephonyManager ?: return null

        val simState = runCatching { tm.simState }.getOrDefault(TelephonyManager.SIM_STATE_UNKNOWN)
        if (simState == TelephonyManager.SIM_STATE_ABSENT) return null

        // If ServiceState is readable and explicitly out-of-service / emergency-only, skip
        val serviceStateValue = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                tm.serviceState?.state
            } else {
                null
            }
        }.getOrNull()
        if (serviceStateValue != null && serviceStateValue != ServiceState.STATE_IN_SERVICE) {
            return null
        }

        val hasCellularData = hasCellularTransport()
        var detectedLevelBars = -1
        var detectedType = CellularNetworkType.UNKNOWN

        // 1. Android 9+ (API 28+): TelephonyManager.getSignalStrength() requires no dangerous permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val ss = tm.signalStrength
                if (ss != null) {
                    detectedLevelBars = maxOf(detectedLevelBars, ss.level)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        for (css in ss.cellSignalStrengths) {
                            val type = when (css) {
                                is CellSignalStrengthNr -> CellularNetworkType.NET_5G
                                is CellSignalStrengthLte -> CellularNetworkType.NET_4G
                                is CellSignalStrengthWcdma -> CellularNetworkType.NET_3G
                                is CellSignalStrengthGsm -> CellularNetworkType.NET_2G
                                is CellSignalStrengthCdma -> CellularNetworkType.NET_3G
                                else -> CellularNetworkType.UNKNOWN
                            }
                            if (type != CellularNetworkType.UNKNOWN) {
                                detectedType = type
                            }
                            detectedLevelBars = maxOf(detectedLevelBars, css.level)
                        }
                    }
                }
            }
        }

        // 2. Fallback / Supplement via registered CellInfo (API 24..35, guarded by ACCESS_FINE_LOCATION)
        val hasFineLocation = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFineLocation && (detectedLevelBars <= 0 || detectedType == CellularNetworkType.UNKNOWN)) {
            runCatching {
                val cells: List<CellInfo>? = tm.allCellInfo
                if (cells != null) {
                    for (cell in cells) {
                        if (!cell.isRegistered) continue
                        val (bars, netType) = extractCellInfoSignal(cell)
                        if (bars > detectedLevelBars) {
                            detectedLevelBars = bars
                        }
                        if (detectedType == CellularNetworkType.UNKNOWN && netType != CellularNetworkType.UNKNOWN) {
                            detectedType = netType
                        }
                    }
                }
            }
        }

        // 3. Fallback dataNetworkType (safe on < API 30 or when READ_PHONE_STATE is present)
        if (detectedType == CellularNetworkType.UNKNOWN) {
            val canReadDataType = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.READ_PHONE_STATE
                ) == PackageManager.PERMISSION_GRANTED
            if (canReadDataType) {
                runCatching {
                    detectedType = mapNetworkTypeInt(tm.dataNetworkType)
                }
            }
        }

        // Check operator name as an extra guard against invalid/dead registration when no bars exist
        val operatorName = runCatching { tm.networkOperatorName.orEmpty() }.getOrDefault("")
        val hasValidSignal = detectedLevelBars >= 1 || (hasCellularData && operatorName.isNotBlank())
        if (!hasValidSignal) return null

        val normalizedBars = detectedLevelBars.coerceAtLeast(if (hasCellularData) 1 else 0)
        val level = when {
            normalizedBars >= 3 -> SignalLevel.STRONG
            normalizedBars == 2 -> SignalLevel.MEDIUM
            else -> SignalLevel.WEAK
        }

        return CellularSignalReading(
            level = level,
            networkType = detectedType,
            rawBars = normalizedBars,
            hasDataConnection = hasCellularData
        )
    }

    private fun extractCellInfoSignal(cell: CellInfo): Pair<Int, CellularNetworkType> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr) {
            return cell.cellSignalStrength.level to CellularNetworkType.NET_5G
        }
        return when (cell) {
            is CellInfoLte -> cell.cellSignalStrength.level to CellularNetworkType.NET_4G
            is CellInfoWcdma -> cell.cellSignalStrength.level to CellularNetworkType.NET_3G
            is CellInfoGsm -> cell.cellSignalStrength.level to CellularNetworkType.NET_2G
            is CellInfoCdma -> cell.cellSignalStrength.level to CellularNetworkType.NET_3G
            else -> 0 to CellularNetworkType.UNKNOWN
        }
    }

    @Suppress("DEPRECATION")
    private fun mapNetworkTypeInt(networkType: Int): CellularNetworkType {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            networkType == TelephonyManager.NETWORK_TYPE_NR
        ) {
            return CellularNetworkType.NET_5G
        }
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_LTE -> CellularNetworkType.NET_4G
            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A,
            TelephonyManager.NETWORK_TYPE_EVDO_B,
            TelephonyManager.NETWORK_TYPE_EHRPD -> CellularNetworkType.NET_3G
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT,
            TelephonyManager.NETWORK_TYPE_IDEN -> CellularNetworkType.NET_2G
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    when (networkType) {
                        TelephonyManager.NETWORK_TYPE_TD_SCDMA -> CellularNetworkType.NET_3G
                        TelephonyManager.NETWORK_TYPE_GSM -> CellularNetworkType.NET_2G
                        else -> CellularNetworkType.UNKNOWN
                    }
                } else {
                    CellularNetworkType.UNKNOWN
                }
            }
        }
    }

    private fun hasCellularTransport(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val active = cm.activeNetwork
            val activeCaps = active?.let { cm.getNetworkCapabilities(it) }
            if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) {
                return@runCatching true
            }
            @Suppress("DEPRECATION")
            val allNets = cm.allNetworks
            var found = false
            for (net in allNets) {
                val caps = cm.getNetworkCapabilities(net)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) {
                    found = true
                }
            }
            found
        }.getOrDefault(false)
    }

    private fun isAirplaneModeOn(): Boolean {
        return runCatching {
            Settings.Global.getInt(
                appContext.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) != 0
        }.getOrDefault(false)
    }

    companion object {
        const val SAMPLE_INTERVAL_MS = 60_000L
        const val SAMPLE_DISTANCE_METERS = 250.0
        const val MERGE_RADIUS_METERS = 150.0
    }
}
