package io.github.yzard.momento.core.media.loading

import android.content.Context
import android.net.ConnectivityManager

object UpgradePolicy {
    fun metered(context: Context) = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
    fun eligible(image: Boolean, pixels: Int, thumbnail: Int, metered: Boolean) = image && pixels > thumbnail * 0.75 && !metered
}
