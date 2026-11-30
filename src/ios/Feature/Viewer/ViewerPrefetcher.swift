import Foundation
@preconcurrency import Network

@MainActor final class ViewerPrefetcher {
    private var jobs: [String: Task<Void, Never>] = [:]
    private var followup: Task<Void, Never>?
    func stop() { followup?.cancel(); jobs.values.forEach { $0.cancel() }; jobs.removeAll() }
    func focus(items: [Media], index: Int, cache: MediaCache, api: APIClient) async {
        followup?.cancel()
        let metered = MediaNetwork.shared.metered
        let initial = ViewerLoadPlan(items: items, focus: index, idle: false, metered: metered).entries
        let full = ViewerLoadPlan(items: items, focus: index, idle: true, metered: metered).entries
        let wanted = Set(full.map(\.path))
        for key in Array(jobs.keys) where !wanted.contains(key) { jobs.removeValue(forKey: key)?.cancel() }
        await api.loads.begin(api: api, keeping: wanted)
        guard !Task.isCancelled else { return }
        func start(_ entry: ViewerLoadPlan.Entry) {
            guard jobs[entry.path] == nil else { return }
            jobs[entry.path] = Task { _ = try? await cache.data(path: entry.path, api: api, priority: entry.priority) }
        }
        initial.filter { $0.priority < 4 }.forEach(start)
        let first = initial.first.flatMap { $0.priority == 0 ? jobs[$0.path] : nil }
        followup = Task {
            await first?.value
            guard !Task.isCancelled else { return }
            initial.filter { $0.priority == 4 }.forEach(start)
            do { try await Task.sleep(for: .seconds(1)) } catch { return }
            full.filter { $0.priority == 4 }.forEach(start)
        }
    }
}

final class MediaNetwork: Sendable {
    static let shared = MediaNetwork()
    private let monitor = NWPathMonitor()
    private init() { monitor.start(queue: .global(qos: .utility)) }
    var metered: Bool { monitor.currentPath.isExpensive || monitor.currentPath.isConstrained }
}
