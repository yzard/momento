package io.github.yzard.momento.core.data

import io.github.yzard.momento.core.media.loading.MediaLoadSession
import io.github.yzard.momento.core.model.*
import io.github.yzard.momento.core.network.MomentoApi
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.core.network.basicAuthorization
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.RequestBody
import okhttp3.Request
import okhttp3.OkHttpClient
import coil.ImageLoader
import android.content.Context
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import io.github.yzard.momento.core.cache.mediaNamespaceKey
import java.io.File

class MomentoRepository(
    private val settingsStore: SettingsStore,
    private val tokenStore: EncryptedTokenStore,
    private val networkClient: NetworkClient,
) :
    AuthenticatedMediaRepository,
    BackupRepository,
    AdministrationRepository,
    AccountRepository,
    AndroidUpdateRepository {
    private suspend fun api(): MomentoApi = networkClient.api(requireNotNull(settingsStore.settings.first().origin) { "Choose a server first" })

    override suspend fun capabilities(origin: String): Capabilities = networkClient.api(origin).let { service ->
        service.capabilities().also { capabilities ->
            MediaLoadSession.configure(service, capabilities.features.mediaLoadSessions, capabilities.thumbnailsMaxSize)
        }
    }
    suspend fun login(username: String, password: String): User {
        val service = api()
        val tokens = service.login(basicAuthorization(username, password))
        withContext(Dispatchers.Main.immediate) {
            MediaLoadSession.rotateIdentity()
        }
        tokenStore.saveLoginTokens(tokens)
        return try {
            service.currentUser()
        } catch (error: IOException) {
            tokenStore.clear()
            throw error
        } catch (error: HttpException) {
            tokenStore.clear()
            throw error
        } catch (error: SerializationException) {
            tokenStore.clear()
            throw error
        }
    }
    fun completeLogin() = tokenStore.markAuthenticated()
    fun requirePasswordChange() = tokenStore.markAuthenticationIncomplete()
    suspend fun currentUser(): User = api().currentUser()
    suspend fun logout(clearLocalBackupState: suspend () -> Unit = {}) {
        withContext(Dispatchers.Main.immediate) {
            MediaLoadSession.reset()
        }
        val refresh = tokenStore.refreshToken()
        val namespaceKey = currentNamespaceKey()
        runBestEffortLogout(
            remoteLogout = {
                if (refresh != null) api().logout(LogoutRequest(refresh))
            },
            clearLocalState = {
                withContext(NonCancellable) {
                    try {
                        clearLocalBackupState()
                    } finally {
                        tokenStore.clear()
                        if (namespaceKey != null) networkClient.cacheStore.deleteNamespace(namespaceKey)
                    }
                }
            },
        )
    }
    suspend fun timelinePage(
        cursor: String?,
        groupBy: String,
        search: String,
        mediaType: String?,
        classification: String?,
        direction: String,
        anchorDate: String,
    ): TimelineResponse = api().timeline(
        timelineRequest(cursor, groupBy, search, mediaType, classification, direction, anchorDate),
    )
    suspend fun albums(): List<Album> = api().albums().albums
    suspend fun createAlbum(name: String, description: String?, mediaIds: List<Long>): AlbumDetail =
        api().createAlbum(AlbumCreateRequest(name, description, mediaIds))
    suspend fun deleteAlbum(id: Long): MessageResponse = api().deleteAlbum(AlbumIdRequest(id))
    suspend fun album(id: Long): AlbumDetail = api().album(AlbumIdRequest(id))
    suspend fun updateAlbum(id: Long, name: String?, description: String?, coverMediaId: Long?): Album = api().updateAlbum(AlbumUpdateRequest(id, name, description, coverMediaId))
    suspend fun addAlbumMedia(id: Long, mediaIds: List<Long>): MessageResponse = api().addAlbumMedia(AlbumMediaRequest(id, mediaIds))
    suspend fun removeAlbumMedia(id: Long, mediaIds: List<Long>): MessageResponse = api().removeAlbumMedia(AlbumMediaRequest(id, mediaIds))
    suspend fun reorderAlbumMedia(id: Long, mediaIds: List<Long>): MessageResponse = api().reorderAlbumMedia(AlbumMediaRequest(id, mediaIds))
    suspend fun places(cursor: String?): PlacesResponse = api().places(pagedListRequest(cursor))
    suspend fun place(placeId: String, cursor: String?): PlaceResponse = api().place(PlaceRequest(placeId, cursor, 100))
    suspend fun placeCover(placeId: String): ByteArray = api().placeCover(placeId).bytes()
    suspend fun faces(cursor: String?): FacesResponse = api().faces(pagedListRequest(cursor))
    private val faceRevisionState = kotlinx.coroutines.flow.MutableStateFlow(0)
    val faceRevision: kotlinx.coroutines.flow.StateFlow<Int> = faceRevisionState
    suspend fun rejectFaces(request: RejectFacesRequest): RejectFacesResponse = api().rejectFaces(request).also { faceRevisionState.value += 1 }
    suspend fun faceCrop(id: Long): ByteArray = api().faceCrop(id).bytes()
    suspend fun faceGroup(id: Long): FaceGroupMediaResponse = api().face(FaceGroupRequest(id))
    suspend fun faceThumbnail(id: Long): ByteArray = api().faceThumbnail(id).bytes()
    suspend fun mergeFaces(ids: List<Long>): FaceMergeResponse = api().mergeFaces(FaceMergeRequest(ids)).also { faceRevisionState.value += 1 }
    suspend fun trash(): List<TrashMedia> = api().trash().items
    suspend fun restore(ids: List<Long>): MessageResponse = api().restore(MediaIdsRequest(ids))
    suspend fun deleteForever(ids: List<Long>): MessageResponse = api().deleteForever(MediaIdsRequest(ids))
    suspend fun emptyTrash(): MessageResponse = api().emptyTrash()
    suspend fun duplicateGroups(cursor: String?): DeduplicateGroupsResponse = api().duplicates(PageRequest(cursor, 20))
    suspend fun moveToTrash(ids: List<Long>): MessageResponse = api().moveToTrash(MediaIdsRequest(ids))
    override suspend fun users(): UsersResponse = api().users()
    override suspend fun generationConcurrency(id: Long, limit: Int?): User = api().generationConcurrency(kotlinx.serialization.json.buildJsonObject {
        put("userId", kotlinx.serialization.json.JsonPrimitive(id))
        put("generationConcurrency", kotlinx.serialization.json.JsonPrimitive(limit))
    })
    override suspend fun createUser(username: String, email: String, password: String, role: String?): User = api().createUser(AdminUserCreateRequest(username, email, password, role))
    override suspend fun updateUser(id: Long, role: String?, active: Boolean?): User = api().updateUser(AdminUserUpdateRequest(id, role, active))
    override suspend fun deleteUser(id: Long): MessageResponse = api().deleteUser(AdminUserIdRequest(id))
    override suspend fun localImport(): MessageResponse = api().triggerLocalImport()
    override suspend fun importStatus(): ImportStatus = api().importStatus()
    override suspend fun generateMetadata(): MetadataActionResponse = api().generateMetadata(EmptyRequest())
    override suspend fun cancelMetadata(): MetadataActionResponse = api().cancelMetadata(EmptyRequest())
    override suspend fun metadataStatus(): MetadataStatus = api().metadataStatus(EmptyRequest())
    override suspend fun cleanMetadata(): MetadataActionResponse = api().cleanMetadata(EmptyRequest())
    override suspend fun startAi(): AiActionResponse = api().startAi()
    override suspend fun aiStatus(): AiStatusResponse = api().aiStatus()
    override suspend fun cancelAi(): AiActionResponse = api().cancelAi()
    override suspend fun cleanAi(): AiActionResponse = api().cleanAi()
    override suspend fun updateAiSchedule(feature: String, cronExpression: String): AiFeatureSchedule =
        api().updateAiSchedule(AiScheduleUpdateRequest(feature, cronExpression))
    override suspend fun startAiFeature(feature: String): AiActionResponse = api().startAiFeature(feature)
    override suspend fun cancelAiFeature(feature: String): AiActionResponse = api().cancelAiFeature(feature)
    override suspend fun cleanAiFeature(feature: String): AiActionResponse = api().cleanAiFeature(feature)
    private suspend fun currentNamespaceKey(): String? {
        val login = cacheNamespace() ?: return null
        val origin = settingsStore.settings.first().origin ?: return null
        return mediaNamespaceKey(origin,login)
    }
    internal suspend fun mapNamespace(): String = currentNamespaceKey() ?: throw CancellationException("Map session ended")
    suspend fun mapVersion(): String = api().mapVersion(emptyMap()).mapVersion
    suspend fun mapClusters(bounds: BoundingBox, zoom: Int): MapClustersResponse = api().mapClusters(MapClustersRequest(bounds, zoom))
    suspend fun mapMedia(bounds: BoundingBox, prefixes: List<String>): List<Media> = api().mapMedia(MapMediaRequest(bounds, prefixes)).items
    override suspend fun changePassword(current: String, updated: String): MessageResponse {
        val response = api().changePassword(ChangePasswordRequest(current, updated))
        tokenStore.clear()
        return response
    }
    suspend fun originalUrl(mediaId: Long): String = mediaUrl(mediaId, "original")
    override fun cacheNamespace() = tokenStore.mediaCacheNamespace()
    suspend fun previewUrl(mediaId: Long): String = mediaUrl(mediaId, "preview")
    override suspend fun thumbnailUrl(mediaId: Long, tiny: Boolean): String = mediaUrl(mediaId, if (tiny) "thumbnail/tiny" else "thumbnail")
    override suspend fun trashThumbnailUrl(mediaId: Long): String =
        "${requireNotNull(settingsStore.settings.first().origin)}/api/v1/trash/$mediaId/thumbnail"
    private suspend fun mediaUrl(mediaId: Long, suffix: String): String = "${requireNotNull(settingsStore.settings.first().origin)}/api/v1/media/$mediaId/$suffix"
    fun authorizationHeader(): String? = tokenStore.accessToken()?.let { "Bearer $it" }
    fun authenticatedHttpClient(): OkHttpClient = networkClient.httpClient()
    override fun authenticatedImageLoader(context: Context): ImageLoader = networkClient.imageLoader(context)
    suspend fun downloadOriginal(mediaId: Long, destination: File) =
        downloadToFile(originalUrl(mediaId), destination)
    override suspend fun downloadAndroidApk(destination: File) {
        val origin = requireNotNull(settingsStore.settings.first().origin).trimEnd('/')
        downloadToFile("$origin/momento-android.apk", destination)
    }
    private suspend fun downloadToFile(url: String, destination: File) = withContext(Dispatchers.IO) {
        val parent = destination.parentFile
        if (parent == null || (!parent.isDirectory && !parent.mkdirs())) {
            throw IOException("Could not create the download cache")
        }
        val request = Request.Builder().url(url).build()
        authenticatedHttpClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download failed with status ${response.code}")
            val body = response.body ?: throw IOException("Download returned no content")
            body.byteStream().use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    override suspend fun registerBackupDevice(deviceId: String, deviceName: String): BackupDeviceRegisterResponse = api().registerDevice(BackupDeviceRegisterRequest(deviceId, deviceName))
    override suspend fun prepareBackupBatch(request: BackupBatchPrepareRequest): BackupBatchResponse = api().prepareBatch(request)
    override suspend fun backupBatchStatus(request: BackupUploadIdsRequest): BackupBatchResponse = api().batchStatus(request)
    override suspend fun uploadBackupBatch(body: RequestBody): BackupBatchResponse = api().uploadBatch(body)
    override suspend fun createBackupUpload(request: BackupUploadCreateRequest): BackupUploadResponse = api().createUpload(request)
    override suspend fun backupUploadStatus(uploadId: String): BackupUploadResponse = api().uploadStatus(BackupUploadIdRequest(uploadId))
    override suspend fun uploadBackupChunk(uploadId: String, range: String, contentHash: String, body: RequestBody): BackupUploadResponse = api().uploadChunk(uploadId, range, contentHash, body)
    override suspend fun completeBackupUpload(uploadId: String): BackupUploadResponse = api().completeUpload(BackupUploadIdRequest(uploadId))
    override suspend fun cancelBackupUpload(uploadId: String): BackupUploadResponse = api().cancelUpload(BackupUploadIdRequest(uploadId))
}

internal suspend fun runBestEffortLogout(
    remoteLogout: suspend () -> Unit,
    clearLocalState: suspend () -> Unit,
) {
    try {
        remoteLogout()
    } catch (error: Exception) {
        if (error is CancellationException) throw error
    } finally {
        clearLocalState()
    }
}

fun timelineRequest(
    cursor: String?,
    groupBy: String,
    search: String,
    mediaType: String?,
    classification: String?,
    direction: String,
    anchorDate: String,
): TimelineRequest = TimelineRequest(
    cursor,
    100,
    groupBy,
    search,
    mediaType,
    classification,
    direction,
    anchorDate,
)

fun pagedListRequest(cursor: String?): PageRequest = PageRequest(cursor, 100)
