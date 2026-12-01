package io.github.yzard.momento.core.cache

import io.github.yzard.momento.core.model.MapCluster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Properties
import java.util.UUID
import okio.Buffer
import okio.BufferedSink
import okio.buffer
import okio.sink

internal interface CacheEditor {
    fun append(source: Buffer, offset: Long, count: Long)
    fun complete()
    fun abort()
}

internal class DiskMediaCache(private val directory: File, private var budget: Long) {
    private val root = File(directory, "units")
    private val aux = AuxDiskCache(File(directory, "aux"), budget / 8)
    private data class RepFile(val file: File, val bytes: Long, val type: String?)
    internal data class Ticket(val key: String, val incarnation: String)
    private sealed interface CacheEntry { val cost: Long; val manifest: File }
    private data class MapTile(val namespace: String, val version: String, val fetchedAt: Long,
        val file: File, override val manifest: File, override val cost: Long, var clusters: List<MapCluster>? = null) : CacheEntry
    private val tiles = File(directory, "tiles")
    private val versions = File(directory, "versions")
    private val entries = LinkedHashMap<String, CacheEntry>(16, 0.75f, true)
    private var tileBytes = 0L
    private var unitBytes = 0L
    private var faceCount = 0
    private var tileCount = 0
    private var lastAccess = 0L
    private val state = MutableStateFlow(CacheUsage(0,0,0,0,budget))
    val usage = state.asStateFlow()
    private var editingEntries = false
    private fun emitUsage() {
        if (editingEntries) return
        state.value = CacheUsage(unitBytes + tileBytes + aux.usedBytes(), entries.size - tileCount - faceCount, tileCount, faceCount, budget)
    }
    private fun account(unit: UnitRecord) {
        unitBytes += unit.cost - unit.accounted
        unit.accounted = unit.cost
    }
    private fun touch(entry: CacheEntry, now: Long) {
        lastAccess = maxOf(lastAccess + 1, now)
        entry.manifest.setLastModified(lastAccess)
    }
    private class UnitRecord(val dir: File, val id: Long, val version: String, val subject: CacheSubject, val incarnation: String) : CacheEntry {
        var accounted = 0L
        val reps = mutableMapOf<MediaRep, RepFile>()
        val blocked = mutableSetOf<MediaRep>()
        override val manifest get() = File(dir,"unit.meta")
        var pending = 0
        var reserved = 0L
        var metadataBytes = 0L
        override val cost get() = reps.values.sumOf { it.bytes } + reserved + metadataBytes
    }
    private fun unit(key: String) = entries[key] as? UnitRecord
    private val editors = mutableSetOf<RepEditor>()
    private var initialized = false

    @Synchronized fun initialize() {
        if (initialized) return
        entries.clear()
        unitBytes = 0
        tileBytes = 0
        faceCount = 0
        tileCount = 0
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Could not open media units")
        root.listFiles().orEmpty().sortedBy { File(it,"unit.meta").lastModified() }.forEach { dir ->
            try {
                val meta = File(dir,"unit.meta")
                val properties = Properties().apply { meta.inputStream().use { load(it) } }
                val unit = UnitRecord(dir,requireNotNull(properties.getProperty("mediaId")?.toLongOrNull()),requireNotNull(properties.getProperty("version")), CacheSubject.valueOf(properties.getProperty("subject", "media")), UUID.randomUUID().toString())
                MediaRep.entries.forEach { rep ->
                    if (properties.getProperty("$rep.blocked") == "true") unit.blocked.add(rep)
                    val name = properties.getProperty("$rep.file")
                    if (name != null && name.matches(Regex("[a-f0-9-]+\\.data"))) {
                        val file = File(dir,name)
                        val bytes = properties.getProperty("$rep.length")?.toLongOrNull()
                        if (bytes != null && file.isFile && file.length() == bytes) unit.reps[rep] = RepFile(file,bytes,properties.getProperty("$rep.type"))
                    }
                }
                val retained = unit.reps.values.map { it.file }.toSet() + meta
                dir.listFiles().orEmpty().filter { it !in retained }.forEach { it.delete() }
                if (unit.reps.isEmpty() && unit.blocked.isEmpty()) dir.deleteRecursively()
                else {
                    unit.metadataBytes = meta.length()
                    entries[dir.name] = unit
                    if (unit.subject == CacheSubject.faceCrop) faceCount++
                    account(unit)
                }
            } catch (_: IOException) { dir.deleteRecursively() }
            catch (_: IllegalArgumentException) { dir.deleteRecursively() }
        }
        if (!tiles.isDirectory && !tiles.mkdirs()) throw IOException("Could not open map tiles")
        if (!versions.isDirectory && !versions.mkdirs()) throw IOException("Could not open map versions")
        tiles.listFiles().orEmpty().filter { it.extension == "meta" }.forEach { meta ->
            val key = meta.nameWithoutExtension
            val file = File(tiles,"$key.json")
            val props = Properties()
            try {
                meta.inputStream().use { props.load(it) }
                require(file.isFile && file.length() == props.getProperty("length")?.toLongOrNull())
                val tile = MapTile(requireNotNull(props.getProperty("namespace")), requireNotNull(props.getProperty("version")),
                    requireNotNull(props.getProperty("fetchedAt")?.toLongOrNull()), file, meta, file.length() + 256)
                if (versionFile(tile.namespace).takeIf { it.isFile }?.readText() != tile.version) {
                    meta.delete()
                    file.delete()
                    return@forEach
                }
                entries[key] = tile
                tileCount++
                tileBytes += tile.cost
            } catch (_: IOException) { meta.delete(); file.delete() }
            catch (_: IllegalArgumentException) { meta.delete(); file.delete() }
        }
        tiles.listFiles().orEmpty().filter { it.extension == "part" || it.nameWithoutExtension !in entries }.forEach { it.delete() }
        val order = entries.toList().sortedBy { it.second.manifest.lastModified() }
        entries.clear()
        for ((key, entry) in order) {
            lastAccess = maxOf(lastAccess, entry.manifest.lastModified())
            entries[key] = entry
        }
        val upgraded = File(directory,"map-tiles-v1")
        if (!upgraded.exists()) {
            aux.removePrefix("map-")
            upgraded.createNewFile()
        }
        val imagesUpgrade = File(directory, "aux-images-v1")
        if (!imagesUpgrade.exists()) {
            aux.clear()
            imagesUpgrade.createNewFile()
        }
        initialized = true
        trimOversizedUnits()
        trim()
    }

    private fun publish(unit: UnitRecord) {
        if (!unit.dir.isDirectory && !unit.dir.mkdirs()) throw IOException("Could not create media unit")
        val properties = Properties().apply {
            setProperty("subject", unit.subject.name)
            setProperty("mediaId",unit.id.toString())
            setProperty("version",unit.version)
            setProperty("incarnation",unit.incarnation)
            for ((rep,file) in unit.reps) {
                setProperty("$rep.file",file.file.name)
                setProperty("$rep.length",file.bytes.toString())
                file.type?.let { setProperty("$rep.type",it) }
            }
            for (rep in unit.blocked) setProperty("$rep.blocked","true")
        }
        val part = File(unit.dir,"unit.meta.part")
        try {
            part.outputStream().use { properties.store(it,null) }
            if (!part.renameTo(unit.manifest)) throw IOException("Could not publish media unit")
            unit.metadataBytes = unit.manifest.length()
            account(unit)
            touch(unit,System.currentTimeMillis())
        } finally { part.delete() }
    }

    @Synchronized fun prepare(key: String, id: Long, version: String, subject: CacheSubject): Ticket {
        initialize()
        val unit = unit(key) ?: UnitRecord(File(root,key),id,version,subject,UUID.randomUUID().toString()).also {
            entries[key] = it
            if (subject == CacheSubject.faceCrop) faceCount++
        }
        unit.pending++
        emitUsage()
        return Ticket(key,unit.incarnation)
    }

    @Synchronized fun readUnit(key: String, rep: MediaRep, now: Long): CachedMediaSnapshot? {
        initialize()
        val unit = unit(key) ?: return null
        val data = unit.reps[rep] ?: return null
        return try {
            val input = FileInputStream(data.file)
            touch(unit,now)
            CachedMediaSnapshot(key,data.file.name,data.bytes,CachedMediaMetadata(data.type,null,null,now,null),input,data.file)
        } catch (_: IOException) { evictUnit(key); null }
    }

    @Synchronized fun beginRep(ticket: Ticket, rep: MediaRep, length: Long, type: String?): CacheEditor? {
        val unit = unit(ticket.key) ?: return null
        if (unit.incarnation != ticket.incarnation || rep in unit.blocked || editors.any { it.ticket == ticket && it.rep == rep }) return null
        val available = budget / 8 - unit.cost - MANIFEST_ALLOWANCE
        if (length > available || available <= 0) {
            unit.blocked.add(rep); publish(unit); trimAfterWrite(ticket.key,unit)
            return null
        }
        if (!unit.dir.isDirectory && !unit.dir.mkdirs()) throw IOException("Could not create media unit")
        val file = File(unit.dir,"${UUID.randomUUID()}.part")
        val reservation = maxOf(0L,length) + MANIFEST_ALLOWANCE
        val editor = RepEditor(ticket,rep,file,file.sink().buffer(),length,type,reservation)
        editors.add(editor)
        unit.reserved += reservation
        account(unit)
        trim()
        return editor
    }

    @Synchronized fun evictUnit(key: String) {
        initialize()
        editors.filter { it.ticket.key == key }.forEach { it.abort() }
        val removed = unit(key)
        if (removed != null) {
            entries.remove(key)
            if (removed.subject == CacheSubject.faceCrop) faceCount--
        }
        if (removed != null) { unitBytes -= removed.accounted; removed.dir.deleteRecursively() }
        emitUsage()
    }
    @Synchronized fun discardEmpty(ticket: Ticket) {
        val unit = unit(ticket.key) ?: return
        if (unit.incarnation != ticket.incarnation) return
        unit.pending--
        if (unit.pending == 0 && unit.reps.isEmpty() && unit.blocked.isEmpty() && unit.reserved == 0L)
            evictUnit(ticket.key)
    }
    private fun evict(key: String) {
        when (val entry = entries[key]) {
            is MapTile -> {
                entries.remove(key)
                entry.manifest.delete()
                entry.file.delete()
                tileCount--
                tileBytes -= entry.cost
            }
            is UnitRecord -> evictUnit(key)
            null -> Unit
        }
    }
    private inline fun editEntries(edit: () -> Unit) {
        val previous = editingEntries
        editingEntries = true
        try { edit() } finally { editingEntries = previous; emitUsage() }
    }
    private fun trim() = editEntries {
        while (tileBytes > budget / 4) evict(entries.entries.first { it.value is MapTile }.key)
        while (unitBytes + tileBytes + aux.usedBytes() > budget && entries.isNotEmpty()) evict(entries.keys.first())
    }
    private fun trimOversizedUnits() {
        entries.filterValues { it is UnitRecord && it.cost > budget / 8 }.keys.forEach(::evictUnit)
    }
    private fun trimAfterWrite(key: String, unit: UnitRecord) {
        if (unit.cost > budget / 8) evictUnit(key)
        trim()
    }
    @Synchronized fun resize(bytes: Long) {
        initialize()
        editEntries {
            budget = bytes
            aux.resize(bytes / 8)
            trimOversizedUnits()
            trim()
        }
    }
    @Synchronized fun clear() {
        initialize()
        editEntries {
            entries.keys.toList().forEach(::evict)
            aux.clear()
            versions.listFiles().orEmpty().forEach { it.delete() }
        }
    }
    @Synchronized fun deleteNamespace(namespace: String) {
        initialize()
        editEntries {
            val keys = entries.filter { (key,entry) ->
                when (entry) {
                    is UnitRecord -> mediaUnitKey(namespace,entry.id,entry.version,entry.subject) == key
                    is MapTile -> entry.namespace == namespace
                }
            }.keys
            keys.forEach(::evict)
            versionFile(namespace).delete()
        }
    }
    private fun versionFile(namespace: String) = File(versions, namespace.encodeUtf8().sha256().hex())
    @Synchronized fun currentMapVersion(namespace: String): String? {
        initialize()
        return versionFile(namespace).takeIf { it.isFile }?.readText()
    }
    private fun atomicWrite(file: File, bytes: ByteArray) {
        val part = File(file.parentFile, file.name + ".part")
        try {
            part.writeBytes(bytes)
            if (!part.renameTo(file)) throw IOException("Could not publish map cache entry")
        } finally { part.delete() }
    }
    @Synchronized fun deleteMapTilesExcept(namespace: String, version: String, expected: String?): String {
        val current = currentMapVersion(namespace)
        if (current != expected && current != null) return current
        atomicWrite(versionFile(namespace),version.toByteArray())
        entries.filterValues { it is MapTile && it.namespace == namespace && it.version != version }.keys.forEach(::evict)
        emitUsage()
        return version
    }
    private fun tileKey(ns: String, version: String, id: String) = "$ns\nmap\n$version\n$id".encodeUtf8().sha256().hex()
    @Synchronized fun readMapTile(ns: String, version: String, id: String, now: Long): List<MapCluster>? {
        initialize()
        val key = tileKey(ns,version,id)
        val tile = entries[key] as? MapTile ?: return null
        if (version == "legacy" && now - tile.fetchedAt >= 600_000L) return null
        return try {
            val clusters = tile.clusters ?: Json.decodeFromString<List<MapCluster>>(tile.file.readText()).also { tile.clusters = it }
            touch(tile,now)
            clusters
        } catch (_: IOException) { evict(key); emitUsage(); null }
        catch (_: kotlinx.serialization.SerializationException) { evict(key); emitUsage(); null }
    }
    @Synchronized fun putMapTile(ns: String, version: String, id: String, clusters: List<MapCluster>, now: Long) {
        if (currentMapVersion(ns) != version) return
        val key = tileKey(ns,version,id)
        val file = File(tiles,"$key.json")
        val meta = File(tiles,"$key.meta")
        val bytes = Json.encodeToString(clusters).toByteArray()
        val properties = Properties().apply {
            setProperty("namespace",ns); setProperty("version",version); setProperty("tileId",id)
            setProperty("fetchedAt",now.toString()); setProperty("length",bytes.size.toString())
        }
        evict(key)
        atomicWrite(file,bytes)
        val metadata = java.io.ByteArrayOutputStream().also { properties.store(it,null) }
        atomicWrite(meta,metadata.toByteArray())
        val tile = MapTile(ns,version,now,file,meta,bytes.size + 256L,clusters)
        entries[key] = tile
        touch(tile,now)
        tileCount++
        tileBytes += tile.cost
        trim()
    }
    @Synchronized fun snapshot(key: String, now: Long): CachedMediaSnapshot? {
        initialize()
        return aux.snapshot(key,now).also { emitUsage() }
    }
    @Synchronized fun begin(key: String, length: Long, metadata: CachedMediaMetadata): CacheEditor? {
        initialize()
        val writer = aux.begin(key,length,metadata) ?: return null
        trim()
        return object : CacheEditor {
            override fun append(source: Buffer, offset: Long, count: Long) = synchronized(this@DiskMediaCache) {
                try { writer.append(source,offset,count) } finally { trim() }
            }
            override fun complete() = synchronized(this@DiskMediaCache) { try { writer.complete() } finally { trim() } }
            override fun abort() = synchronized(this@DiskMediaCache) { try { writer.abort() } finally { emitUsage() } }
        }
    }
    @Synchronized fun revalidated(snapshot: CachedMediaSnapshot, now: Long) { aux.revalidated(snapshot,now); trim() }
    @Synchronized fun remove(key: String) { aux.remove(key); emitUsage() }
    @Synchronized fun invalidateListings(paths: Set<String>) { initialize(); aux.invalidateListings(paths); emitUsage() }

    private inner class RepEditor(val ticket: Ticket, val rep: MediaRep, val part: File, val output: BufferedSink,
        val expected: Long, val type: String?, var reservation: Long) : CacheEditor {
        private var written = 0L
        override fun append(source: Buffer, offset: Long, count: Long) = synchronized(this@DiskMediaCache) {
            if (this !in editors) return@synchronized
            val unit = requireNotNull(unit(ticket.key))
            if (expected >= 0 && count > expected - written) { abort(); return@synchronized }
            if (expected < 0) {
                if (count > budget / 8 - unit.cost) {
                    unit.blocked.add(rep); abort(); publish(unit); trimAfterWrite(ticket.key,unit); return@synchronized
                }
                reservation += count
                unit.reserved += count
                account(unit)
                trim()
                if (this !in editors) return@synchronized
            }
            source.copyTo(output.buffer,offset,count)
            output.emitCompleteSegments()
            written += count
        }
        override fun complete() = synchronized(this@DiskMediaCache) {
            if (this !in editors) return@synchronized
            val unit = unit(ticket.key)
            if (unit == null || unit.incarnation != ticket.incarnation || expected >= 0 && written != expected) { abort(); return@synchronized }
            val file = File(unit.dir,part.nameWithoutExtension + ".data")
            output.close()
            if (!part.renameTo(file)) throw IOException("Could not publish cached media")
            val previous = unit.reps.put(rep,RepFile(file,written,type))
            try { publish(unit) } catch (error: IOException) {
                if (previous == null) unit.reps.remove(rep) else unit.reps[rep] = previous
                file.delete(); abort(); throw error
            }
            editors.remove(this)
            unit.reserved -= reservation
            account(unit)
            previous?.file?.delete()
            trimAfterWrite(ticket.key,unit)
        }
        override fun abort() = synchronized(this@DiskMediaCache) {
            if (!editors.remove(this)) return@synchronized
            try { output.close() } finally {
                part.delete()
                unit(ticket.key)?.let {
                    it.reserved -= reservation
                    account(it)
                    if (it.pending == 0 && it.reserved == 0L && it.reps.isEmpty() && it.blocked.isEmpty()) {
                        entries.remove(ticket.key)
                        it.dir.deleteRecursively()
                    }
                }
                emitUsage()
            }
        }
    }
    private companion object { const val MANIFEST_ALLOWANCE = 512L }
}
