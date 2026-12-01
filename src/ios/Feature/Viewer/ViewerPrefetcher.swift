import Foundation
@preconcurrency import Network

@MainActor final class ViewerPrefetcher {
    private var jobs: [String: Task<Void, Never>] = [:]
    private var followup: Task<Void, Never>?
    func stop() { followup?.cancel(); jobs.values.forEach { $0.cancel() }; jobs.removeAll() }
    func focus(items: [Media], index: Int, cache: MediaCache, api: APIClient, displayScale: CGFloat) async {
        followup?.cancel()
        let metered = MediaNetwork.shared.metered
        let initial = ViewerLoadPlan(items: items, focus: index, idle: false, metered: metered).entries
        let full = ViewerLoadPlan(items: items, focus: index, idle: true, metered: metered).entries
        let strip = ViewerLoadPlan.strip(items: items, focus: index)
        let wanted = Set((full + strip).map(\.key))
        for key in Array(jobs.keys) where !wanted.contains(key) { jobs.removeValue(forKey: key)?.cancel() }
        await api.loads.begin(api: api, keeping: wanted)
        guard !Task.isCancelled else { return }
        func start(_ entry: ViewerLoadPlan.Entry) {
            guard jobs[entry.key] == nil else { return }
            jobs[entry.key] = Task {
                if entry.rep == .tiny {
                    _ = try? await cache.tinyImage(entry.ref, api: api, priority: entry.priority, displayScale: displayScale)
                    if !Task.isCancelled { jobs.removeValue(forKey: entry.key) }
                } else if entry.rep == .preview {
                    if cache.previewInMemory(entry.ref) == nil {
                        _ = try? await cache.previewImage(entry.ref, api: api, priority: entry.priority)
                    }
                } else {
                    _ = try? await cache.data(ref: entry.ref, rep: entry.rep, api: api, priority: entry.priority)
                }
            }
        }
        initial.filter { $0.priority < 4 && ($0.priority != 1 || items[index].mediaType == "video") }.forEach(start)
        let first = initial.first.flatMap { $0.priority == 0 ? jobs[$0.key] : nil }
        followup = Task {
            await first?.value
            guard !Task.isCancelled else { return }
            strip.filter { cache.tinyInMemory($0.ref) == nil }.forEach(start)
            initial.filter { $0.priority == 4 }.forEach(start)
            do { try await Task.sleep(for: .seconds(1)) } catch { return }
            full.filter { $0.priority == 4 }.forEach(start)
        }
    }
}

final class MediaNetwork: Sendable {
    static let shared = MediaNetwork()
    private let monitor = NWPathMonitor()
    static let networkChanged = Notification.Name("MomentoNetworkChanged")
    private init() {
        monitor.pathUpdateHandler = { _ in
            Task { @MainActor in NotificationCenter.default.post(name:MediaNetwork.networkChanged,object:nil) }
        }
        monitor.start(queue: .global(qos: .utility))
    }
    var online: Bool { monitor.currentPath.status != .unsatisfied }
    var metered: Bool { monitor.currentPath.isExpensive || monitor.currentPath.isConstrained }
}
