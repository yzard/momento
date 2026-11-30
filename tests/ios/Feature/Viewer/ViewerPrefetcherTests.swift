import Foundation
import Testing
@testable import Momento

struct ViewerPrefetcherTests {
    @Test func focusChangeCancelsUnwantedWorkAndKeepsAnOverlappingRead() async throws {
        let api = APIClient(transport: .shared, session: nil)
        let session = api.loads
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
