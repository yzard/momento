package io.github.yzard.momento.core.media.loading

import org.junit.Assert.*
import org.junit.Test

class UpgradePolicyTest {
    @Test fun requiresLargeVisibleImageOnUnmeteredNetwork() {
        assertTrue(UpgradePolicy.eligible(true, 301, 400, false))
        assertFalse(UpgradePolicy.eligible(true, 300, 400, false))
        assertFalse(UpgradePolicy.eligible(true, 800, 400, true))
        assertFalse(UpgradePolicy.eligible(false, 800, 400, false))
    }
}
