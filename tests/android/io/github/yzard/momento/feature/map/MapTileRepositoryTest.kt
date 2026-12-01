package io.github.yzard.momento.feature.map

import io.github.yzard.momento.core.cache.DiskMediaCache
import io.github.yzard.momento.core.model.BoundingBox
import io.github.yzard.momento.core.model.MapCluster
import io.github.yzard.momento.core.model.MapClustersResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File

class MapTileRepositoryTest {
    @get:Rule val temporary = TemporaryFolder(File(requireNotNull(System.getProperty("java.io.tmpdir"))))
    @Test fun revisitsAndOfflineReopenUseOnlyCurrentVersion() = runBlocking {
        val folder = temporary.newFolder()
        var disk = DiskMediaCache(folder,65536)
        var online = true
        var version = "v1"
        val calls = mutableListOf<BoundingBox>()
        val bounds = BoundingBox(3.0,1.0,3.0,1.0)
        val marker = MapCluster("c",2.0,2.0,1,1,"asset")
        fun open() = MapTileRepository(this,{disk},{"login"},{version},{ b,_ ->
            calls.add(b)
            MapClustersResponse(if (MapTileGrid.inside(b,marker)) listOf(marker) else emptyList(),1,version)
        },{online})
        var repo = open()
        try {
            repo.load(bounds,5) { assertEquals(listOf(marker),it) }
            repo.load(bounds,6) {}
            repo.load(bounds.copy(west=1.5),4) {}
            assertEquals(2,calls.size)
            repo.close()
            disk = DiskMediaCache(folder,65536)
            repo = open()
            assertFalse(repo.check(false))
            online = false
            repo.load(bounds,5) { assertEquals(listOf(marker),it) }
            online = true
            repo.load(bounds.copy(east=92.0),5) {}
            repo.load(bounds.copy(east=92.0),5) {}
            assertEquals(3,calls.size)
            assertEquals(BoundingBox(45.0,0.0,180.0,90.0),calls.last())
            version="v2"
            assertTrue(repo.check(false))
            assertEquals(0,disk.usage.value.mapTiles)
            repo.load(bounds,5) {}
            assertEquals(4,calls.size)
            version="v3"
            repo.load(bounds,7) {}
            assertEquals("v3",disk.currentMapVersion("login"))
            assertEquals(1,disk.usage.value.mapTiles)
        } finally { repo.close() }
    }
    @Test fun legacyEndpointIsRememberedAndOnlyExpiredTilesMiss() = runBlocking {
        val disk = DiskMediaCache(temporary.newFolder(),65536)
        var checks = 0
        var clusters = 0
        val repo = MapTileRepository(this,{disk},{"old-server"},{
            checks++
            throw retrofit2.HttpException(retrofit2.Response.error<Unit>(404,"missing".toResponseBody()))
        },{ _,_ -> clusters++; MapClustersResponse(emptyList(),0) },{true})
        try {
            val bounds = BoundingBox(3.0,1.0,3.0,1.0)
            repo.check(false)
            repo.load(bounds,5) {}
            repo.check(false)
            repo.load(bounds,5) {}
            assertEquals(1,checks)
            assertEquals(1,clusters)
            val id = MapTileGrid.visible(bounds,5).single().id
            disk.putMapTile("old-server","legacy",id,emptyList(),System.currentTimeMillis()-600_000)
            repo.load(bounds,5) {}
            assertEquals(2,clusters)
        } finally { repo.close() }
    }

}
