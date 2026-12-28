import SwiftUI
import BackgroundTasks
import UniformTypeIdentifiers

@MainActor @Observable final class FolderWatcher: NSObject {
    static let shared = FolderWatcher()
    private(set) var menu: NSObject?
    private var key = ""
    private var root: URL?
    private weak var model: AppModel?
    private var worker: Task<Void, Never>?
    private(set) var folder: URL?
    private(set) var paused = false
    private(set) var status = "Choose a folder to start"
    private(set) var upload: FolderUpload?

    #if targetEnvironment(macCatalyst)
    func install() {
        let center = NotificationCenter.default
        center.addObserver(self, selector: #selector(command), name: .init("MomentoMenuCommand"), object: nil)
        center.addObserver(self, selector: #selector(selected), name: .init("MomentoFolder"), object: nil)
        if let path = Bundle.main.builtInPlugInsURL?.appending(path: "Menu.bundle"),
           let type = Bundle(url: path)?.principalClass as? NSObject.Type {
            menu = type.init()
        } else if !ProcessInfo.processInfo.environment.keys.contains("XCTestConfigurationFilePath") {
            AppModel.shared.error = "Could not load the Mac menu. Rebuild with build_mac.sh."
        }
    }

    #endif

    func connect(account: String, root: URL, model: AppModel) {
        self.model = model
        self.root = root
        key = "watch." + account
        folder = nil
        if let bookmark = UserDefaults.standard.data(forKey: key) {
            do {
                var stale = false
                folder = try URL(resolvingBookmarkData: bookmark, options: [.withoutUI], relativeTo: nil, bookmarkDataIsStale: &stale)
                if stale, let folder { try remember(folder) }
            } catch { publish("Choose the folder again to restore access."); return }
        }
        paused = UserDefaults.standard.bool(forKey: key + ".paused")
        restart()
    }

    func disconnect() async {
        #if !targetEnvironment(macCatalyst)
        BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: Self.identifier)
        #endif
        worker?.cancel()
        await worker?.value
        worker = nil
        model = nil
        folder = nil
        upload = nil
        publish("Sign in to import media")
    }

    #if targetEnvironment(macCatalyst)
    @objc private func command(_ notification: Notification) {
        switch notification.object as? String {
        case "show": AppModel.shared.openInterface()
        case "close": AppModel.shared.closeInterface()
        case "open":
            AppModel.shared.openInterface()
            UIApplication.shared.activateSceneSession(for: UISceneSessionActivationRequest(role: .windowApplication))
        case "toggle": toggle()
        case "remove": remove()
        default: break
        }
    }

    @objc private func selected(_ notification: Notification) {
        guard let url = notification.object as? URL, model?.session != nil else { return }
        select(url)
    }
    #endif

    private func remember(_ url: URL) throws {
        let granted = url.startAccessingSecurityScopedResource()
        defer { if granted { url.stopAccessingSecurityScopedResource() } }
        let bookmark = try url.bookmarkData(options: .minimalBookmark, includingResourceValuesForKeys: nil, relativeTo: nil)
        UserDefaults.standard.set(bookmark, forKey: key)
    }

    func select(_ url: URL) {
        guard model?.session != nil else { return }
        do { try remember(url) }
        catch { model?.error = error.localizedDescription; return }
        folder = url
        paused = false
        restart()
    }

    func toggle() { paused.toggle(); restart() }
    func remove() { UserDefaults.standard.removeObject(forKey: key); folder = nil; paused = false; restart() }

    private func publish(_ text: String) {
        status = text
        var state: [String: String] = [:]
        if let session = model?.session {
            state["status"] = text
            if let progress = upload?.progress, progress.total > 0 {
                state["summary"] = progress.summary
                state["volume"] = progress.volume
                state["fraction"] = String(progress.fraction)
            }
            state["account"] = session.user.username + " @ " + session.origin.absoluteString
            state["folder"] = folder?.path
            state["paused"] = String(paused)
        }
        NotificationCenter.default.post(name: .init("MomentoMenuState"), object: state)
    }

    #if !targetEnvironment(macCatalyst)
    static let identifier = "io.github.yzard.momento.ios.folder"
    func schedule() {
        BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: Self.identifier)
        guard folder != nil && !paused else { return }
        let request = BGProcessingTaskRequest(identifier: Self.identifier)
        request.requiresNetworkConnectivity = true
        request.earliestBeginDate = Date(timeIntervalSinceNow: 900)
        do { try BGTaskScheduler.shared.submit(request) }
        catch { status = "Background scan unavailable" }
    }

    func resume() {
        if folder != nil && !paused && upload?.controller.running != true { restart() }
    }

    func backgroundPass() async {
        resume()
        let pass = worker
        await withTaskCancellationHandler { await pass?.value } onCancel: { pass?.cancel() }
    }
    #endif

    private func restart() {
        let old = worker
        old?.cancel()
        upload = nil
        guard let model, let root, let session = model.session else { return }
        #if !targetEnvironment(macCatalyst)
        schedule()
        #endif
        UserDefaults.standard.set(paused, forKey: key + ".paused")
        guard let folder else { publish("Choose a folder to start"); return }
        guard !paused else { publish("Uploads paused"); return }
        publish("Checking folder…")
        worker = Task {
            await old?.value
            guard !Task.isCancelled else { return }
            do {
                let granted = folder.startAccessingSecurityScopedResource()
                defer { if granted { folder.stopAccessingSecurityScopedResource() } }
                let controller = try BackupController(api: model.api, root: root)
                let device = UserDefaults.standard.string(forKey: "folderDevice") ?? UUID().uuidString
                UserDefaults.standard.set(device, forKey: "folderDevice")
                let engine = FolderUpload(controller: controller, device: device)
                upload = engine
                controller.onStatus = { [weak self, weak engine] in
                    guard let self, let engine, self.upload === engine, !Task.isCancelled else { return }
                    self.publish(engine.controller.status)
                }
                #if targetEnvironment(macCatalyst)
                let activity = ProcessInfo.processInfo.beginActivity(options: [.background], reason: "Monitor import folder")
                defer { ProcessInfo.processInfo.endActivity(activity) }
                #endif
                while !Task.isCancelled, session.namespace == model.session?.namespace {
                    do {
                        if model.session?.user.mustChangePassword == false {
                            if model.capabilities == nil { model.capabilities = try await model.api.capabilities() }
                            if let caps = model.capabilities {
                                controller.cellular = model.backup?.cellular ?? false
                                let result = try await engine.scan(folder: folder, capabilities: caps)
                                try Task.checkCancellation()
                                publish(result)
                            }
                        }
                        #if !targetEnvironment(macCatalyst)
                        if UIApplication.shared.applicationState == .background && engine.hasScannedTwice { return }
                        #endif
                        try await Task.sleep(for: .seconds(5))
                    } catch {
                        guard !Task.isCancelled else { return }
                        publish(error.localizedDescription + " · Retrying")
                        #if !targetEnvironment(macCatalyst)
                        if UIApplication.shared.applicationState == .background { return }
                        #endif
                        try await Task.sleep(for: .seconds(30))
                    }
                }
            } catch { if !Task.isCancelled { publish(error.localizedDescription) } }
        }
    }
}

struct FolderSettings: View {
    let watcher = FolderWatcher.shared
    @State private var picking = false
    @Environment(AppModel.self) private var model
    var body: some View {
        SettingsRow(icon: "folder", title: "Import Folder") {
            if let path = watcher.folder?.path { Text(path).textSelection(.enabled) }
            else { Text("Upload existing and new media, including subfolders. Originals stay on this device.") }
            if let progress = watcher.upload?.progress, progress.total > 0 {
                Text(progress.summary)
                ProgressView(value: progress.fraction)
                Text(progress.volume)
            }
            Text(watcher.status)
        } actions: {
            VStack(alignment: .trailing, spacing: 12) {
            #if targetEnvironment(macCatalyst)
            Button("Choose Folder…") { NotificationCenter.default.post(name: .init("MomentoChoose"), object: nil) }
            #else
            Button("Choose Folder…") { picking = true }
                .fileImporter(isPresented: $picking, allowedContentTypes: [.folder]) { result in
                    do { watcher.select(try result.get()) }
                    catch { model.error = error.localizedDescription }
                }
            #endif
            if watcher.folder != nil {
                Button(watcher.paused ? "Resume" : "Pause") { watcher.toggle() }
                Button("Stop Watching", role: .destructive) { watcher.remove() }
            }
            }
        }
    }
}
