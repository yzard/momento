package io.github.yzard.momento.core.cache

import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString.Companion.encodeUtf8

enum class MediaRep { thumbnail, tiny, preview }

data class MediaAssetRef(val url: String, val mediaId: Long, val assetVersion: String?, val rep: MediaRep) {
    val unitHeader get() = assetVersion?.let { "$mediaId;$it" }
    fun unitKey(namespace: String?): String? {
        if (namespace == null || assetVersion == null) return null
        val origin = url.toHttpUrl().newBuilder().encodedPath("/").query(null).fragment(null).build().toString().removeSuffix("/")
        val scope = "$origin\n$namespace".encodeUtf8().sha256().hex()
        return "$scope\n$mediaId\n$assetVersion".encodeUtf8().sha256().hex()
    }
    fun loadKey(namespace: String?) = unitKey(namespace)?.let { "$it#$rep" } ?: url
    companion object { const val HEADER = "Momento-Cache-Unit" }
}

