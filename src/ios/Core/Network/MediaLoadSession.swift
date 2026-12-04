import Foundation
import OSLog
import Observation

@MainActor @Observable final class MediaLoadDisplay {
    static let shared = MediaLoadDisplay()
    private(set) var revision = 0
    func advance() { revision += 1 }
}

struct LoadGeneration: Encodable, Sendable { let sessionId: String; let generation: Int }
struct EndLoad: Encodable, Sendable { let sessionId: String }
struct LoadReceipt: Decodable, Sendable { let cancelled: Int }

actor MediaLoadSession {
    private let log = Logger(subsystem: "io.github.yzard.momento", category: "media-load")
    private var id = UUID()
    private var generation = 1
    private var supported = false
    private var opened = false
    private struct Work {
        let id = UUID()
        let path: String
        var priority: Int
        let read: @Sendable () async throws -> Data
        var clients: [UUID: CheckedContinuation<Data, Error>]
        var pendingAttempts = 0
        var retriedMissing = false
        var task: Task<Void, Never>?
    }
    private var jobs: [Work] = []
    private var active: [UUID: Int] = [:]

    func configure(_ value: Bool) { supported = value }
    func headers() -> [String: String] {
        guard supported else { return [:] }
        opened = true
        return ["Momento-Load-Session": id.uuidString, "Momento-Load-Generation": String(generation)]
    }
    func begin(api: APIClient, keeping: Set<String> = []) async {
        cancel(except: keeping)
        if generation == 9_007_199_254_740_991 {
            end(api: api)
            rotateIdentity()
        } else {
            generation += 1
        }
        if supported && opened {
            let hint = LoadGeneration(sessionId: id.uuidString, generation: generation)
            Task {
                do { let _: LoadReceipt = try await api.call("media-load/begin", hint) }
                catch { log.debug("Media load begin failed") }
            }
        }
        await MediaLoadDisplay.shared.advance()
    }
    func end(api: APIClient) {
        cancel(except: [])
        guard supported && opened else { return }
        opened = false
        let hint = EndLoad(sessionId: id.uuidString)
        Task {
                do { let _: LoadReceipt = try await api.call("media-load/end", hint) }
                catch { log.debug("Media load end failed") }
            }
    }
    func rotateIdentity() { opened = false; cancel(except: []); id = UUID(); generation = 1 }
    func reset() { rotateIdentity(); supported = false }

    func load(path: String, priority: Int, read: @escaping @Sendable () async throws -> Data) async throws -> Data {
        let client = UUID()
        return try await withTaskCancellationHandler {
            try Task.checkCancellation()
            return try await withCheckedThrowingContinuation { continuation in
                if let i = jobs.firstIndex(where: { $0.path == path }) {
                    jobs[i].clients[client] = continuation
                    jobs[i].priority = min(jobs[i].priority, priority)
                } else {
                    jobs.append(Work(path: path, priority: priority, read: read, clients: [client: continuation]))
                }
                dispatch()
            }
        } onCancel: { Task { await self.detach(client, path: path) } }
    }
    private func detach(_ client: UUID, path: String) {
        guard let i = jobs.firstIndex(where: { $0.path == path }) else { return }
        jobs[i].clients.removeValue(forKey: client)?.resume(throwing: CancellationError())
        if jobs[i].clients.isEmpty { jobs.remove(at: i).task?.cancel() }
        dispatch()
    }
    private func cancel(except keep: Set<String>) {
        for i in jobs.indices.reversed() where !keep.contains(jobs[i].path) {
            let work = jobs.remove(at: i)
            work.task?.cancel()
            work.clients.values.forEach { $0.resume(throwing: CancellationError()) }
        }
    }
    private func eligible(_ priority: Int) -> Bool {
        let group = priority == 3 ? 2 : priority
        let counts = active.values.map { $0 == 3 ? 2 : $0 }
        if counts.filter({ $0 == group }).count >= (group == 2 ? 4 : 1) { return false }
        if (priority == 0 || priority >= 4) && counts.filter({ $0 == 0 || $0 >= 4 }).count >= 2 { return false }
        return priority != 5 || !jobs.contains { $0.priority == 2 }
    }
    private func retryDelay(error: Error, at index: Int) -> Double? {
        if case APIClient.AssetWait.previewPending(let seconds) = error,
           [0, 4].contains(jobs[index].priority) {
            guard let seconds, seconds.isFinite else { return 2 }
            return min(10, max(1, seconds))
        }
        if case APIClient.AssetWait.pending(let seconds) = error, jobs[index].pendingAttempts < 6 {
            let backoff = Double(min(30, 2 << jobs[index].pendingAttempts))
            jobs[index].pendingAttempts += 1
            guard let seconds, seconds.isFinite, seconds >= 0, seconds <= Double(Int32.max) else { return backoff }
            return seconds
        }
        if case ClientError.http(404, _) = error, !jobs[index].retriedMissing {
            jobs[index].retriedMissing = true
            return 5
        }
        return nil
    }
    private func dispatch() {
        while active.count < 6, let i = jobs.indices.filter({ jobs[$0].task == nil && eligible(jobs[$0].priority) })
            .min(by: { jobs[$0].priority < jobs[$1].priority }) {
            let work = jobs[i]
            active[work.id] = work.priority
            jobs[i].task = Task {
                let result: Result<Data, Error>
                do { try Task.checkCancellation(); result = .success(try await work.read()) }
                catch { result = .failure(error) }
                active.removeValue(forKey: work.id)
                if let index = jobs.firstIndex(where: { $0.id == work.id }) {
                    if case .failure(let error) = result, let seconds = retryDelay(error: error, at: index) {
                        jobs[index].task = Task {
                            do { try await Task.sleep(for: .seconds(seconds)) } catch { return }
                            guard let ready = jobs.firstIndex(where: { $0.id == work.id }) else { return }
                            jobs[ready].task = nil
                            dispatch()
                        }
                    } else {
                        for client in jobs.remove(at: index).clients.values { client.resume(with: result) }
                    }
                }
                dispatch()
            }
        }
    }
}
