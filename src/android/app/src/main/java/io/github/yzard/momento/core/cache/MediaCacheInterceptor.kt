package io.github.yzard.momento.core.cache

import kotlinx.coroutines.flow.update
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import okio.source

internal class MediaCacheInterceptor(
    private val openCache: () -> DiskMediaCache,
    private val namespace: () -> String?,
    private val online: () -> Boolean,
    private val now: () -> Long,
) : Interceptor {
    private val cache get() = openCache()

    override fun intercept(chain: Interceptor.Chain): Response {
        val unitHeader = chain.request().header(MediaAssetRef.HEADER)
        val request = chain.request().newBuilder().removeHeader(MediaAssetRef.HEADER).build()
        val scope = namespace() ?: return chain.proceed(request)
        if (request.method == "GET" && unitHeader != null) {
            val path = request.url.encodedPath
            val face = FACE_CROP_PATH.matchEntire(path)
            val match = face ?: UNIT_PATH.matchEntire(path)
            val id = match?.groupValues?.get(1)?.toLongOrNull()
            val fields = unitHeader.split(';',limit = 2)
            val expected = if (face != null) "face:$id" else "$id"
            if (id != null && match != null && fields.size == 2 && fields[0] == expected) {
                val url = request.url.toString()
                val ref = if (face != null) MediaAssetRef.faceCrop(url,id,fields[1])
                    else {
                        val rep = when (match.groupValues[2]) {
                            "preview" -> MediaRep.preview
                            "thumbnail/tiny" -> MediaRep.tiny
                            else -> MediaRep.thumbnail
                        }
                        MediaAssetRef(url,id,fields[1],rep,CacheSubject.media)
                    }
                return unitResponse(chain,request,scope,ref)
            }
        }
        val metadata = (request.method == "POST" && request.url.encodedPath in OFFLINE_READ_PATHS) ||
            (request.method == "GET" && request.url.encodedPath == "/api/v1/client/capabilities")
        if (!metadata) {
            val response = chain.proceed(request)
            if (request.method != "GET" && !request.url.encodedPath.startsWith("/api/v1/media-load/") && request.url.pathSegments.last() !in READ_OPERATIONS && response.isSuccessful) {
                mutationSequence.update { it + 1 }
                try { cache.invalidateListings(FACE_LISTINGS) } catch (_: IOException) { /* Cache maintenance is best effort. */ }
            }
            return response
        }
        val revision = mutationSequence.value
        fun current() = namespace() == scope &&
            (request.url.encodedPath !in FACE_LISTINGS || mutationSequence.value == revision)
        val body = Buffer().also { request.body?.writeTo(it) }
        val key = Buffer().writeUtf8(scope).writeUtf8("\n${request.method}\n${request.url}\n")
            .apply { write(body, body.size) }.sha256().hex()
        val cached = try { cache.snapshot(key, now()) } catch (_: IOException) { null }
        if (cached != null && !online() && current()) return cached.response(request)
        val response = try { chain.proceed(request) } catch (error: IOException) {
            if (cached != null && current()) return cached.response(request)
            cached?.close()
            throw error
        }
        if (!current()) { cached?.close(); return response }
        if (response.code == 304 && cached != null) {
            response.close()
            try { cache.revalidated(cached, now()) } catch (_: IOException) { /* Keep the usable snapshot. */ }
            return cached.response(request)
        }
        if (response.code in 500..599 && cached != null) {
            response.close()
            return cached.response(request)
        }
        cached?.close()
        if (response.code in listOf(401, 403, 404, 410)) {
            try { cache.remove(key) } catch (_: IOException) { /* No cached response is served. */ }
        }
        val responseBody = response.body
        if (response.code != 200 || responseBody == null) return response
        val editor = try {
            cache.begin(key, responseBody.contentLength(), CachedMediaMetadata(
                responseBody.contentType()?.toString(), response.header("ETag"), response.header("Last-Modified"), now(), request.url.encodedPath,
            ))
        } catch (_: IOException) { null } ?: return response
        return tee(response, editor, ::current)
    }

    private fun unitResponse(chain: Interceptor.Chain, request: Request, scope: String, ref: MediaAssetRef): Response {
        val key = requireNotNull(ref.unitKey(scope))
        val hit = try { cache.readUnit(key,ref.rep,now()) } catch (_: IOException) { null }
        if (hit != null) {
            if (namespace() != scope || request.header("Momento-Tile-Upgrade") != null && hit.length > 8L*1024*1024) {
                hit.close()
                throw IOException("Cached media is unavailable for this request")
            }
            return hit.response(request)
        }
        val ticket = try { cache.prepare(key,ref.mediaId,requireNotNull(ref.assetVersion),ref.subject) } catch (_: IOException) { return chain.proceed(request) }
        try {
            // Unknown-length range probes keep Range. A complete 206 can fill the unit.
            val response = chain.proceed(request)
            if (response.code in listOf(401,403,404,410)) cache.evictUnit(key)
            val body = response.body ?: return response
            val length = body.contentLength()
            val fullRange = response.code == 206 && length > 0 &&
                response.header("Content-Range") == "bytes 0-${length-1}/$length"
            if ((response.code != 200 && !fullRange) || namespace() != scope) return response
            val editor = try { cache.beginRep(ticket,ref.rep,length,body.contentType()?.toString()) }
                catch (_: IOException) { null } ?: return response
            return tee(response,editor) { namespace() == scope }
        } finally { cache.discardEmpty(ticket) }
    }

    private fun tee(response: Response, editor: CacheEditor, valid: () -> Boolean): Response {
        val responseBody = requireNotNull(response.body)
        val source = object : ForwardingSource(responseBody.source()) {
            private val expected = responseBody.contentLength()
            private var written = 0L
            private fun abortCache() { try { editor.abort() } catch (_: IOException) { /* Best-effort local cache. */ } }
            override fun read(sink: Buffer, byteCount: Long): Long {
                val read = try { super.read(sink, byteCount) } catch (error: IOException) { abortCache(); throw error }
                try {
                    if (!valid()) editor.abort()
                    else if (read == -1L) editor.complete()
                    else {
                        editor.append(sink, sink.size - read, read)
                        written += read
                        if (written == expected) editor.complete()
                    }
                } catch (_: IOException) { abortCache() }
                return read
            }
            override fun close() {
                try { super.close() } finally {
                    try {
                        if (written == expected && valid()) editor.complete() else editor.abort()
                    } catch (_: IOException) { abortCache() }
                }
            }
        }.buffer()
        return response.newBuilder().body(object : ResponseBody() {
            override fun contentType() = responseBody.contentType()
            override fun contentLength() = responseBody.contentLength()
            override fun source(): BufferedSource = source
        }).build()
    }

    private fun CachedMediaSnapshot.response(request: Request): Response {
        val ifRange = request.header("If-Range")
        val mayRange = request.method == "GET" && (ifRange == null ||
            ifRange == metadata.etag || ifRange == metadata.lastModified)
        val range = if (mayRange) cachedByteRange(request.header("Range"), length) else null
        val unsatisfied = range != null && range.isEmpty()
        val start = range?.first ?: 0L
        val count = if (unsatisfied) 0L else range?.let { it.last - it.first + 1 } ?: length
        // ExoPlayer probes an MP4's tail before playback. Seek the file descriptor;
        // returning a full 200 response makes the player drain the entire cached video.
        if (!unsatisfied) input.channel.position(start)
        val bounded = object : ForwardingSource(input.source()) {
            private var remaining = count
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (byteCount == 0L) return 0L
                if (remaining == 0L) return -1L
                val read = super.read(sink, minOf(byteCount, remaining))
                if (read > 0) remaining -= read
                return read
            }
        }.buffer()
        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(if (unsatisfied) 416 else if (range != null) 206 else 200)
            .message(if (unsatisfied) "Range Not Satisfiable" else if (range != null) "Partial Content" else "Cached")
            .apply {
                metadata.contentType?.let { header("Content-Type", it) }
                metadata.etag?.let { header("ETag", it) }
                metadata.lastModified?.let { header("Last-Modified", it) }
                header("Accept-Ranges", "bytes")
                header("Content-Length", count.toString())
                if (unsatisfied) header("Content-Range", "bytes */$length")
                else if (range != null) header("Content-Range", "bytes ${range.first}-${range.last}/$length")
            }
            .body(object : ResponseBody() {
                override fun contentType() = metadata.contentType?.toMediaTypeOrNull()
                override fun contentLength() = count
                override fun source(): BufferedSource = bounded
            }).build()
    }

    private fun cachedByteRange(header: String?, length: Long): LongRange? {
        val match = header?.let { Regex("bytes=(\\d*)-(\\d*)").matchEntire(it) } ?: return null
        val first = match.groupValues[1]
        val last = match.groupValues[2]
        if (first.isEmpty() && last.isEmpty()) return null
        if (first.isEmpty()) {
            val suffix = last.toLongOrNull() ?: return null
            return if (suffix == 0L || length == 0L) LongRange.EMPTY else maxOf(0L, length - suffix)..(length - 1)
        }
        val start = first.toLongOrNull() ?: return null
        val end = if (last.isEmpty()) length - 1 else last.toLongOrNull() ?: return null
        return if (start >= length || end < start) LongRange.EMPTY else start..minOf(end, length - 1)
    }

    internal companion object {
        val mutationSequence = kotlinx.coroutines.flow.MutableStateFlow(0L)
        private val FACE_LISTINGS = setOf("/api/v1/faces/groups/get", "/api/v1/faces/groups/list")
        private val READ_OPERATIONS = setOf("clusters", "version", "get", "list", "status", "markers", "authenticate", "refresh")
        private val UNIT_PATH = Regex("/api/v1/(?:media|trash)/([0-9]+)/(thumbnail(?:/tiny)?|preview)")
        private val FACE_CROP_PATH = Regex("/api/v1/faces/detections/([0-9]+)/thumbnail")
        val OFFLINE_READ_PATHS = setOf(
            "/api/v1/user/get", "/api/v1/timeline/list", "/api/v1/album/list", "/api/v1/album/get",
            "/api/v1/places/list", "/api/v1/places/get", "/api/v1/faces/groups/list", "/api/v1/faces/groups/get",
            "/api/v1/duplicates/list", "/api/v1/trash/list", "/api/v1/map/media",
        )
    }
}
