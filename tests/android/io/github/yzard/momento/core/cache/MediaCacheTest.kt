package io.github.yzard.momento.core.cache

import java.io.File
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaCacheTest {
    @get:Rule val temporary = TemporaryFolder(File(requireNotNull(System.getProperty("java.io.tmpdir"))))
    private var clock = 1000L
    private var online = true
    private var namespace: String? = "account-a"
    private val url = "https://momento.example/api/v1/media/1/thumbnail"

    private fun client(cache: DiskMediaCache, network: (Request) -> Response): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(MediaCacheInterceptor({ cache }, { namespace }, { online }, { clock }))
        .addInterceptor(Interceptor { network(it.request()) }).build()
    private fun response(request: Request, content: String, code: Int, etag: String): Response = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("Test")
        .header("ETag", etag).body(content.toResponseBody("image/jpeg".toMediaType())).build()
    private fun read(client: OkHttpClient, target: String = url, version: String? = "v1"): String = client.newCall(Request.Builder().url(target).apply {
        if (version != null) header(MediaAssetRef.HEADER,"1;$version")
    }.build()).execute().use { it.body!!.string() }
    private fun put(cache: DiskMediaCache, key: String, content: String) {
        val editor = cache.begin(key, content.length.toLong(), CachedMediaMetadata("image/jpeg", "tag", null, clock,null))!!
        editor.append(Buffer().writeUtf8(content), 0, content.length.toLong())
        editor.complete()
    }

    @Test fun cachesFreshAssetsAndReopensThemOfflineAfterRestart() {
        val directory = temporary.newFolder()
        val cache = DiskMediaCache(directory, 1024 * 1024)
        var requests = 0
        val first = client(cache) { requests++; response(it, "thumbnail", 200, "v1") }
        assertEquals("thumbnail", read(first))
        assertEquals("thumbnail", read(first))
        assertEquals(1, requests)
        online = false
        clock += 30L * 24 * 60 * 60 * 1000
        val reopened = client(DiskMediaCache(directory, 1024 * 1024)) { throw IOException("Offline") }
        assertEquals("thumbnail", read(reopened))
    }

    @Test fun faceAndPlaceHitsBypassNetworkAndVersionChangesRefetchOnlyOnce() {
        val directory = temporary.newFolder()
        val faceUrl = url.replace("/media/", "/faces/detections/")
        var requests = 0
        fun open(disk: DiskMediaCache) = client(disk) {
            assertNull(it.header("If-None-Match"))
            response(it,(++requests).toString(),200,"tag")
        }
        fun fetch(http: OkHttpClient, ref: MediaAssetRef): String {
            val req = Request.Builder().url(ref.url)
            ref.unitHeader?.let { req.header(MediaAssetRef.HEADER,it) }
            return http.newCall(req.build()).execute().use { it.body!!.string() }
        }
        val face = MediaAssetRef.faceCrop(faceUrl,1,"A")
        val media = MediaAssetRef(url,1,"A",MediaRep.thumbnail,CacheSubject.media)
        val first = open(DiskMediaCache(directory,1048576))
        assertEquals("1",fetch(first,face))
        assertEquals("2",fetch(first,media))
        clock += 30L * 24 * 60 * 60 * 1000
        // Simulate a media manifest written before subject existed.
        val manifest = File(directory, "units/${media.unitKey(namespace)}/unit.meta")
        val oldProperties = java.util.Properties()
        manifest.inputStream().use { oldProperties.load(it) }
        oldProperties.remove("subject")
        manifest.outputStream().use { oldProperties.store(it,null) }
        val disk = DiskMediaCache(directory,1048576)
        val http = open(disk)
        http.newCall(Request.Builder().url(url.substringBefore("media/") + "faces/reject")
            .post("{}".toRequestBody()).build()).execute().close()
        assertEquals("1",fetch(http,face))
        assertEquals("2",fetch(http,media))
        assertEquals(1,disk.usage.value.mediaItems)
        assertEquals(1,disk.usage.value.faceCrops)
        for (oldRef in listOf(face, media)) {
            val oldManifest = File(directory, "units/${oldRef.unitKey(namespace)}/unit.meta")
            assertTrue(oldManifest.setLastModified(1000L))
            val newRef = oldRef.copy(assetVersion = "B")
            val next = (requests + 1).toString()
            repeat(2) { assertEquals(next, fetch(http, newRef)) }
            assertEquals(1000L, oldManifest.lastModified())
        }
        assertEquals(5,requests)
        repeat(2) { read(http,faceUrl,null) }
        assertEquals(7,requests)
        assertEquals(2,disk.usage.value.faceCrops)
    }

    @Test fun doesNotShareCachedBytesAcrossAccountsOrServers() {
        val cache = DiskMediaCache(temporary.newFolder(), 1024 * 1024)
        assertEquals("private", read(client(cache) { response(it, "private", 200, "v1") }))
        online = false
        val offline = client(cache) { throw IOException("Offline") }
        assertThrows(IOException::class.java) { read(offline, url.replace("momento.example", "other.example")) }
        namespace = "account-b"
        assertThrows(IOException::class.java) { read(offline) }
        namespace = null
        assertThrows(IOException::class.java) { read(offline) }
    }

    @Test fun offlineReadSnapshotsAreKeyedByRequestAndMutationsAreNeverReplayed() {
        val cache = DiskMediaCache(temporary.newFolder(), 1024 * 1024)
        val client = client(cache) { response(it, "page-one", 200, "") }
        fun request(path: String, body: String) = Request.Builder().url("https://momento.example/api/v1/$path")
            .post(body.toRequestBody("application/json".toMediaType())).build()
        val page = request("timeline/list", "{\"cursor\":null}")
        client.newCall(page).execute().use { assertEquals("page-one", it.body!!.string()) }
        online = false
        val offline = client(cache) { throw IOException("Offline") }
        offline.newCall(page).execute().use { assertEquals("page-one", it.body!!.string()) }
        assertThrows(IOException::class.java) { offline.newCall(request("timeline/list", "{\"cursor\":\"next\"}")).execute() }
        assertThrows(IOException::class.java) { offline.newCall(request("media/delete", "{}")).execute() }
    }

    @Test fun successfulMutationInvalidatesOnlyFaceMetadataAcrossRestart() {
        val directory = temporary.newFolder()
        val disk = DiskMediaCache(directory,1048576)
        val http = client(disk) { response(it, "rows",200,"tag") }
        fun post(client: OkHttpClient, path: String) = client.newCall(Request.Builder()
            .url("https://momento.example/api/v1/$path").post("{}".toRequestBody()).build()).execute().use { it.body!!.string() }
        post(http,"faces/groups/list")
        post(http,"places/list")
        post(http,"faces/reject")
        online = false
        val reopened = client(DiskMediaCache(directory,1048576)) { throw IOException("Offline") }
        assertThrows(IOException::class.java) { post(reopened,"faces/groups/list") }
        assertEquals("rows",post(reopened,"places/list"))
    }

    @Test fun shrinkingCacheEvictsLeastRecentlyUsedAndCancelsPendingWrites() {
        val directory = temporary.newFolder()
        val cache = DiskMediaCache(directory, 800_000)
        put(cache, "a", "a".repeat(20_000))
        put(cache, "b", "b".repeat(20_000))
        cache.snapshot("a", ++clock)!!.close()
        val pending = cache.begin("c", 100, CachedMediaMetadata(null, null, null, clock,null))!!
        cache.resize(200_000)
        pending.append(Buffer().writeUtf8("c".repeat(100)), 0, 100)
        assertNull(cache.snapshot("b", clock))
        assertNull(cache.snapshot("c", clock))
        assertNotNull(cache.snapshot("a", clock)?.also { it.close() })
        assertTrue(directory.listFiles()!!.sumOf { it.length() } <= 25_000)
    }

    @Test fun previewCloseWithoutEofCommitsOnlyTheCompleteDeclaredBody() {
        val preview = url.replace("thumbnail", "preview")
        val content = "x".repeat(16_384)
        for (count in listOf(8192, content.length)) {
            val directory = temporary.newFolder()
            val http = client(DiskMediaCache(directory, 1024 * 1024)) { response(it, content, 200, "tag") }
            val request = Request.Builder().url(preview).header(MediaAssetRef.HEADER, "1;v1").build()
            http.newCall(request).execute().use {
                assertEquals(content.take(count), it.body!!.source().readUtf8(count.toLong()))
            }
            val reopened = client(DiskMediaCache(directory, 1024 * 1024)) { throw IOException("Offline") }
            if (count == content.length) assertEquals(content, read(reopened, preview))
            else assertThrows(IOException::class.java) { read(reopened, preview) }
        }
    }

    @Test fun cancelledOrOversizedDownloadsDoNotPublishPartialEntries() {
        val directory = temporary.newFolder()
        val cache = DiskMediaCache(directory, 240_000)
        val editor = cache.begin("partial", 5000, CachedMediaMetadata(null, null, null, clock,null))!!
        editor.append(Buffer().writeUtf8("partial"), 0, 7)
        editor.abort()
        assertNull(cache.snapshot("partial", clock))
        assertNull(cache.begin("large", 40_000, CachedMediaMetadata(null, null, null, clock,null)))
        assertFalse(directory.listFiles()!!.any { it.extension == "part" })
    }

    @Test fun completedPreviewCanBeReusedForOfflineVideoRangeRequests() {
        val cache = DiskMediaCache(temporary.newFolder(), 1024 * 1024)
        val preview = url.replace("thumbnail", "preview")
        val client = client(cache) { response(it, "complete-video", 200, "video") }
        assertEquals("complete-video", read(client, preview))
        online = false
        val offline = client(cache) { throw IOException("Offline") }
        offline.newCall(Request.Builder().url(preview).header(MediaAssetRef.HEADER,"1;v1").header("Range", "bytes=4-").build()).execute().use {
            assertEquals(206, it.code)
            assertEquals("bytes 4-13/14", it.header("Content-Range"))
            assertEquals(10L, it.body!!.contentLength())
            assertEquals("lete-video", it.body!!.string())
        }
    }

    @Test fun cachedVideoTailAndBoundedRangesReturnOnlyRequestedBytes() {
        val cache = DiskMediaCache(temporary.newFolder(), 1024 * 1024)
        val preview = url.replace("thumbnail", "preview")
        val client = client(cache) { response(it, "0123456789", 200, "video") }
        assertEquals("0123456789", read(client, preview))
        online = false
        for ((range, expected, contentRange) in listOf(
            Triple("bytes=7-9", "789", "bytes 7-9/10"),
            Triple("bytes=-2", "89", "bytes 8-9/10"),
            Triple("bytes=2-4", "234", "bytes 2-4/10"),
            Triple("bytes=8-99", "89", "bytes 8-9/10"),
        )) {
            client.newCall(Request.Builder().url(preview).header(MediaAssetRef.HEADER,"1;v1").header("Range", range).build()).execute().use {
                assertEquals(206, it.code)
                assertEquals(contentRange, it.header("Content-Range"))
                assertEquals(expected.length.toLong(), it.body!!.contentLength())
                assertEquals(expected, it.body!!.string())
            }
        }
        for (range in listOf("bytes=10-", "bytes=4-2", "bytes=-0")) {
            client.newCall(Request.Builder().url(preview).header(MediaAssetRef.HEADER,"1;v1").header("Range", range).build()).execute().use {
                assertEquals(416, it.code); assertEquals("bytes */10", it.header("Content-Range")); assertEquals("", it.body!!.string())
            }
        }
        client.newCall(Request.Builder().url(preview).header(MediaAssetRef.HEADER,"1;v1").header("Range", "bytes=8-").header("If-Range", "different-version").build()).execute().use {
            assertEquals(200, it.code); assertEquals("0123456789", it.body!!.string())
        }
        assertEquals("0123456789", read(client, preview))
    }

    @Test fun clearingCacheRemovesSnapshotsAndPendingWritesWithoutChangingTheLimit() {
        val directory = temporary.newFolder()
        val cache = DiskMediaCache(directory, 800_000)
        put(cache, "first", "cached media")
        put(cache, "second", "metadata")
        val pending = cache.begin("pending", 20, CachedMediaMetadata(null, null, null, clock,null))!!
        pending.append(Buffer().writeUtf8("part"), 0, 4)
        cache.clear()
        pending.complete()
        assertNull(cache.snapshot("first", clock)); assertNull(cache.snapshot("second", clock)); assertNull(cache.snapshot("pending", clock))
        assertTrue(directory.walkTopDown().filter { it.isFile }.all { it.name in setOf("map-tiles-v1","aux-images-v1") })
        assertNull(cache.begin("above-limit", 200_000, CachedMediaMetadata(null, null, null, clock,null)))
        put(cache, "fresh", "new media")
        cache.snapshot("fresh", clock)!!.use { assertEquals("new media", it.input.bufferedReader().readText()) }
    }

    @Test fun evictionRemovesEveryRepAndRevokesTheWriterWithoutShrinkingAux() {
        val directory = temporary.newFolder()
        val cache = DiskMediaCache(directory, 800_000)
        put(cache,"page","x".repeat(10_000))
        fun store(key: String, rep: MediaRep, length: Int) {
            val ticket = cache.prepare(key,1,"v",CacheSubject.media)
            val editor = cache.beginRep(ticket,rep,length.toLong(),"image/jpeg")!!
            editor.append(Buffer().write(ByteArray(length)),0,length.toLong())
            editor.complete()
        }
        for (id in 1..10) {
            store("unit-$id",MediaRep.thumbnail,20_000)
            store("unit-$id",MediaRep.preview,20_000)
        }
        val victim = cache.prepare("unit-2",1,"v",CacheSubject.media)
        val late = cache.beginRep(victim,MediaRep.tiny,100,"image/jpeg")!!
        for (id in listOf(1) + (3..10)) cache.readUnit("unit-$id",MediaRep.thumbnail,++clock)!!.close()
        cache.resize(400_000)
        late.append(Buffer().write(ByteArray(100)),0,100)
        late.complete()
        assertFalse(File(directory,"units/unit-2").exists())
        assertNull(cache.beginRep(victim,MediaRep.preview,10,null))
        cache.readUnit("unit-1",MediaRep.preview,clock)!!.close()
        cache.snapshot("page",clock)!!.close()
        assertNull(cache.begin("large-aux",50_001,CachedMediaMetadata(null,null,null,clock,null)))
    }
    @Test fun versionChangesMissAndNullVersionsNeverPersist() {
        val cache = DiskMediaCache(temporary.newFolder(),1024*1024)
        var requests = 0
        val http = client(cache) {
            assertNull(it.header(MediaAssetRef.HEADER))
            assertNull(it.header("If-None-Match"))
            assertNull(it.header("If-Modified-Since"))
            response(it,(++requests).toString(),200,"tag")
        }
        assertEquals("1",read(http))
        clock += 30L * 24 * 60 * 60 * 1000
        assertEquals("1",read(http,url.replace("/media/","/trash/")))
        assertEquals("2",read(http,url,"new"))
        assertEquals("3",read(http,url,null))
        assertEquals("4",read(http,url,null))
        val pending = http.newCall(Request.Builder().url(url.replace("thumbnail","preview")).header(MediaAssetRef.HEADER,"1;v1").build()).execute()
        namespace = "different"
        pending.use { it.body!!.bytes() }
        namespace = "account-a"
        assertEquals("6",read(http,url.replace("thumbnail","preview")))
    }

    @Test fun legacyDirectoryAndShortUnitWritesAreDiscarded() {
        val parent = temporary.newFolder()
        val legacy = File(parent,"media-cache-v1").apply { mkdirs() }
        File(legacy,"old.data").writeText("old")
        val cache = MediaCacheStore.openDisk(parent,1024*1024)
        assertFalse(legacy.exists())
        val ticket = cache.prepare("short",1,"v",CacheSubject.media)
        val editor = cache.beginRep(ticket,MediaRep.thumbnail,10,null)!!
        editor.append(Buffer().writeUtf8("x"),0,1)
        editor.complete()
        assertNull(cache.readUnit("short",MediaRep.thumbnail,clock))
        assertTrue(parent.walkTopDown().none { it.extension == "part" })
    }

    @Test fun cacheLimitChoicesUseBinaryUnitsAndDefaultTo512MiB() {
        assertEquals(listOf(256L, 512L, 1024L, 2048L), MediaCacheLimit.entries.map { it.bytes / 1024 / 1024 })
        assertEquals(MediaCacheLimit.MIB_512, parseMediaCacheLimit(null))
        assertEquals(MediaCacheLimit.GIB_2, parseMediaCacheLimit("GIB_2"))
    }
    @Test fun invalidationPreventsAnOlderInFlightDownloadFromRepublishingTheEntry() {
        val cache = DiskMediaCache(temporary.newFolder(), 800_000)
        put(cache, "asset", "old")
        val pending = cache.begin("asset", 3, CachedMediaMetadata(null, "new", null, clock,null))!!
        cache.remove("asset")
        pending.append(Buffer().writeUtf8("new"), 0, 3)
        assertNull(cache.snapshot("asset", clock))
        assertNull(cache.begin("overflow", Long.MAX_VALUE, CachedMediaMetadata(null, null, null, clock,null)))
    }
    @Test fun clusterReadsAlwaysProceedWithoutAuxEntriesOrMutationSignals() {
        val cache = DiskMediaCache(temporary.newFolder(), 1024 * 1024)
        var requests = 0
        val http = client(cache) { requests++; response(it,"response-$requests",200,"") }
        fun post(path: String) = http.newCall(Request.Builder().url("https://momento.example/api/v1/$path")
            .post("{}".toRequestBody("application/json".toMediaType())).build()).execute().use { it.body!!.string() }
        val sequence = MediaCacheInterceptor.mutationSequence.value
        assertEquals("response-1",post("map/clusters"))
        assertEquals("response-2",post("map/clusters"))
        assertEquals("response-3",post("map/version"))
        assertEquals(sequence,MediaCacheInterceptor.mutationSequence.value)
        assertEquals(0L,cache.usage.value.bytes)
        post("media/delete")
        assertTrue(MediaCacheInterceptor.mutationSequence.value > sequence)
    }

    @Test fun auxImageUpgradeClearsLegacyEntriesOnce() {
        val directory = temporary.newFolder()
        val aux = AuxDiskCache(File(directory,"aux"),131072)
        for (key in listOf("map-old","mapMediaSnapshot")) {
            val writer = aux.begin(key,1,CachedMediaMetadata(null,null,null,clock,null))!!
            writer.append(Buffer().writeUtf8("a"),0,1)
            writer.complete()
        }
        val cache = DiskMediaCache(directory,1048576)
        assertNull(cache.snapshot("map-old",clock))
        assertNull(cache.snapshot("mapMediaSnapshot",clock))
        put(cache,"snapshot","json")
        val reopened = DiskMediaCache(directory,1048576)
        assertNotNull(reopened.snapshot("snapshot",clock)?.use { it.length })
        assertEquals(0,cache.usage.value.mapTiles)
        assertTrue(cache.usage.value.bytes > 0)
    }

    @Test fun evictsTilesAndUnitsInOneRecencyOrderAcrossRestart() {
        for (touch in listOf(false,true)) {
            val directory = temporary.newFolder()
            val cache = DiskMediaCache(directory,1048576)
            cache.deleteMapTilesExcept("ns","v",null)
            cache.putMapTile("ns","v","tile",emptyList(),clock)
            for (id in 1L..12L) {
                val ticket = cache.prepare(id.toString(),id,"v",CacheSubject.media)
                val writer = cache.beginRep(ticket,MediaRep.tiny,1024,null)!!
                writer.append(Buffer().write(ByteArray(1024)),0,1024)
                writer.complete()
                cache.discardEmpty(ticket)
            }
            if (touch) assertNotNull(cache.readMapTile("ns","v","tile",clock))
            val reopened = DiskMediaCache(directory,1048576)
            reopened.initialize()
            reopened.resize(reopened.usage.value.bytes - 1)
            assertEquals(touch,reopened.readMapTile("ns","v","tile",clock) != null)
            assertEquals(!touch,reopened.readUnit("1",MediaRep.tiny,clock)?.use { true } == true)
            assertEquals(1024L,reopened.readUnit("12",MediaRep.tiny,clock)?.use { it.length })
        }
    }
}
