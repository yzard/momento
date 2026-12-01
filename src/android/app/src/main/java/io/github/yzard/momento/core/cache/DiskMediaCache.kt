package io.github.yzard.momento.core.cache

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
    private class UnitRecord(val dir: File, val id: Long, val version: String, val incarnation: String) {
        val reps = mutableMapOf<MediaRep, RepFile>()
        val blocked = mutableSetOf<MediaRep>()
        val manifest get() = File(dir,"unit.meta")
        var pending = 0
        var reserved = 0L
        var metadataBytes = 0L
        val cost get() = reps.values.sumOf { it.bytes } + reserved + metadataBytes
    }
    private val units = LinkedHashMap<String, UnitRecord>(16,0.75f,true)
    private val editors = mutableSetOf<RepEditor>()
    private var initialized = false

    private fun initialize() {
        if (initialized) return
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Could not open media units")
        root.listFiles().orEmpty().sortedBy { File(it,"unit.meta").lastModified() }.forEach { dir ->
            try {
                val meta = File(dir,"unit.meta")
                val properties = Properties().apply { meta.inputStream().use { load(it) } }
                val unit = UnitRecord(dir,requireNotNull(properties.getProperty("mediaId")?.toLongOrNull()),requireNotNull(properties.getProperty("version")),UUID.randomUUID().toString())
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
                else { unit.metadataBytes = meta.length(); units[dir.name] = unit }
            } catch (_: IOException) { dir.deleteRecursively() }
            catch (_: IllegalArgumentException) { dir.deleteRecursively() }
        }
        initialized = true
        trim()
    }

    private fun publish(unit: UnitRecord) {
        if (!unit.dir.isDirectory && !unit.dir.mkdirs()) throw IOException("Could not create media unit")
        val properties = Properties().apply {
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
        } finally { part.delete() }
    }

    @Synchronized fun prepare(key: String, id: Long, version: String): Ticket {
        initialize()
        val unit = units.getOrPut(key) { UnitRecord(File(root,key),id,version,UUID.randomUUID().toString()) }
        unit.pending++
        return Ticket(key,unit.incarnation)
    }

    @Synchronized fun readUnit(key: String, rep: MediaRep, now: Long): CachedMediaSnapshot? {
        initialize()
        val unit = units[key] ?: return null
        val data = unit.reps[rep] ?: return null
        return try {
            val input = FileInputStream(data.file)
            unit.manifest.setLastModified(now)
            CachedMediaSnapshot(key,data.file.name,data.bytes,CachedMediaMetadata(data.type,null,null,now),input,data.file)
        } catch (_: IOException) { evictUnit(key); null }
    }

    @Synchronized fun beginRep(ticket: Ticket, rep: MediaRep, length: Long, type: String?): CacheEditor? {
        val unit = units[ticket.key] ?: return null
        if (unit.incarnation != ticket.incarnation || rep in unit.blocked || editors.any { it.ticket == ticket && it.rep == rep }) return null
        val available = budget / 8 - unit.cost - MANIFEST_ALLOWANCE
        if (length > available || available <= 0) {
            unit.blocked.add(rep); publish(unit); trim()
            return null
        }
        if (!unit.dir.isDirectory && !unit.dir.mkdirs()) throw IOException("Could not create media unit")
        val file = File(unit.dir,"${UUID.randomUUID()}.part")
        val reservation = maxOf(0L,length) + MANIFEST_ALLOWANCE
        val editor = RepEditor(ticket,rep,file,file.sink().buffer(),length,type,reservation)
        editors.add(editor)
        unit.reserved += reservation
        trim()
        return editor
    }

    @Synchronized fun evictUnit(key: String) {
        initialize()
        editors.filter { it.ticket.key == key }.forEach { it.abort() }
        units.remove(key)?.dir?.deleteRecursively()
    }
    @Synchronized fun discardEmpty(ticket: Ticket) {
        val unit = units[ticket.key] ?: return
        if (unit.incarnation != ticket.incarnation) return
        unit.pending--
        if (unit.pending == 0 && unit.reps.isEmpty() && unit.blocked.isEmpty() && unit.reserved == 0L)
            evictUnit(ticket.key)
    }
    private fun trim() {
        units.filterValues { it.cost > budget / 8 }.keys.toList().forEach(::evictUnit)
        var total = units.values.sumOf { it.cost } + aux.usedBytes()
        while (total > budget && units.isNotEmpty()) {
            val first = units.entries.first()
            total -= first.value.cost
            evictUnit(first.key)
        }
    }
    @Synchronized fun resize(bytes: Long) { initialize(); budget = bytes; aux.resize(bytes / 8); trim() }
    @Synchronized fun clear() { initialize(); units.keys.toList().forEach(::evictUnit); aux.clear() }
    @Synchronized fun snapshot(key: String, now: Long) = aux.snapshot(key,now)
    @Synchronized fun begin(key: String, length: Long, metadata: CachedMediaMetadata): CacheEditor? {
        initialize()
        return aux.begin(key,length,metadata).also { trim() }
    }
    @Synchronized fun revalidated(snapshot: CachedMediaSnapshot, now: Long) { aux.revalidated(snapshot,now); trim() }
    @Synchronized fun remove(key: String) = aux.remove(key)
    @Synchronized fun removePrefix(prefix: String) = aux.removePrefix(prefix)

    private inner class RepEditor(val ticket: Ticket, val rep: MediaRep, val part: File, val output: BufferedSink,
        val expected: Long, val type: String?, var reservation: Long) : CacheEditor {
        private var written = 0L
        override fun append(source: Buffer, offset: Long, count: Long) = synchronized(this@DiskMediaCache) {
            if (this !in editors) return@synchronized
            val unit = units.getValue(ticket.key)
            if (expected >= 0 && count > expected - written) { abort(); return@synchronized }
            if (expected < 0) {
                if (count > budget / 8 - unit.cost) {
                    unit.blocked.add(rep); abort(); publish(unit); trim(); return@synchronized
                }
                reservation += count
                unit.reserved += count
                trim()
                if (this !in editors) return@synchronized
            }
            source.copyTo(output.buffer,offset,count)
            output.emitCompleteSegments()
            written += count
        }
        override fun complete() = synchronized(this@DiskMediaCache) {
            if (this !in editors) return@synchronized
            val unit = units[ticket.key]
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
            previous?.file?.delete()
            trim()
        }
        override fun abort() = synchronized(this@DiskMediaCache) {
            if (!editors.remove(this)) return@synchronized
            try { output.close() } finally {
                part.delete()
                units[ticket.key]?.let {
                    it.reserved -= reservation
                    if (it.pending == 0 && it.reserved == 0L && it.reps.isEmpty() && it.blocked.isEmpty()) {
                        units.remove(ticket.key)
                        it.dir.deleteRecursively()
                    }
                }
            }
        }
    }
    private companion object { const val MANIFEST_ALLOWANCE = 512L }
}
