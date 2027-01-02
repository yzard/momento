import CoreLocation
import XCTest
@testable import Momento

final class MapProjectionTests: XCTestCase {
    func testMainlandBasemap() {
        for (lat, lng, north, east) in [
            (28.1856, 112.96738, 28.1823, 112.9728),
            (31.2304, 121.4737, 31.22846, 121.47822),
            (23.1291, 113.2644, 23.12642, 113.26973),
            (22.5431, 114.0579, 22.54038, 114.06301)
        ] {
            let projected = MapProjection.display(.init(latitude: lat, longitude: lng))
            XCTAssertEqual(projected.latitude, north, accuracy: 0.0002)
            XCTAssertEqual(projected.longitude, east, accuracy: 0.0002)
        }
    }

    func testHongKongStationAndAirportMatchMapKit() {
        for (lat, lng, north, east) in [
            (22.303358, 114.163696, 22.30062, 114.16867),
            (22.314903, 113.933235, 22.31195, 113.93808)
        ] {
            let point = MapProjection.display(.init(latitude: lat, longitude: lng))
            XCTAssertEqual(point.latitude, north, accuracy: 0.0003)
            XCTAssertEqual(point.longitude, east, accuracy: 0.0003)
        }
    }

    func testMacauAndOtherRegionsStayInGPSCoordinates() {
        for (lat, lng) in [(22.19, 113.54), (25.03, 121.56),
                           (37.57, 126.98), (21.03, 105.85), (40.74, -73.98)] {
            let projected = MapProjection.display(.init(latitude: lat, longitude: lng))
            XCTAssertEqual(projected.latitude, lat)
            XCTAssertEqual(projected.longitude, lng)
        }
    }

    func testStreetViewportFetchesOriginalGPSAndKeepsUnshiftedBounds() {
        let gps = CLLocationCoordinate2D(latitude: 28.1856, longitude: 112.96738)
        let center = MapProjection.display(gps)
        let view = BoundingBox(north: center.latitude + 0.001, south: center.latitude - 0.001,
                               east: center.longitude + 0.001, west: center.longitude - 0.001)
        let query = MapProjection.query(view)
        let marker = MapCluster(id: "sample", lat: gps.latitude, lng: gps.longitude, count: 20, representativeId: 1)
        XCTAssertFalse(MapTileGrid.inside(view, marker))
        XCTAssertTrue(MapTileGrid.inside(query, marker))
        XCTAssertGreaterThanOrEqual(query.east, view.east)
        XCTAssertLessThanOrEqual(query.south, view.south)
        let world = MapProjection.query(.init(north: 90, south: -90, east: 180, west: -180))
        XCTAssertEqual(world.north, 90)
        XCTAssertEqual(world.south, -90)
        XCTAssertEqual(world.east, 180)
        XCTAssertEqual(world.west, -180)
    }
}
