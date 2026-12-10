package com.bahar.navigation.maps

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

object LocalMapStyles {
    private const val TAG = "BaharLocalStyles"

    fun buildOsmSeamarkStyleJson(isNightAmoled: Boolean): String {
        val bgColor = if (isNightAmoled) "#041224" else "#CFE8F7"
        val osmPaint = if (isNightAmoled) {
            """
            "paint": {
              "raster-brightness-max": 0.58,
              "raster-contrast": 0.12,
              "raster-saturation": -0.25
            }
            """.trimIndent()
        } else {
            """
            "paint": {
              "raster-opacity": 1.0
            }
            """.trimIndent()
        }

        return """
            {
              "version": 8,
              "name": "BaharLocalOSMSeaMap",
              "sources": {
                "osm_raster": {
                  "type": "raster",
                  "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
                  "tileSize": 256,
                  "maxzoom": 18,
                  "attribution": "© OpenStreetMap"
                },
                "openseamap_seamarks": {
                  "type": "raster",
                  "tiles": ["https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"],
                  "tileSize": 256,
                  "maxzoom": 18,
                  "attribution": "© OpenSeaMap"
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "$bgColor" }
                },
                {
                  "id": "osm_raster_layer",
                  "type": "raster",
                  "source": "osm_raster",
                  $osmPaint
                },
                {
                  "id": "openseamap_layer",
                  "type": "raster",
                  "source": "openseamap_seamarks",
                  "paint": { "raster-opacity": 0.95 }
                }
              ]
            }
        """.trimIndent()
    }

    fun ensureOfflineStyleFileUrl(context: Context, isNightAmoled: Boolean): String {
        val fileName = if (isNightAmoled) "bahar_osm_seamark_night.json" else "bahar_osm_seamark_day.json"
        val styleFile = File(context.applicationContext.filesDir, fileName)
        val json = buildOsmSeamarkStyleJson(isNightAmoled)
        runCatching {
            val current = if (styleFile.exists()) styleFile.readText(Charsets.UTF_8) else null
            if (current != json) {
                styleFile.writeText(json, Charsets.UTF_8)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed writing local style JSON: ${err.message}", err)
        }
        return Uri.fromFile(styleFile).toString()
    }

    enum class ChartFormat {
        MBTILES,
        PMTILES,
        UNKNOWN
    }

    /**
     * Checks only the first 16 bytes (Magic Header) of the copied local file:
     * - Valid .mbtiles starts with "SQLite format 3"
     * - Valid .pmtiles starts with "PMTiles"
     */
    fun detectChartFormat(file: File): ChartFormat {
        if (!file.exists() || file.length() < 16L) return ChartFormat.UNKNOWN
        return runCatching {
            val header = ByteArray(16)
            RandomAccessFile(file, "r").use { raf ->
                val read = raf.read(header)
                if (read < 7) return@runCatching ChartFormat.UNKNOWN
            }
            val headerAscii = String(header, Charsets.US_ASCII)
            when {
                headerAscii.startsWith("SQLite format 3") -> ChartFormat.MBTILES
                headerAscii.startsWith("PMTiles") -> ChartFormat.PMTILES
                else -> ChartFormat.UNKNOWN
            }
        }.getOrDefault(ChartFormat.UNKNOWN)
    }

    fun isValidLocalChartFile(file: File?): Boolean {
        if (file == null || !file.exists() || file.length() < 16L) return false
        return when (detectChartFormat(file)) {
            ChartFormat.MBTILES -> isReadableMbtiles(file)
            ChartFormat.PMTILES -> LocalTileServer.isValidPmtiles(file)
            ChartFormat.UNKNOWN -> false
        }
    }

    private fun openSqliteSafely(file: File): SQLiteDatabase {
        return try {
            SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
        } catch (readOnlyErr: Exception) {
            Log.w(TAG, "Read-only SQLite open failed for ${file.name}, retrying read-write: ${readOnlyErr.message}")
            SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
        }
    }

    private fun isReadableMbtiles(file: File): Boolean {
        return runCatching {
            openSqliteSafely(file).use { db ->
                // Support both standard `tiles` table AND deduplicated `tiles` VIEW (e.g. Tippecanoe/TileMill)
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type IN ('table', 'view') AND name IN ('tiles', 'map', 'images') LIMIT 1",
                    null
                ).use { cursor ->
                    cursor.moveToFirst()
                }
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed opening MBTiles SQLite file ${file.name}: ${err.message}", err)
        }.getOrDefault(false)
    }

    data class MbtilesMeta(
        val isVectorPbf: Boolean,
        val centerLat: Double?,
        val centerLon: Double?,
        val centerZoom: Double?,
        val vectorLayerIds: List<String>
    )

    fun inspectMbtiles(file: File): MbtilesMeta {
        var format = ""
        var centerLat: Double? = null
        var centerLon: Double? = null
        var centerZoom: Double? = null
        val vectorLayers = mutableListOf<String>()
        var sniffedIsRaster: Boolean? = null

        runCatching {
            openSqliteSafely(file).use { db ->
                runCatching {
                    db.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                        while (cursor.moveToNext()) {
                            val key = cursor.getString(0)?.lowercase() ?: continue
                            val value = cursor.getString(1) ?: continue
                            when (key) {
                                "format" -> format = value.lowercase().trim()
                                "center" -> {
                                    val parts = value.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                                    if (parts.size >= 2) {
                                        centerLon = parts[0]
                                        centerLat = parts[1]
                                        if (parts.size >= 3) centerZoom = parts[2]
                                    }
                                }
                                "bounds" -> if (centerLat == null || centerLon == null) {
                                    val b = value.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                                    if (b.size == 4) {
                                        centerLon = (b[0] + b[2]) / 2.0
                                        centerLat = (b[1] + b[3]) / 2.0
                                    }
                                }
                                "json" -> {
                                    runCatching {
                                        val obj = JSONObject(value)
                                        val arr = obj.optJSONArray("vector_layers")
                                        if (arr != null) {
                                            for (i in 0 until arr.length()) {
                                                val id = arr.optJSONObject(i)?.optString("id")
                                                if (!id.isNullOrBlank()) vectorLayers.add(id)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // If `metadata` omitted `format`, sniff the first tile blob directly
                if (format.isBlank()) {
                    runCatching {
                        db.rawQuery("SELECT tile_data FROM tiles LIMIT 1", null).use { cursor ->
                            if (cursor.moveToFirst()) {
                                val blob = cursor.getBlob(0)
                                if (blob != null && blob.size >= 4) {
                                    val isPng = blob[0] == 0x89.toByte() && blob[1] == 0x50.toByte() && blob[2] == 0x4E.toByte() && blob[3] == 0x47.toByte()
                                    val isJpg = blob[0] == 0xFF.toByte() && blob[1] == 0xD8.toByte() && blob[2] == 0xFF.toByte()
                                    val isWebp = blob.size >= 12 &&
                                        blob[0] == 'R'.code.toByte() && blob[1] == 'I'.code.toByte() &&
                                        blob[2] == 'F'.code.toByte() && blob[3] == 'F'.code.toByte()
                                    sniffedIsRaster = (isPng || isJpg || isWebp)
                                }
                            }
                        }
                    }
                }
            }
        }

        val isVector = when {
            format == "pbf" || format == "mvt" -> true
            format in setOf("png", "jpg", "jpeg", "webp") -> false
            sniffedIsRaster != null -> !sniffedIsRaster!!
            else -> false
        }

        return MbtilesMeta(
            isVectorPbf = isVector,
            centerLat = centerLat,
            centerLon = centerLon,
            centerZoom = centerZoom,
            vectorLayerIds = vectorLayers
        )
    }

    fun getChartCenter(file: File): Triple<Double, Double, Double>? {
        return when (detectChartFormat(file)) {
            ChartFormat.MBTILES -> {
                val meta = inspectMbtiles(file)
                val lat = meta.centerLat ?: return null
                val lon = meta.centerLon ?: return null
                if (lat == 0.0 && lon == 0.0) return null
                Triple(lat, lon, (meta.centerZoom ?: 10.0).coerceIn(3.0, 15.0))
            }
            ChartFormat.PMTILES -> {
                val info = LocalTileServer.registerPmtiles(file) ?: return null
                if (info.centerLat == 0.0 && info.centerLon == 0.0) return null
                Triple(info.centerLat, info.centerLon, info.centerZoom.coerceIn(3.0, 15.0))
            }
            ChartFormat.UNKNOWN -> null
        }
    }

    fun buildLocalChartStyleJson(chartFile: File, isNightAmoled: Boolean): String {
        val bgColor = if (isNightAmoled) "#041224" else "#CFE8F7"
        return when (detectChartFormat(chartFile)) {
            ChartFormat.MBTILES -> {
                val meta = inspectMbtiles(chartFile)
                val mbtilesUri = "mbtiles://${chartFile.absolutePath}"
                if (meta.isVectorPbf) {
                    buildVectorTileStyleJson(
                        sourceId = "offline_mbtiles_vec",
                        tileJsonOrTilesUrl = mbtilesUri,
                        isTileJsonUrl = true,
                        vectorLayerIds = meta.vectorLayerIds,
                        isNightAmoled = isNightAmoled
                    )
                } else {
                    """
                    {
                      "version": 8,
                      "name": "BaharOfflineMBTilesRaster",
                      "sources": {
                        "offline_sea": {
                          "type": "raster",
                          "url": "$mbtilesUri",
                          "tileSize": 256
                        }
                      },
                      "layers": [
                        { "id": "bg", "type": "background", "paint": { "background-color": "$bgColor" } },
                        { "id": "sea_tiles", "type": "raster", "source": "offline_sea" }
                      ]
                    }
                    """.trimIndent()
                }
            }
            ChartFormat.PMTILES -> {
                val info = LocalTileServer.registerPmtiles(chartFile)
                if (info == null) {
                    buildOsmSeamarkStyleJson(isNightAmoled)
                } else if (info.isVector) {
                    buildVectorTileStyleJson(
                        sourceId = "offline_pmtiles_vec",
                        tileJsonOrTilesUrl = info.tileJsonUrl,
                        isTileJsonUrl = true,
                        vectorLayerIds = info.vectorLayerIds,
                        isNightAmoled = isNightAmoled
                    )
                } else {
                    """
                    {
                      "version": 8,
                      "name": "BaharOfflinePMTilesRaster",
                      "sources": {
                        "offline_pmtiles_raster": {
                          "type": "raster",
                          "url": "${info.tileJsonUrl}",
                          "tileSize": 256
                        }
                      },
                      "layers": [
                        { "id": "bg", "type": "background", "paint": { "background-color": "$bgColor" } },
                        { "id": "pmtiles_raster_layer", "type": "raster", "source": "offline_pmtiles_raster" }
                      ]
                    }
                    """.trimIndent()
                }
            }
            ChartFormat.UNKNOWN -> buildOsmSeamarkStyleJson(isNightAmoled)
        }
    }

    private fun buildVectorTileStyleJson(
        sourceId: String,
        tileJsonOrTilesUrl: String,
        isTileJsonUrl: Boolean,
        vectorLayerIds: List<String>,
        isNightAmoled: Boolean
    ): String {
        val bgColor = if (isNightAmoled) "#041224" else "#D8ECF8"
        val earthColor = if (isNightAmoled) "#112233" else "#EFE9DF"
        val waterColor = if (isNightAmoled) "#061D38" else "#A9D5F2"
        val roadColor = if (isNightAmoled) "#334E68" else "#D6C5B3"
        val boundaryColor = if (isNightAmoled) "#486581" else "#9FB3C8"
        val buildingColor = if (isNightAmoled) "#1B2E44" else "#DDD4C6"
        val pointColor = if (isNightAmoled) "#38BDF8" else "#0284C7"

        val candidateLayers = if (vectorLayerIds.isNotEmpty()) {
            vectorLayerIds
        } else {
            listOf("earth", "land", "landcover", "landuse", "water", "waterway", "ocean", "roads", "transportation", "boundaries", "boundary", "buildings", "places", "place")
        }

        val layersJson = JSONArray()
        layersJson.put(
            JSONObject().apply {
                put("id", "bg")
                put("type", "background")
                put("paint", JSONObject().put("background-color", bgColor))
            }
        )

        val addedIds = mutableSetOf<String>()
        fun addUniqueLayer(layer: JSONObject) {
            val id = layer.getString("id")
            if (addedIds.add(id)) {
                layersJson.put(layer)
            }
        }

        for (srcLayer in candidateLayers) {
            val lower = srcLayer.lowercase()
            when {
                lower.contains("earth") || lower == "land" || lower.contains("landcover") || lower.contains("landuse") || lower.contains("park") || lower.contains("natural") -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_fill_$srcLayer")
                            put("type", "fill")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put("paint", JSONObject().put("fill-color", earthColor))
                        }
                    )
                }
                lower.contains("water") || lower.contains("ocean") || lower.contains("sea") || lower.contains("depth") || lower.contains("bathymetry") -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_water_$srcLayer")
                            put("type", "fill")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put("paint", JSONObject().put("fill-color", waterColor))
                        }
                    )
                }
                lower.contains("build") -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_bld_$srcLayer")
                            put("type", "fill")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put("paint", JSONObject().put("fill-color", buildingColor))
                        }
                    )
                }
                lower.contains("road") || lower.contains("transport") || lower.contains("ferry") || lower.contains("rail") -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_line_$srcLayer")
                            put("type", "line")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put(
                                "paint",
                                JSONObject()
                                    .put("line-color", roadColor)
                                    .put("line-width", 1.2)
                            )
                        }
                    )
                }
                lower.contains("bound") || lower.contains("coast") || lower.contains("contour") -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_bound_$srcLayer")
                            put("type", "line")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put(
                                "paint",
                                JSONObject()
                                    .put("line-color", boundaryColor)
                                    .put("line-width", 1.4)
                            )
                        }
                    )
                }
                lower.contains("place") || lower.contains("poi") || lower.contains("physical_point") || lower.contains("seamark") || lower.contains("beacon") -> {
                    // Render as circle offline (no remote glyphs PBF dependency)
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_point_$srcLayer")
                            put("type", "circle")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put(
                                "paint",
                                JSONObject()
                                    .put("circle-color", pointColor)
                                    .put("circle-radius", 3.5)
                                    .put("circle-stroke-color", bgColor)
                                    .put("circle-stroke-width", 1.0)
                            )
                        }
                    )
                }
                else -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_generic_line_$srcLayer")
                            put("type", "line")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put(
                                "paint",
                                JSONObject()
                                    .put("line-color", boundaryColor)
                                    .put("line-width", 1.0)
                            )
                        }
                    )
                }
            }
        }

        val sourceObj = JSONObject().apply {
            put("type", "vector")
            if (isTileJsonUrl) {
                put("url", tileJsonOrTilesUrl)
            } else {
                put("tiles", JSONArray().put(tileJsonOrTilesUrl))
            }
        }

        return JSONObject().apply {
            put("version", 8)
            put("name", "BaharOfflineVectorChart")
            put("sources", JSONObject().put(sourceId, sourceObj))
            put("layers", layersJson)
        }.toString()
    }
}

enum class MarineMapLayerMode(
    val labelAr: String,
    val iconEmoji: String,
    val baseTileUrl: String,
    val maxZoom: Int
) {
    SATELLITE_MARINE(
        "قمر صناعي بحري",
        "🛰️",
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        18
    ),
    MAGELLAN_DAYLIGHT(
        "خريطة ماجلان (نهارية)",
        "🧭",
        "https://tiles.openfreemap.org/planet",
        16
    ),
    OCEAN_BATHYMETRY(
        "أعماق البحار",
        "🌊",
        "https://server.arcgisonline.com/ArcGIS/rest/services/Ocean/World_Ocean_Base/MapServer/tile/{z}/{y}/{x}",
        10
    ),
    COAST_OSM(
        "السواحل والمدن",
        "🗺️",
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        18
    )
}

fun buildMarineLayerStyleJson(
    mode: MarineMapLayerMode,
    isNightAmoled: Boolean,
    useVectorLabelsFallback: Boolean = false
): String {
    if (mode == MarineMapLayerMode.MAGELLAN_DAYLIGHT) {
        return buildMagellanDaylightStyleJson()
    }
    val bgColor = if (isNightAmoled) "#041224" else "#CFE8F7"
    val supportsMarineLabels = mode == MarineMapLayerMode.SATELLITE_MARINE ||
        mode == MarineMapLayerMode.OCEAN_BATHYMETRY

    val sources = JSONObject().apply {
        put(
            "marine_base_raster",
            JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().put(mode.baseTileUrl))
                put("tileSize", 256)
                put("maxzoom", mode.maxZoom)
            }
        )
        put(
            "openseamap_seamarks",
            JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().put("https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"))
                put("tileSize", 256)
                put("maxzoom", 18)
            }
        )
        if (supportsMarineLabels) {
            put(
                "esri_reference_labels",
                JSONObject().apply {
                    put("type", "raster")
                    put(
                        "tiles",
                        JSONArray().put(
                            "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"
                        )
                    )
                    put("tileSize", 256)
                    put("maxzoom", 16)
                }
            )
            if (!useVectorLabelsFallback) {
                put(
                    "openfreemap_planet",
                    JSONObject().apply {
                        put("type", "vector")
                        put("url", "https://tiles.openfreemap.org/planet")
                    }
                )
            }
        }
    }

    val basePaint = JSONObject().apply {
        when (mode) {
            MarineMapLayerMode.SATELLITE_MARINE -> {
                put("raster-opacity", 1.0)
                if (isNightAmoled) {
                    put("raster-contrast", 0.22)
                    put("raster-saturation", 0.10)
                    put("raster-brightness-max", 0.78)
                } else {
                    // Crisp contrast & saturation boost reveals shallow reefs, sandbars & shoals clearly
                    put("raster-contrast", 0.24)
                    put("raster-saturation", 0.22)
                    put("raster-brightness-min", 0.02)
                    put("raster-brightness-max", 1.0)
                }
            }
            MarineMapLayerMode.OCEAN_BATHYMETRY -> {
                put("raster-opacity", 1.0)
                if (isNightAmoled) {
                    put("raster-brightness-max", 0.65)
                    put("raster-contrast", 0.18)
                } else {
                    put("raster-contrast", 0.14)
                }
            }
            MarineMapLayerMode.COAST_OSM -> {
                if (isNightAmoled) {
                    put("raster-brightness-max", 0.58)
                    put("raster-contrast", 0.12)
                    put("raster-saturation", -0.25)
                } else {
                    put("raster-opacity", 1.0)
                }
            }
            MarineMapLayerMode.MAGELLAN_DAYLIGHT -> Unit
        }
    }

    val layers = JSONArray().apply {
        put(
            JSONObject().apply {
                put("id", "bg")
                put("type", "background")
                put("paint", JSONObject().put("background-color", bgColor))
            }
        )
        put(
            JSONObject().apply {
                put("id", "marine_base_layer")
                put("type", "raster")
                put("source", "marine_base_raster")
                put("paint", basePaint)
            }
        )
        if (supportsMarineLabels) {
            put(
                JSONObject().apply {
                    put("id", "esri_reference_fallback_layer")
                    put("type", "raster")
                    put("source", "esri_reference_labels")
                    put(
                        "layout",
                        JSONObject().put(
                            "visibility",
                            if (useVectorLabelsFallback) "visible" else "none"
                        )
                    )
                    put("paint", JSONObject().put("raster-opacity", 0.94))
                }
            )
        }
        put(
            JSONObject().apply {
                put("id", "openseamap_layer")
                put("type", "raster")
                put("source", "openseamap_seamarks")
                put("paint", JSONObject().put("raster-opacity", 0.98))
            }
        )

        if (supportsMarineLabels && !useVectorLabelsFallback) {
            val arabicNameCoalesce = JSONArray().apply {
                put("coalesce")
                put(JSONArray().put("get").put("name:ar"))
                put(JSONArray().put("get").put("name"))
            }
            val labelPaint = JSONObject().apply {
                put("text-color", "#FFFFFF")
                put("text-halo-color", "#000000")
                put("text-halo-width", 1.5)
            }

            // 1. Seas, oceans, bays, gulfs & straits
            put(
                JSONObject().apply {
                    put("id", "ofm_marine_water_labels")
                    put("type", "symbol")
                    put("source", "openfreemap_planet")
                    put("source-layer", "water_name")
                    put("minzoom", 2)
                    put(
                        "filter",
                        JSONArray().apply {
                            put("any")
                            put(JSONArray().put("!").put(JSONArray().put("has").put("class")))
                            put(
                                JSONArray().apply {
                                    put("in")
                                    put(JSONArray().put("get").put("class"))
                                    put(
                                        JSONArray().apply {
                                            put("literal")
                                            put(
                                                JSONArray()
                                                    .put("ocean")
                                                    .put("sea")
                                                    .put("bay")
                                                    .put("gulf")
                                                    .put("strait")
                                                    .put("lagoon")
                                                    .put("lake")
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    )
                    put(
                        "layout",
                        JSONObject().apply {
                            put("text-field", arabicNameCoalesce)
                            put("text-font", JSONArray().put("Noto Sans Regular"))
                            put(
                                "text-size",
                                JSONArray().apply {
                                    put("interpolate")
                                    put(JSONArray().put("linear"))
                                    put(JSONArray().put("zoom"))
                                    put(3); put(13)
                                    put(8); put(16)
                                    put(12); put(18)
                                }
                            )
                            put("text-max-width", 8)
                            put("text-padding", 4)
                        }
                    )
                    put("paint", labelPaint)
                }
            )

            // 2. Cities, towns, villages & islands
            put(
                JSONObject().apply {
                    put("id", "ofm_marine_place_labels")
                    put("type", "symbol")
                    put("source", "openfreemap_planet")
                    put("source-layer", "place")
                    put("minzoom", 4)
                    put(
                        "filter",
                        JSONArray().apply {
                            put("in")
                            put(JSONArray().put("get").put("class"))
                            put(
                                JSONArray().apply {
                                    put("literal")
                                    put(
                                        JSONArray()
                                            .put("city")
                                            .put("town")
                                            .put("village")
                                            .put("island")
                                            .put("islet")
                                            .put("archipelago")
                                    )
                                }
                            )
                        }
                    )
                    put(
                        "layout",
                        JSONObject().apply {
                            put("text-field", arabicNameCoalesce)
                            put("text-font", JSONArray().put("Noto Sans Regular"))
                            put(
                                "text-size",
                                JSONArray().apply {
                                    put("interpolate")
                                    put(JSONArray().put("linear"))
                                    put(JSONArray().put("zoom"))
                                    put(4); put(11)
                                    put(8); put(14)
                                    put(13); put(17)
                                }
                            )
                            put("text-max-width", 8)
                            put("text-padding", 3)
                        }
                    )
                    put("paint", labelPaint)
                }
            )

            // 3. Ports, harbors & marinas
            put(
                JSONObject().apply {
                    put("id", "ofm_marine_port_labels")
                    put("type", "symbol")
                    put("source", "openfreemap_planet")
                    put("source-layer", "poi")
                    put("minzoom", 9)
                    put(
                        "filter",
                        JSONArray().apply {
                            put("any")
                            put(
                                JSONArray().apply {
                                    put("in")
                                    put(JSONArray().put("get").put("class"))
                                    put(
                                        JSONArray().apply {
                                            put("literal")
                                            put(
                                                JSONArray()
                                                    .put("harbor")
                                                    .put("marina")
                                                    .put("ferry_terminal")
                                                    .put("port")
                                            )
                                        }
                                    )
                                }
                            )
                            put(
                                JSONArray().apply {
                                    put("in")
                                    put(JSONArray().put("get").put("subclass"))
                                    put(
                                        JSONArray().apply {
                                            put("literal")
                                            put(
                                                JSONArray()
                                                    .put("harbour")
                                                    .put("harbor")
                                                    .put("marina")
                                                    .put("dock")
                                                    .put("ferry_terminal")
                                                    .put("slipway")
                                                    .put("pier")
                                                    .put("port")
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    )
                    put(
                        "layout",
                        JSONObject().apply {
                            put("text-field", arabicNameCoalesce)
                            put("text-font", JSONArray().put("Noto Sans Regular"))
                            put(
                                "text-size",
                                JSONArray().apply {
                                    put("interpolate")
                                    put(JSONArray().put("linear"))
                                    put(JSONArray().put("zoom"))
                                    put(9); put(11)
                                    put(13); put(14)
                                    put(16); put(15)
                                }
                            )
                            put("text-max-width", 8)
                            put("text-padding", 2)
                        }
                    )
                    put("paint", labelPaint)
                }
            )
        }
    }

    return JSONObject().apply {
        put("version", 8)
        put("name", "BaharMarineLayerStyle")
        if (supportsMarineLabels) {
            put("glyphs", "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf")
        }
        put("sources", sources)
        put("layers", layers)
    }.toString()
}

private fun buildMagellanDaylightStyleJson(): String {
    val arabicNameCoalesce = JSONArray().apply {
        put("coalesce")
        put(JSONArray().put("get").put("name:ar"))
        put(JSONArray().put("get").put("name"))
    }
    val highContrastLabelPaint = JSONObject().apply {
        put("text-color", "#000000")
        put("text-halo-color", "#FFFFFF")
        put("text-halo-width", 2.5)
        put("text-halo-blur", 0.3)
    }

    val sources = JSONObject().apply {
        put(
            "openfreemap_planet",
            JSONObject().apply {
                put("type", "vector")
                put("url", "https://tiles.openfreemap.org/planet")
            }
        )
        put(
            "openseamap_seamarks",
            JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().put("https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"))
                put("tileSize", 256)
                put("maxzoom", 18)
            }
        )
    }

    val layers = JSONArray().apply {
        // 1. Land & Islands: high-visibility sandy beige/light yellow (#F4E7C5)
        put(
            JSONObject().apply {
                put("id", "magellan_land_bg")
                put("type", "background")
                put("paint", JSONObject().put("background-color", "#F4E7C5"))
            }
        )

        // Subtle landcover / coastal sand & built-up harbor areas without diluting #F4E7C5 contrast
        put(
            JSONObject().apply {
                put("id", "magellan_landcover_sand")
                put("type", "fill")
                put("source", "openfreemap_planet")
                put("source-layer", "landcover")
                put("filter", JSONArray().put("==").put(JSONArray().put("get").put("class")).put("sand"))
                put("paint", JSONObject().put("fill-color", "#F7ECCA").put("fill-opacity", 0.65))
            }
        )
        put(
            JSONObject().apply {
                put("id", "magellan_landuse_urban")
                put("type", "fill")
                put("source", "openfreemap_planet")
                put("source-layer", "landuse")
                put(
                    "filter",
                    JSONArray().apply {
                        put("in")
                        put(JSONArray().put("get").put("class"))
                        put(
                            JSONArray().apply {
                                put("literal")
                                put(JSONArray().put("residential").put("commercial").put("industrial").put("harbour").put("port"))
                            }
                        )
                    }
                )
                put("paint", JSONObject().put("fill-color", "#E6D6AE").put("fill-opacity", 0.65))
            }
        )

        // 2. Sea & Waters: clear sky-cyan (#B8E1FF) for shallow/coastal/bays/inland, deeper blue (#6AB3E8) for open sea
        put(
            JSONObject().apply {
                put("id", "magellan_water_fill")
                put("type", "fill")
                put("source", "openfreemap_planet")
                put("source-layer", "water")
                put(
                    "paint",
                    JSONObject().put(
                        "fill-color",
                        JSONArray().apply {
                            put("match")
                            put(JSONArray().put("get").put("class"))
                            put("ocean"); put("#6EB5EA")
                            put("#B8E1FF")
                        }
                    )
                )
            }
        )
        put(
            JSONObject().apply {
                put("id", "magellan_waterway_lines")
                put("type", "line")
                put("source", "openfreemap_planet")
                put("source-layer", "waterway")
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put(
                    "paint",
                    JSONObject()
                        .put("line-color", "#B8E1FF")
                        .put(
                            "line-width",
                            JSONArray().apply {
                                put("interpolate")
                                put(JSONArray().put("linear"))
                                put(JSONArray().put("zoom"))
                                put(6); put(1.0)
                                put(12); put(2.8)
                                put(16); put(4.5)
                            }
                        )
                )
            }
        )

        // 3. Coastal roads, piers & buildings for port/harbor orientation
        put(
            JSONObject().apply {
                put("id", "magellan_roads")
                put("type", "line")
                put("source", "openfreemap_planet")
                put("source-layer", "transportation")
                put("minzoom", 11)
                put("filter", JSONArray().put("!=").put(JSONArray().put("get").put("class")).put("pier"))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put(
                    "paint",
                    JSONObject()
                        .put("line-color", "#B4A382")
                        .put(
                            "line-width",
                            JSONArray().apply {
                                put("interpolate")
                                put(JSONArray().put("linear"))
                                put(JSONArray().put("zoom"))
                                put(11); put(0.9)
                                put(15); put(2.2)
                            }
                        )
                )
            }
        )
        put(
            JSONObject().apply {
                put("id", "magellan_piers")
                put("type", "line")
                put("source", "openfreemap_planet")
                put("source-layer", "transportation")
                put("minzoom", 11)
                put("filter", JSONArray().put("==").put(JSONArray().put("get").put("class")).put("pier"))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put(
                    "paint",
                    JSONObject()
                        .put("line-color", "#1E293B")
                        .put("line-width", 2.6)
                )
            }
        )
        put(
            JSONObject().apply {
                put("id", "magellan_buildings")
                put("type", "fill")
                put("source", "openfreemap_planet")
                put("source-layer", "building")
                put("minzoom", 14)
                put(
                    "paint",
                    JSONObject()
                        .put("fill-color", "#DFCFA8")
                        .put("fill-outline-color", "#8C7D5E")
                        .put("fill-opacity", 0.78)
                )
            }
        )

        // 4. Thick dark coastline border (#1E293B) around all land & islands
        put(
            JSONObject().apply {
                put("id", "magellan_coastline_border")
                put("type", "line")
                put("source", "openfreemap_planet")
                put("source-layer", "water")
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put(
                    "paint",
                    JSONObject()
                        .put("line-color", "#1E293B")
                        .put(
                            "line-width",
                            JSONArray().apply {
                                put("interpolate")
                                put(JSONArray().put("linear"))
                                put(JSONArray().put("zoom"))
                                put(3); put(1.5)
                                put(8); put(2.5)
                                put(12); put(3.4)
                                put(16); put(4.2)
                            }
                        )
                )
            }
        )

        // Maritime/International borders
        put(
            JSONObject().apply {
                put("id", "magellan_admin_boundaries")
                put("type", "line")
                put("source", "openfreemap_planet")
                put("source-layer", "boundary")
                put("filter", JSONArray().put("==").put(JSONArray().put("get").put("admin_level")).put(2))
                put(
                    "paint",
                    JSONObject()
                        .put("line-color", "#334155")
                        .put("line-width", 1.6)
                        .put("line-dasharray", JSONArray().put(3.0).put(2.0))
                )
            }
        )

        // 5. High-contrast Arabic labels: bold black text with thick 2.5 white halo
        put(
            JSONObject().apply {
                put("id", "magellan_water_labels")
                put("type", "symbol")
                put("source", "openfreemap_planet")
                put("source-layer", "water_name")
                put("minzoom", 2)
                put(
                    "layout",
                    JSONObject().apply {
                        put("text-field", arabicNameCoalesce)
                        put("text-font", JSONArray().put("Noto Sans Bold"))
                        put(
                            "text-size",
                            JSONArray().apply {
                                put("interpolate")
                                put(JSONArray().put("linear"))
                                put(JSONArray().put("zoom"))
                                put(3); put(14)
                                put(8); put(17)
                                put(12); put(20)
                            }
                        )
                        put("text-max-width", 8)
                        put("text-padding", 4)
                    }
                )
                put("paint", highContrastLabelPaint)
            }
        )
        put(
            JSONObject().apply {
                put("id", "magellan_place_labels")
                put("type", "symbol")
                put("source", "openfreemap_planet")
                put("source-layer", "place")
                put("minzoom", 3)
                put(
                    "filter",
                    JSONArray().apply {
                        put("in")
                        put(JSONArray().put("get").put("class"))
                        put(
                            JSONArray().apply {
                                put("literal")
                                put(
                                    JSONArray()
                                        .put("country")
                                        .put("state")
                                        .put("city")
                                        .put("town")
                                        .put("village")
                                        .put("hamlet")
                                        .put("island")
                                        .put("islet")
                                        .put("archipelago")
                                )
                            }
                        )
                    }
                )
                put(
                    "layout",
                    JSONObject().apply {
                        put("text-field", arabicNameCoalesce)
                        put("text-font", JSONArray().put("Noto Sans Bold"))
                        put(
                            "text-size",
                            JSONArray().apply {
                                put("interpolate")
                                put(JSONArray().put("linear"))
                                put(JSONArray().put("zoom"))
                                put(3); put(13)
                                put(8); put(16)
                                put(13); put(19)
                            }
                        )
                        put("text-max-width", 8)
                        put("text-padding", 3)
                    }
                )
                put("paint", highContrastLabelPaint)
            }
        )
        put(
            JSONObject().apply {
                put("id", "magellan_port_labels")
                put("type", "symbol")
                put("source", "openfreemap_planet")
                put("source-layer", "poi")
                put("minzoom", 8)
                put(
                    "filter",
                    JSONArray().apply {
                        put("any")
                        put(
                            JSONArray().apply {
                                put("in")
                                put(JSONArray().put("get").put("class"))
                                put(
                                    JSONArray().apply {
                                        put("literal")
                                        put(JSONArray().put("harbor").put("marina").put("ferry_terminal").put("port"))
                                    }
                                )
                            }
                        )
                        put(
                            JSONArray().apply {
                                put("in")
                                put(JSONArray().put("get").put("subclass"))
                                put(
                                    JSONArray().apply {
                                        put("literal")
                                        put(
                                            JSONArray()
                                                .put("harbour")
                                                .put("harbor")
                                                .put("marina")
                                                .put("dock")
                                                .put("ferry_terminal")
                                                .put("slipway")
                                                .put("pier")
                                                .put("port")
                                                .put("lighthouse")
                                        )
                                    }
                                )
                            }
                        )
                    }
                )
                put(
                    "layout",
                    JSONObject().apply {
                        put("text-field", arabicNameCoalesce)
                        put("text-font", JSONArray().put("Noto Sans Bold"))
                        put(
                            "text-size",
                            JSONArray().apply {
                                put("interpolate")
                                put(JSONArray().put("linear"))
                                put(JSONArray().put("zoom"))
                                put(8); put(13)
                                put(13); put(15)
                                put(16); put(17)
                            }
                        )
                        put("text-max-width", 8)
                        put("text-padding", 2)
                    }
                )
                put("paint", highContrastLabelPaint)
            }
        )

        // 6. OpenSeaMap seamarks & buoys layer on top
        put(
            JSONObject().apply {
                put("id", "openseamap_layer")
                put("type", "raster")
                put("source", "openseamap_seamarks")
                put("paint", JSONObject().put("raster-opacity", 1.0))
            }
        )
    }

    return JSONObject().apply {
        put("version", 8)
        put("name", "BaharMagellanDaylightStyle")
        put("glyphs", "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf")
        put("sources", sources)
        put("layers", layers)
    }.toString()
}

