import SwiftUI
import Observation

@MainActor @Observable final class AppModel {
    static let shared = AppModel()
    let api: APIClient
    var session: SavedSession?
    var capabilities: Capabilities?
    var cacheUsage = CacheUsage(bytes: 0, mediaItems: 0, mapTiles: 0, faceCrops:0, budgetBytes: 512 * 1048576)
    private var usageTask: Task<Void,Never>?
    var mapTiles: MapTileStore?
    var cache: MediaCache?
    var backup: BackupController?
    var error: String?
    private var operations = 0
    var busy: Bool { operations > 0 }
    var loginOrigin: String
    var trashedMedia: Set<Int64> = []
    var albumUpdates: [Int64: Album] = [:]
    var deletedAlbums: Set<Int64> = []
    var albumRevision = 0
    var theme: String { didSet { UserDefaults.standard.set(theme, forKey: "appearance") } }
    var cacheMB: Int { didSet { UserDefaults.standard.set(cacheMB, forKey: "cacheMB") } }

    init() {
        loginOrigin = UserDefaults.standard.string(forKey: "lastServerOrigin") ?? Bundle.main.object(forInfoDictionaryKey: "MomentoDefaultServerOrigin") as? String ?? ""
        theme = UserDefaults.standard.string(forKey: "appearance") ?? "system"
        cacheMB = UserDefaults.standard.object(forKey: "cacheMB") as? Int ?? 512
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 60
        configuration.timeoutIntervalForResource = 1800
        do {
            let saved = try SessionVault().read()
            session = saved
            if let saved { loginOrigin = saved.origin.absoluteString }
            api = APIClient(transport: URLSession(configuration: configuration, delegate: SameOriginDelegate(progress: nil), delegateQueue: nil), session: saved)
        } catch {
            api = APIClient(transport: URLSession(configuration: configuration, delegate: SameOriginDelegate(progress: nil), delegateQueue: nil), session: nil)
            self.error = error.localizedDescription
        }
    }

    #if targetEnvironment(macCatalyst)
    private(set) var inMenuBar = false

    func closeInterface() {
        inMenuBar = true
        trashedMedia = []
        deletedAlbums = []
        albumUpdates = [:]
        mapTiles?.close()
        Task { [api, cache] in
            await api.loads.end(api: api)
            await cache?.releaseMemory()
        }
    }

    func openInterface() {
        inMenuBar = false
    }
    #endif

    func prepareSession() async {
        guard let session else { return }
        if backup != nil { return }
        await perform {
            var base = try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
            let account = SHA256Key.value(session.origin.absoluteString + ":" + String(session.user.id))
            #if targetEnvironment(macCatalyst)
            base = base.appending(path: "io.github.yzard.momento.mac")
            #endif
            let oldCache = base.appending(path: "media")
            if FileManager.default.fileExists(atPath: oldCache.path) { try FileManager.default.removeItem(at: oldCache) }
            let cache = try MediaCache(root: base.appending(path: "media-v2/\(session.namespace)"), origin: session.origin,
                login: session.namespace, limit: self.cacheMB * 1024 * 1024)
            try await cache.setLimit(self.cacheMB * 1024 * 1024)
            self.observeCache(cache)
            self.mapTiles = MapTileStore(cache:cache, api:self.api, online: { MediaNetwork.shared.online })
            self.backup = try BackupController(api: self.api, root: base.appending(path: "backup/\(account)"))
            #if targetEnvironment(macCatalyst)
            self.backup?.schedule()
            #endif
            FolderWatcher.shared.connect(account: account, root: base.appending(path: "folders/" + account), model: self)
            self.capabilities = try await self.api.capabilities()
        }
    }

    func observeCache(_ cache: MediaCache) {
        self.cache = cache
        usageTask?.cancel()
        usageTask = Task { [weak self] in
            for await value in await cache.usageUpdates() {
                guard !Task.isCancelled else { return }
                self?.cacheUsage = value
            }
        }
    }

    func login(origin: String, username: String, password: String) async {
        await perform {
            #if DEBUG
            let url = try APIClient.origin(origin, allowHTTP: true)
            #else
            let url = try APIClient.origin(origin, allowHTTP: false)
            #endif
            self.session = try await self.api.login(origin: url, username: username, password: password)
            self.loginOrigin = url.absoluteString
            UserDefaults.standard.set(self.loginOrigin, forKey: "lastServerOrigin")
        }
        if session != nil { await prepareSession() }
    }

    func perform(_ operation: () async throws -> Void) async {
        operations += 1
        defer { operations -= 1 }
        do { try await operation() }
        catch is CancellationError { }
        catch let failure as URLError where failure.code == .cancelled { }
        catch { self.error = error.localizedDescription }
    }

    func trash(_ ids: Set<Int64>) async throws {
        let _: MessageResponse = try await api.call("media/delete", MediaIdsRequest(mediaIds: Array(ids)))
        trashedMedia.formUnion(ids)
    }

    func publishAlbum(_ detail: AlbumDetail) {
        albumUpdates[detail.id] = Album(id: detail.id, name: detail.name, description: detail.description, coverMediaId: detail.coverMediaId,
            coverAssetVersion: detail.coverAssetVersion, thumbnailMediaIds: Array(detail.media.prefix(4).map(\.id)), thumbnailAssetVersions: detail.media.prefix(4).map(\.assetVersion), mediaCount: Int64(detail.media.count), createdAt: detail.createdAt)
        albumRevision += 1
    }

    func logout(localOnly: Bool) async {
        await perform {
            if localOnly { try await self.api.forgetSession() } else { try await self.api.signOut() }
            await FolderWatcher.shared.disconnect()
            await self.backup?.stop()
            let previousCache = self.cache
            self.session = nil
            self.capabilities = nil
            self.usageTask?.cancel()
            self.mapTiles?.close()
            self.mapTiles = nil
            self.cache = nil
            self.cacheUsage = CacheUsage(bytes:0,mediaItems:0,mapTiles:0, faceCrops:0,budgetBytes:self.cacheMB * 1048576)
            self.backup = nil
            self.trashedMedia = []; self.albumUpdates = [:]; self.deletedAlbums = []; self.albumRevision = 0
            try await previousCache?.clear()
        }
    }
}
