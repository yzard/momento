package io.github.yzard.momento.core.cache

import java.io.File
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CacheUsageTest {
    @get:Rule val temporary = TemporaryFolder(File(requireNotNull(System.getProperty("java.io.tmpdir"))))
    @Test fun liveTotalsIncludeReservationsAndTileEvictions() {
        val disk = DiskMediaCache(temporary.newFolder(),65536)
        val flow = disk.usage
        disk.deleteMapTilesExcept("login","v",null)
        val ticket = disk.prepare("unit",1,"version")
        val writer = disk.beginRep(ticket,MediaRep.tiny,128,null)!!
        assertTrue(flow.value.bytes >= 128)
        writer.append(Buffer().write(ByteArray(128)),0,128)
        writer.complete()
        disk.discardEmpty(ticket)
        val cost = flow.value.bytes
        assertEquals(1,flow.value.mediaItems)
        repeat(4) { disk.putMapTile("login","v",it.toString(),emptyList(),1000L) }
        assertEquals(cost + 4 * 258,flow.value.bytes)
        disk.resize(4096)
        assertEquals(3,flow.value.mapTiles)
        assertEquals(1,flow.value.mediaItems)
        assertEquals(cost + 3 * 258,flow.value.bytes)
        assertEquals(4096L,flow.value.budgetBytes)
        assertNull(disk.readMapTile("login","v","0",1000))
        disk.clear()
        assertEquals(CacheUsage(0,0,0,4096),flow.value)
    }

    @Test fun logoutRemovesOnlyTheSelectedNamespacesEntries() {
        val disk = DiskMediaCache(temporary.newFolder(), 65536)
        for (namespace in listOf("first", "second")) {
            val key = mediaUnitKey(namespace, 42, "asset")
            val ticket = disk.prepare(key, 42, "asset")
            val writer = disk.beginRep(ticket, MediaRep.tiny, 128, null)!!
            writer.append(Buffer().write(ByteArray(128)), 0, 128)
            writer.complete()
            disk.discardEmpty(ticket)
            disk.deleteMapTilesExcept(namespace, "v", null)
            disk.putMapTile(namespace, "v", "tile", emptyList(), 1000)
        }
        disk.deleteNamespace("first")
        assertNull(disk.currentMapVersion("first"))
        assertNull(disk.readMapTile("first", "v", "tile", 1001))
        assertNull(disk.readUnit(mediaUnitKey("first", 42, "asset"), MediaRep.tiny, 1001))
        assertEquals("v", disk.currentMapVersion("second"))
        assertNotNull(disk.readMapTile("second", "v", "tile", 1001))
        disk.readUnit(mediaUnitKey("second", 42, "asset"), MediaRep.tiny, 1001).use { assertNotNull(it) }
        assertEquals(1, disk.usage.value.mediaItems)
        assertEquals(1, disk.usage.value.mapTiles)
    }
}
