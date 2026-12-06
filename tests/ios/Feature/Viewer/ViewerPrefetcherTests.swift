import Foundation
import Testing
@testable import Momento

struct ViewerPrefetcherTests {
    @MainActor @Test func focusKeepsAPendingTinyAtTheWarmWindowEdge() async throws {
        let fixture = try CacheFixture()
        defer { fixture.cleanup() }
        let items = (1...40).map { Media(id: Int64($0), filename: "item", originalFilename: "item", mediaType: "image", createdAt: "") }
        let ref = MediaAssetRef(items[17].id, items[17].assetVersion, .tiny)
        let (ready, started) = AsyncStream<Void>.makeStream()
        let (gate, finish) = AsyncStream<Void>.makeStream()
        let read = Task {
            try await fixture.api.loads.load(path: ref.loadKey(.tiny), priority: 2) {
                started.yield(())
                for await _ in gate { break }
                return Data([1])
            }
        }
        var iterator = ready.makeAsyncIterator()
        _ = await iterator.next()
        let prefetcher = ViewerPrefetcher()
        await prefetcher.focus(items: items, index: 5, cache: fixture.cache, api: fixture.api, displayScale: 2)
        finish.yield(())
        #expect(try await read.value == Data([1]))
        prefetcher.stop()
        started.finish()
        finish.finish()
    }

    @Test func focusChangeCancelsUnwantedWorkAndKeepsAnOverlappingRead() async throws {
        let api = APIClient(transport: .shared, session: nil)
        let session = await api.loads
        let (events, started) = AsyncStream<String>.makeStream()
        let (release, finish) = AsyncStream<Bool>.makeStream()
        func start(_ path: String) -> Task<Data, Error> {
            Task {
                try await session.load(path: path, priority: 3) {
                    started.yield(path)
                    if path == "next" {
                        for await _ in release { break }
                        return Data([2])
                    }
                    try await Task.sleep(for: .seconds(30))
                    return Data()
                }
            }
        }
        let obsolete = start("old")
        let next = start("next")
        var iterator = events.makeAsyncIterator()
        _ = await iterator.next()
        _ = await iterator.next()
        await session.begin(api: api, keeping: ["next"])
        await #expect(throws: CancellationError.self) { try await obsolete.value }
        finish.yield(true)
        #expect(try await next.value == Data([2]))
        finish.finish()
        started.finish()
    }
}
