import Foundation
import Testing
@testable import Momento

@MainActor struct AppModelTests {
    @Test func cancelledStatusRequestsDoNotPresentAnAlert() async {
        let model = AppModel()
        model.error = nil
        await model.perform { throw URLError(.cancelled) }
        #expect(model.error == nil)
        #expect(!model.busy)
        await model.perform { throw CancellationError() }
        #expect(model.error == nil)
        await model.perform { throw URLError(.timedOut) }
        #expect(model.error == URLError(.timedOut).localizedDescription)
    }

    @Test func remainsBusyUntilEveryConcurrentOperationFinishes() async {
        let model = AppModel()
        let firstGate = OperationGate()
        let secondGate = OperationGate()
        let first = Task { await model.perform { await firstGate.wait() } }
        while !(await firstGate.waiting) { await Task.yield() }
        let second = Task { await model.perform { await secondGate.wait() } }
        while !(await secondGate.waiting) { await Task.yield() }
        #expect(model.busy)
        await firstGate.release()
        await first.value
        #expect(model.busy)
        await secondGate.release()
        await second.value
        #expect(!model.busy)
    }
}

private actor OperationGate {
    private var continuation: CheckedContinuation<Void, Never>?
    var waiting: Bool { continuation != nil }
    func wait() async { await withCheckedContinuation { continuation = $0 } }
    func release() { continuation?.resume(); continuation = nil }
}
