package io.github.yzard.momento.core.cache

import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString.Companion.encodeUtf8

enum class CacheSubject { media, faceCrop }

enum class MediaRep { thumbnail, tiny, preview }

internal fun mediaNamespaceKey(origin: String, login: String): String {
    val server = origin.toHttpUrl().newBuilder().encodedPath("/").query(null).fragment(null).build().toString().removeSuffix("/")
    return "$server\n$login".encodeUtf8().sha256().hex()
}
internal fun mediaUnitKey(namespaceKey: String, id: Long, version: String, subject: CacheSubject): String {
    val identity = when (subject) {
        CacheSubject.media -> "$namespaceKey\n$id\n$version"
        CacheSubject.faceCrop -> "$namespaceKey\nface\n$id\n$version"
    }
    return identity.encodeUtf8().sha256().hex()
}

data class MediaAssetRef(
    val url: String,
    val mediaId: Long,
    val assetVersion: String?,
    val rep: MediaRep,
    val subject: CacheSubject,
) {
    val unitHeader get() = assetVersion?.let { version ->
        if (subject == CacheSubject.faceCrop) "face:$mediaId;$version" else "$mediaId;$version"
    }

    fun unitKey(namespace: String?): String? {
        if (namespace == null || assetVersion == null) return null
        return mediaUnitKey(mediaNamespaceKey(url,namespace),mediaId,assetVersion,subject)
    }
    fun loadKey(namespace: String?) = unitKey(namespace)?.let { "$it#$rep" } ?: url
    companion object {
        const val HEADER = "Momento-Cache-Unit"
        fun faceCrop(url: String, faceId: Long, cropVersion: String?) =
            MediaAssetRef(url, faceId, cropVersion, MediaRep.thumbnail, CacheSubject.faceCrop)
        fun thumbnail(origin: String, id: Long, version: String?) =
            MediaAssetRef("$origin/api/v1/media/$id/thumbnail", id, version, MediaRep.thumbnail, CacheSubject.media)
    }
}

