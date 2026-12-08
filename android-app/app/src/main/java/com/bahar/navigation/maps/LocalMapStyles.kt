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

    fun isValidLocalChartFile(file: File?): Boolean {
        if (file == null || !file.exists() || file.length() < 16L) return false
        return when (detectChartFormat(file)) {
            ChartFormat.MBTILES -> isReadableMbtiles(file)
            ChartFormat.PMTILES -> LocalTileServer.isValidPmtiles(file)
            ChartFormat.UNKNOWN -> false
        }
    }

    enum class ChartFormat {
        MBTILES,
        PMTILES,
        UNKNOWN
    }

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

    private fun isReadableMbtiles(file: File): Boolean {
        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name='tiles'",
                    null
                ).use { cursor ->
                    cursor.moveToFirst()
                }
            }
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

        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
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
        }
        return MbtilesMeta(
            isVectorPbf = (format == "pbf"),
            centerLat = centerLat,
            centerLon = centerLon,
            centerZoom = centerZoom,
            vectorLayerIds = vectorLayers
        )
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
        val labelColor = if (isNightAmoled) "#E2E8F0" else "#1E293B"

        val candidateLayers = if (vectorLayerIds.isNotEmpty()) {
            vectorLayerIds
        } else {
            listOf("earth", "land", "landcover", "landuse", "water", "waterway", "roads", "transportation", "boundaries", "boundary", "places", "place")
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
                lower.contains("earth") || lower == "land" || lower.contains("landcover") || lower.contains("landuse") || lower.contains("park") -> {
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
                lower.contains("water") -> {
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
                lower.contains("road") || lower.contains("transport") || lower.contains("ferry") -> {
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
                lower.contains("bound") || lower.contains("coast") -> {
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
                lower.contains("place") || lower.contains("poi") || lower.contains("physical_point") -> {
                    addUniqueLayer(
                        JSONObject().apply {
                            put("id", "vec_label_$srcLayer")
                            put("type", "symbol")
                            put("source", sourceId)
                            put("source-layer", srcLayer)
                            put(
                                "layout",
                                JSONObject()
                                    .put(
                                        "text-field",
                                        JSONArray().put("coalesce").put(JSONArray().put("get").put("name:ar")).put(JSONArray().put("get").put("name"))
                                    )
                                    .put("text-size", 12)
                            )
                            put(
                                "paint",
                                JSONObject()
                                    .put("text-color", labelColor)
                                    .put("text-halo-color", bgColor)
                                    .put("text-halo-width", 1.2)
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
