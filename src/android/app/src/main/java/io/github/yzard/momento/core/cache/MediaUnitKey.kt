package io.github.yzard.momento.core.cache

import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString.Companion.encodeUtf8

enum class MediaRep { thumbnail, tiny, preview }

internal fun mediaNamespaceKey(origin: String, login: String): String {
    val server = origin.toHttpUrl().newBuilder().encodedPath("/").query(null).fragment(null).build().toString().removeSuffix("/")
    return "$server\n$login".encodeUtf8().sha256().hex()
}
internal fun mediaUnitKey(namespaceKey: String, id: Long, version: String) =
    "$namespaceKey\n$id\n$version".encodeUtf8().sha256().hex()

data class MediaAssetRef(val url: String, val mediaId: Long, val assetVersion: String?, val rep: MediaRep) {
    val unitHeader get() = assetVersion?.let { "$mediaId;$it" }
    fun unitKey(namespace: String?): String? {
        if (namespace == null || assetVersion == null) return null
        return mediaUnitKey(mediaNamespaceKey(url,namespace),mediaId,assetVersion)
    }
    fun loadKey(namespace: String?) = unitKey(namespace)?.let { "$it#$rep" } ?: url
    companion object { const val HEADER = "Momento-Cache-Unit" }
}

