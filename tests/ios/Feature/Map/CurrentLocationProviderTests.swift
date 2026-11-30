import CoreLocation
import Testing
@testable import Momento

@MainActor private final class FakeLocationManager: OneShotLocationManager {
    weak var delegate: (any CLLocationManagerDelegate)?
    var authorizationStatus: CLAuthorizationStatus = .authorizedWhenInUse
    var location: CLLocation?
    var requested = 0
    func requestWhenInUseAuthorization() {}
    func requestLocation() { requested += 1 }
}

@MainActor struct CurrentLocationProviderTests {
    @Test func recentFixAvoidsASecondRequest() async {
        let manager = FakeLocationManager()
        manager.location = CLLocation(latitude: 1, longitude: 2)
        let provider = CurrentLocationProvider(manager: manager, deadline: .seconds(1))
        let fix = await provider.fix()
        #expect(fix?.coordinate.longitude == 2)
        #expect(manager.requested == 0)
    }
    @Test func deniedAndTimeoutLeaveTheViewportAlone() async {
        let manager = FakeLocationManager()
        manager.authorizationStatus = .denied
        let provider = CurrentLocationProvider(manager: manager, deadline: .milliseconds(2))
        #expect(await provider.fix() == nil)
        #expect(manager.requested == 0)
        manager.authorizationStatus = .authorizedWhenInUse
        #expect(await provider.fix() == nil)
        #expect(manager.requested == 1)
    }
}
