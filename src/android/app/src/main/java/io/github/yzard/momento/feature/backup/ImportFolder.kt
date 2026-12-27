package io.github.yzard.momento.feature.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import io.github.yzard.momento.core.database.BackupAssetDao
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val IMPORT_VOLUME = "momento_documents"

internal fun importFolder(context: Context): Uri? =
    context.getSharedPreferences("folder_backup", Context.MODE_PRIVATE)
        .getString("tree", null)?.let(Uri::parse)

internal fun setImportFolder(context: Context, tree: Uri?) {
    val previous = importFolder(context)
    val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
    if (tree != null) context.contentResolver.takePersistableUriPermission(tree, read)
    context.getSharedPreferences("folder_backup", Context.MODE_PRIVATE).edit().putString("tree", tree?.toString()).apply()
    if (previous != null && previous != tree) {
        try {
            context.contentResolver.releasePersistableUriPermission(previous, read)
        } catch (_: SecurityException) {
            // The provider already revoked this grant.
        }
    }
}

internal fun isImportMedia(name: String, size: Long, extensions: Set<String>): Boolean =
    size > 0 && !name.startsWith(".") && name.contains('.') && "." + name.substringAfterLast('.').lowercase() in extensions

internal suspend fun scanImportFolder(
    context: Context,
    tree: Uri,
    assets: BackupAssetDao,
    extensions: Set<String>,
    generation: String?,
): Set<String> = withContext(Dispatchers.IO) {
    val folders = ArrayDeque<String>()
    folders.add(DocumentsContract.getTreeDocumentId(tree))
    val seen = mutableSetOf<String>()
    val files = mutableSetOf<String>()
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    while (folders.isNotEmpty()) {
        val folder = folders.removeFirst()
        if (!seen.add(folder)) continue
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder)
        val cursor = context.contentResolver.query(children, columns, null, null, null)
            ?: throw IOException("Import folder is unavailable")
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getString(0) ?: continue
                val name = it.getString(1) ?: continue
                if (name.startsWith(".")) continue
                val mime = it.getString(2) ?: continue
                if (mime == Document.MIME_TYPE_DIR) {
                    folders.add(id)
                    continue
                }
                val size = it.getLong(3)
                if (!isImportMedia(name, size, extensions)) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                val modified = it.getLong(4)
                val token = UUID.nameUUIDFromBytes("$generation:$uri:$modified:$size".toByteArray()).toString()
                val asset = discoveredAsset(uri, 0, IMPORT_VOLUME, generation, name, mime, size,
                    modified / 1000, modified, "Import Folder").copy(clientAssetId = token)
                files.add(uri)
                if (assets.insertDiscovered(asset) == -1L) {
                    assets.reconcileDiscovered(uri, IMPORT_VOLUME, token, asset.operationId, name, mime, size,
                        asset.modifiedAt, modified, asset.folder)
                }
            }
        }
    }
    files
}
