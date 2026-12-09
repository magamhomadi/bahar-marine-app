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
                  "maxzoom": 19,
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
    OCEAN_BATHYMETRY(
        "أعماق البحار",
        "🌊",
        "https://server.arcgisonline.com/ArcGIS/rest/services/Ocean/World_Ocean_Base/MapServer/tile/{z}/{y}/{x}",
        16
    ),
    COAST_OSM(
        "السواحل والمدن",
        "🗺️",
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        19
    )
}

fun buildMarineLayerStyleJson(mode: MarineMapLayerMode, isNightAmoled: Boolean): String {
    val bgColor = if (isNightAmoled) "#041224" else "#CFE8F7"
    val baseBrightness = if (isNightAmoled && mode == MarineMapLayerMode.COAST_OSM) {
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
          "name": "BaharMarineLayerStyle",
          "sources": {
            "marine_base_raster": {
              "type": "raster",
              "tiles": ["${mode.baseTileUrl}"],
              "tileSize": 256,
              "maxzoom": ${mode.maxZoom}
            },
            "openseamap_seamarks": {
              "type": "raster",
              "tiles": ["https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"],
              "tileSize": 256,
              "maxzoom": 18
            }
          },
          "layers": [
            {
              "id": "bg",
              "type": "background",
              "paint": { "background-color": "$bgColor" }
            },
            {
              "id": "marine_base_layer",
              "type": "raster",
              "source": "marine_base_raster",
              $baseBrightness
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

