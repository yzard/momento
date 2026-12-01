package io.github.yzard.momento.feature.faces

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacesScreenTest {
    @Test fun avatarUsesTheDetectionEntryAndOnlyLegacyKeysTrackMutations() {
        val group = io.github.yzard.momento.core.model.FaceGroup(9,1,1,7,"v")
        val detection = io.github.yzard.momento.core.model.FaceDetection(7,1,0,0.0,0.0,0.2,0.2,"v")
        org.junit.Assert.assertEquals(detection.cropRef("https://fixture.test",0), group.coverRef("https://fixture.test",1))
        org.junit.Assert.assertEquals("https://fixture.test/api/v1/faces/detections/7/thumbnail", group.coverRef("https://fixture.test",0).url)
        val legacy = group.copy(representativeCropVersion = null)
        org.junit.Assert.assertNull(legacy.coverRef("https://fixture.test",1).assetVersion)
        org.junit.Assert.assertNotEquals(legacy.coverRef("https://fixture.test",0).url, legacy.coverRef("https://fixture.test",1).url)
    }

    @Test
    fun mergeRequiresTwoGroupsAndNoActiveRequest() {
        assertFalse(canMergeFaceGroups(emptySet(), working = false))
        assertFalse(canMergeFaceGroups(setOf(1), working = false))
        assertTrue(canMergeFaceGroups(setOf(1, 2), working = false))
        assertFalse(canMergeFaceGroups(setOf(1, 2), working = true))
    }
}
