package io.github.yzard.momento.app

import io.github.yzard.momento.core.media.loading.MediaPrefetcher
import io.github.yzard.momento.core.media.loading.MediaLoadSession
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import io.github.yzard.momento.feature.backup.importFolder
import io.github.yzard.momento.feature.backup.scheduleFolderScan
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.feature.map.initializeOpenStreetMap

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        MediaLoadSession.begin()
        if (importFolder(this) != null) lifecycleScope.launch {
            scheduleFolderScan(applicationContext, SettingsStore(applicationContext).settings.first().mobileDataEnabled)
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations || MediaPrefetcher.focusedPreviewKey == null) MediaLoadSession.end()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        initializeOpenStreetMap(this)
        val settingsStore = SettingsStore(this)
        val tokenStore = EncryptedTokenStore(this)
        val repository = MomentoRepository(settingsStore, tokenStore, NetworkClient(tokenStore, io.github.yzard.momento.core.cache.MediaCacheStore.get(this)))
        setContent { MomentoApplication(settingsStore, repository, tokenStore) }
    }
}
