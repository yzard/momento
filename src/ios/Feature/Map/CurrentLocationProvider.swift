import CoreLocation
import Observation

@MainActor protocol OneShotLocationManager: AnyObject {
    var delegate: (any CLLocationManagerDelegate)? { get set }
    var authorizationStatus: CLAuthorizationStatus { get }
    var location: CLLocation? { get }
    func requestWhenInUseAuthorization()
    func requestLocation()
}
extension CLLocationManager: OneShotLocationManager {}

@MainActor @Observable final class CurrentLocationProvider: NSObject, @preconcurrency CLLocationManagerDelegate {
    private let manager: any OneShotLocationManager
    private let deadline: Duration
    private var continuation: CheckedContinuation<CLLocation?, Never>?
    private var timeout: Task<Void, Never>?
    private var requestID = UUID()
    private static var showedDenied = false
    private(set) var deniedHint = false

    override convenience init() {
        let manager = CLLocationManager()
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        self.init(manager: manager, deadline: .seconds(10))
    }
    init(manager: any OneShotLocationManager, deadline: Duration) {
        self.manager = manager
        self.deadline = deadline
        super.init()
        manager.delegate = self
    }

    func fix() async -> CLLocation? {
        finish(nil)
        let id = UUID()
        requestID = id
        return await withTaskCancellationHandler {
            await withCheckedContinuation { continuation in
                self.continuation = continuation
                timeout = Task {
                    do { try await Task.sleep(for: self.deadline) } catch { return }
                    if self.requestID == id { self.finish(nil) }
                }
                request()
            }
        } onCancel: { Task { @MainActor in if self.requestID == id { self.finish(nil) } } }
    }
    private func request() {
        guard continuation != nil else { return }
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedAlways, .authorizedWhenInUse:
            if let recent = manager.location, recent.horizontalAccuracy >= 0,
               abs(recent.timestamp.timeIntervalSinceNow) <= 120 { finish(recent) }
            else { manager.requestLocation() }
        default:
            if !Self.showedDenied { deniedHint = true; Self.showedDenied = true }
            finish(nil)
        }
    }
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) { request() }
    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        finish(locations.last { $0.horizontalAccuracy >= 0 && abs($0.timestamp.timeIntervalSinceNow) <= 120 })
    }
    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) { finish(nil) }
    private func finish(_ location: CLLocation?) {
        timeout?.cancel(); timeout = nil
        continuation?.resume(returning: location); continuation = nil
    }
}
