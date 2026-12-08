package com.bahar.navigation.maps

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/**
 * Lightweight embedded loopback HTTP server (127.0.0.1) for serving local PMTiles v3 archives
 * to MapLibre Native Android, which does not natively resolve `pmtiles://` URIs.
 */
object LocalTileServer {
    private const val TAG = "BaharLocalTileServer"
    private const val PMTILES_HEADER_SIZE = 127

    private const val COMPRESSION_NONE = 1
    private const val COMPRESSION_GZIP = 2

    private const val TILE_TYPE_MVT = 1
    private const val TILE_TYPE_PNG = 2
    private const val TILE_TYPE_JPG = 3
    private const val TILE_TYPE_WEBP = 4
    private const val TILE_TYPE_AVIF = 5

    data class RegisteredArchiveInfo(
        val id: String,
        val tileJsonUrl: String,
        val isVector: Boolean,
        val minZoom: Int,
        val maxZoom: Int,
        val centerLat: Double,
        val centerLon: Double,
        val centerZoom: Double,
        val vectorLayerIds: List<String>
    )

    private data class PmtilesHeader(
        val rootDirOffset: Long,
        val rootDirLength: Long,
        val jsonMetadataOffset: Long,
        val jsonMetadataLength: Long,
        val leafDirsOffset: Long,
        val leafDirsLength: Long,
        val tileDataOffset: Long,
        val tileDataLength: Long,
        val internalCompression: Int,
        val tileCompression: Int,
        val tileType: Int,
        val minZoom: Int,
        val maxZoom: Int,
        val minLon: Double,
        val minLat: Double,
        val maxLon: Double,
        val maxLat: Double,
        val centerZoom: Int,
        val centerLon: Double,
        val centerLat: Double
    )

    private data class DirEntry(
        val tileId: Long,
        val offset: Long,
        val length: Long,
        val runLength: Long
    )

    private class PmtilesReader(val file: File) {
        private val raf = RandomAccessFile(file, "r")
        private val channel: FileChannel = raf.channel
        val header: PmtilesHeader
        private val rootDirectory: List<DirEntry>
        private val leafCache = object : LinkedHashMap<Long, List<DirEntry>>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<DirEntry>>?): Boolean {
                return size > 32
            }
        }
        val metadataJsonText: String
        val vectorLayerIds: List<String>

        init {
            val headerBytes = readBytesAt(0L, PMTILES_HEADER_SIZE)
            val magic = String(headerBytes, 0, 7, Charsets.US_ASCII)
            val version = headerBytes[7].toInt() and 0xFF
            require(magic == "PMTiles" && version == 3) {
                "Unsupported PMTiles header (magic=$magic, version=$version)"
            }
            val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
            header = PmtilesHeader(
                rootDirOffset = bb.getLong(8),
                rootDirLength = bb.getLong(16),
                jsonMetadataOffset = bb.getLong(24),
                jsonMetadataLength = bb.getLong(32),
                leafDirsOffset = bb.getLong(40),
                leafDirsLength = bb.getLong(48),
                tileDataOffset = bb.getLong(56),
                tileDataLength = bb.getLong(64),
                internalCompression = headerBytes[97].toInt() and 0xFF,
                tileCompression = headerBytes[98].toInt() and 0xFF,
                tileType = headerBytes[99].toInt() and 0xFF,
                minZoom = headerBytes[100].toInt() and 0xFF,
                maxZoom = headerBytes[101].toInt() and 0xFF,
                minLon = bb.getInt(102) / 1e7,
                minLat = bb.getInt(106) / 1e7,
                maxLon = bb.getInt(110) / 1e7,
                maxLat = bb.getInt(114) / 1e7,
                centerZoom = headerBytes[118].toInt() and 0xFF,
                centerLon = bb.getInt(119) / 1e7,
                centerLat = bb.getInt(123) / 1e7
            )

            val rootRaw = readBytesAt(header.rootDirOffset, header.rootDirLength.toInt())
            rootDirectory = parseDirectory(decompress(rootRaw, header.internalCompression))

            metadataJsonText = if (header.jsonMetadataLength in 1L..2_000_000L) {
                runCatching {
                    val metaRaw = readBytesAt(header.jsonMetadataOffset, header.jsonMetadataLength.toInt())
                    String(decompress(metaRaw, header.internalCompression), Charsets.UTF_8)
                }.getOrDefault("{}")
            } else {
                "{}"
            }

            vectorLayerIds = runCatching {
                val obj = JSONObject(metadataJsonText)
                val arr = obj.optJSONArray("vector_layers") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.optJSONObject(i)?.optString("id")
                        if (!id.isNullOrBlank()) add(id)
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun getTileBytes(z: Int, x: Long, y: Long): ByteArray? {
            if (z < header.minZoom || z > header.maxZoom) return null
            val maxCoord = 1L shl z
            if (x < 0L || y < 0L || x >= maxCoord || y >= maxCoord) return null

            val tileId = zxyToTileId(z, x, y)
            val entry = findTileEntry(tileId) ?: return null
            if (entry.length <= 0L || entry.length > 32_000_000L) return null

            val raw = readBytesAt(header.tileDataOffset + entry.offset, entry.length.toInt())
            return decompress(raw, header.tileCompression)
        }

        fun buildTileJson(baseUrl: String): String {
            val obj = JSONObject().apply {
                put("tilejson", "3.0.0")
                put("name", file.nameWithoutExtension)
                put("tiles", JSONArray().put("$baseUrl/{z}/{x}/{y}"))
                put("minzoom", header.minZoom)
                put("maxzoom", header.maxZoom)
                put(
                    "bounds",
                    JSONArray()
                        .put(header.minLon)
                        .put(header.minLat)
                        .put(header.maxLon)
                        .put(header.maxLat)
                )
                put(
                    "center",
                    JSONArray()
                        .put(header.centerLon)
                        .put(header.centerLat)
                        .put(header.centerZoom)
                )
            }
            runCatching {
                val meta = JSONObject(metadataJsonText)
                if (meta.has("vector_layers")) {
                    obj.put("vector_layers", meta.getJSONArray("vector_layers"))
                }
                if (meta.has("attribution")) {
                    obj.put("attribution", meta.optString("attribution"))
                }
            }
            return obj.toString()
        }

        fun contentType(): String {
            return when (header.tileType) {
                TILE_TYPE_MVT -> "application/x-protobuf"
                TILE_TYPE_PNG -> "image/png"
                TILE_TYPE_JPG -> "image/jpeg"
                TILE_TYPE_WEBP -> "image/webp"
                TILE_TYPE_AVIF -> "image/avif"
                else -> "application/octet-stream"
            }
        }

        private fun findTileEntry(tileId: Long): DirEntry? {
            var currentDir = rootDirectory
            for (depth in 0 until 4) {
                val entry = binarySearch(currentDir, tileId) ?: return null
                if (entry.runLength > 0L) {
                    return if (tileId < entry.tileId + entry.runLength) entry else null
                }
                // runLength == 0 -> leaf directory pointer
                currentDir = loadLeafDirectory(entry.offset, entry.length.toInt())
            }
            return null
        }

        private fun loadLeafDirectory(offsetFromLeafBase: Long, length: Int): List<DirEntry> {
            synchronized(leafCache) {
                leafCache[offsetFromLeafBase]?.let { return it }
            }
            val raw = readBytesAt(header.leafDirsOffset + offsetFromLeafBase, length)
            val parsed = parseDirectory(decompress(raw, header.internalCompression))
            synchronized(leafCache) {
                leafCache[offsetFromLeafBase] = parsed
            }
            return parsed
        }

        private fun binarySearch(entries: List<DirEntry>, tileId: Long): DirEntry? {
            var low = 0
            var high = entries.size - 1
            var candidate: DirEntry? = null
            while (low <= high) {
                val mid = (low + high) ushr 1
                val entry = entries[mid]
                if (entry.tileId == tileId) return entry
                if (entry.tileId < tileId) {
                    candidate = entry
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return candidate
        }

        private fun readBytesAt(position: Long, length: Int): ByteArray {
            if (length <= 0) return ByteArray(0)
            val result = ByteArray(length)
            val buf = ByteBuffer.wrap(result)
            var offset = position
            while (buf.hasRemaining()) {
                val n = channel.read(buf, offset)
                if (n <= 0) break
                offset += n
            }
            return result
        }

        private fun decompress(bytes: ByteArray, compression: Int): ByteArray {
            return when (compression) {
                COMPRESSION_NONE, 0 -> bytes
                COMPRESSION_GZIP -> GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
                else -> bytes
            }
        }

        private fun parseDirectory(data: ByteArray): List<DirEntry> {
            val pos = intArrayOf(0)
            val numEntries = readVarint(data, pos).toInt().coerceAtLeast(0)
            val tileIds = LongArray(numEntries)
            var lastId = 0L
            for (i in 0 until numEntries) {
                lastId += readVarint(data, pos)
                tileIds[i] = lastId
            }
            val runLengths = LongArray(numEntries)
            for (i in 0 until numEntries) {
                runLengths[i] = readVarint(data, pos)
            }
            val lengths = LongArray(numEntries)
            for (i in 0 until numEntries) {
                lengths[i] = readVarint(data, pos)
            }
            val offsets = LongArray(numEntries)
            for (i in 0 until numEntries) {
                val raw = readVarint(data, pos)
                offsets[i] = if (raw == 0L && i > 0) {
                    offsets[i - 1] + lengths[i - 1]
                } else {
                    raw - 1L
                }
            }
            return List(numEntries) { i ->
                DirEntry(
                    tileId = tileIds[i],
                    offset = offsets[i],
                    length = lengths[i],
                    runLength = runLengths[i]
                )
            }
        }

        private fun readVarint(data: ByteArray, pos: IntArray): Long {
            var result = 0L
            var shift = 0
            while (pos[0] < data.size) {
                val b = data[pos[0]++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) break
                shift += 7
            }
            return result
        }

        fun close() {
            runCatching { channel.close() }
            runCatching { raf.close() }
        }
    }

    private val lock = Any()
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "BaharTileServerWorker").apply { isDaemon = true }
    }
    private val readers = ConcurrentHashMap<String, PmtilesReader>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var boundPort: Int = -1

    fun isValidPmtiles(file: File): Boolean {
        if (!file.exists() || file.length() < PMTILES_HEADER_SIZE) return false
        return runCatching {
            val header = ByteArray(16)
            RandomAccessFile(file, "r").use { it.readFully(header) }
            val magic = String(header, 0, 7, Charsets.US_ASCII)
            val version = header[7].toInt() and 0xFF
            magic == "PMTiles" && version == 3
        }.getOrDefault(false)
    }

    fun registerPmtiles(file: File): RegisteredArchiveInfo? {
        if (!isValidPmtiles(file)) return null
        val port = ensureServerStarted()
        if (port <= 0) return null

        val archiveKey = "${file.absolutePath.hashCode().toUInt()}_${file.length()}_${file.lastModified()}"
        val reader = readers[archiveKey] ?: runCatching {
            // Close stale readers pointing to the same file path if the file was overwritten
            val pathPrefix = "${file.absolutePath.hashCode().toUInt()}_"
            readers.entries.removeIf { (k, oldReader) ->
                if (k.startsWith(pathPrefix) && k != archiveKey) {
                    oldReader.close()
                    true
                } else {
                    false
                }
            }
            val created = PmtilesReader(file)
            val existing = readers.putIfAbsent(archiveKey, created)
            if (existing != null) {
                created.close()
                existing
            } else {
                created
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed opening PMTiles ${file.name}: ${err.message}", err)
        }.getOrNull() ?: return null

        val h = reader.header
        return RegisteredArchiveInfo(
            id = archiveKey,
            tileJsonUrl = "http://127.0.0.1:$port/pmtiles/$archiveKey/tilejson.json",
            isVector = (h.tileType == TILE_TYPE_MVT),
            minZoom = h.minZoom,
            maxZoom = h.maxZoom,
            centerLat = h.centerLat,
            centerLon = h.centerLon,
            centerZoom = h.centerZoom.toDouble().coerceIn(3.0, 14.0),
            vectorLayerIds = reader.vectorLayerIds
        )
    }

    private fun ensureServerStarted(): Int {
        if (boundPort > 0 && serverSocket?.isClosed == false) {
            return boundPort
        }
        synchronized(lock) {
            if (boundPort > 0 && serverSocket?.isClosed == false) {
                return boundPort
            }
            return runCatching {
                val ss = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
                serverSocket = ss
                boundPort = ss.localPort
                Thread({
                    while (!ss.isClosed) {
                        val client = runCatching { ss.accept() }.getOrNull() ?: break
                        executor.execute { handleClient(client) }
                    }
                }, "BaharTileServerAccept").apply {
                    isDaemon = true
                    start()
                }
                Log.d(TAG, "Local PMTiles server listening on 127.0.0.1:$boundPort")
                boundPort
            }.onFailure { err ->
                Log.e(TAG, "Failed starting local ServerSocket: ${err.message}", err)
            }.getOrDefault(-1)
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 10_000
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                // Drain HTTP headers
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                }

                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0)?.uppercase() ?: ""
                if (parts.size < 2 || (method != "GET" && method != "HEAD")) {
                    writeResponse(s, 405, "text/plain", ByteArray(0))
                    return
                }
                val isHead = (method == "HEAD")

                val rawPath = parts[1].substringBefore('?')
                val segments = rawPath.trim('/').split('/')
                // Expected: pmtiles/{archiveKey}/tilejson.json OR pmtiles/{archiveKey}/{z}/{x}/{y}
                if (segments.size < 3 || segments[0] != "pmtiles") {
                    writeResponse(s, 404, "text/plain", ByteArray(0))
                    return
                }

                val key = segments[1]
                val reader = readers[key]
                if (reader == null) {
                    writeResponse(s, 404, "text/plain", ByteArray(0))
                    return
                }

                if (segments.size == 3 && segments[2] == "tilejson.json") {
                    val baseUrl = "http://127.0.0.1:$boundPort/pmtiles/$key"
                    val jsonBytes = reader.buildTileJson(baseUrl).toByteArray(Charsets.UTF_8)
                    writeResponse(s, 200, "application/json; charset=utf-8", if (isHead) ByteArray(0) else jsonBytes, jsonBytes.size)
                    return
                }

                if (segments.size == 5) {
                    val z = segments[2].toIntOrNull()
                    val x = segments[3].toLongOrNull()
                    val y = segments[4].substringBefore('.').toLongOrNull()
                    if (z == null || x == null || y == null) {
                        writeResponse(s, 400, "text/plain", ByteArray(0))
                        return
                    }
                    val tileBytes = reader.getTileBytes(z, x, y)
                    if (tileBytes == null) {
                        writeResponse(s, 404, "text/plain", ByteArray(0))
                    } else {
                        writeResponse(s, 200, reader.contentType(), if (isHead) ByteArray(0) else tileBytes, tileBytes.size)
                    }
                    return
                }

                writeResponse(s, 404, "text/plain", ByteArray(0))
            }
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (sb.isEmpty()) null else sb.toString()
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun writeResponse(
        socket: Socket,
        statusCode: Int,
        contentType: String,
        body: ByteArray,
        contentLength: Int = body.size
    ) {
        val statusText = when (statusCode) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            else -> "Error"
        }
        val headers = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(contentLength).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)

        val out = BufferedOutputStream(socket.getOutputStream())
        out.write(headers)
        if (body.isNotEmpty()) {
            out.write(body)
        }
        out.flush()
    }

    private fun zxyToTileId(z: Int, x: Long, y: Long): Long {
        if (z == 0) return 0L
        var acc = 0L
        for (tz in 0 until z) {
            acc += (1L shl (2 * tz))
        }
        val n = 1L shl z
        var s = n / 2L
        var tx = x
        var ty = y
        var d = 0L
        while (s > 0L) {
            val rx = if ((tx and s) > 0L) 1L else 0L
            val ry = if ((ty and s) > 0L) 1L else 0L
            d += s * s * ((3L * rx) xor ry)
            if (ry == 0L) {
                if (rx == 1L) {
                    tx = n - 1L - tx
                    ty = n - 1L - ty
                }
                val tmp = tx
                tx = ty
                ty = tmp
            }
            s /= 2L
        }
        return acc + d
    }
}
