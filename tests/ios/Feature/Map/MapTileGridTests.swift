import XCTest
@testable import Momento

final class MapTileGridTests: XCTestCase {
    func testRegionalViewportSeparatesShanghaiChangshaGuangzhouAndShenzhen() throws {
        let zoom = try XCTUnwrap(MapTileGrid.zoom(width: 1280, longitudeDelta: 50))
        XCTAssertEqual(zoom, 5)
        XCTAssertEqual([2, 4, 5, 6, 17, 20].map(MapTileGrid.clusterZoom), [5, 7, 8, 9, 20, 20])
        let viewport = BoundingBox(north: 43, south: 12, east: 145, west: 95)
        let tiles = MapTileGrid.visible(viewport, zoom: MapTileGrid.clusterZoom(zoom))
        XCTAssertTrue(tiles.allSatisfy { $0.p == 16 })
        let cities = [
            MapCluster(id: "r:16:1", lat: 28.2, lng: 113.0, count: 12, representativeId: 1),
            MapCluster(id: "r:16:2", lat: 31.2, lng: 121.5, count: 8, representativeId: 2),
            MapCluster(id: "r:16:3", lat: 23.12, lng: 113.29, count: 7, representativeId: 3),
            MapCluster(id: "r:16:4", lat: 22.6, lng: 114.04, count: 4, representativeId: 4)
        ]
        let shown = MapTileGrid.boxes(tiles).flatMap { box in
            let contained = cities.filter { MapTileGrid.inside(MapTileGrid.bounds(box), $0) }
            return MapTileGrid.split(box, contained).values.flatMap { $0 }
        }
        XCTAssertEqual(Set(shown.map(\.id)), Set(cities.map(\.id)))
        XCTAssertEqual(shown.count, 4)
    }

    func testZoomTracksWindowWidthAndGuardsTransientGeometry() throws {
        let zoom = try XCTUnwrap(MapTileGrid.zoom(width: 640, longitudeDelta: 15))
        XCTAssertEqual(zoom, 6)
        XCTAssertEqual(MapTileGrid.zoom(width: 1280, longitudeDelta: 30), zoom)
        XCTAssertEqual(MapTileGrid.zoom(width: 1280, longitudeDelta: 15), zoom + 1)
        XCTAssertEqual(MapTileGrid.zoom(width: 0, longitudeDelta: 15), nil)
        XCTAssertEqual(MapTileGrid.zoom(width: 1280, longitudeDelta: .nan), nil)
        XCTAssertEqual(MapTileGrid.zoom(width: 390, longitudeDelta: 360), 2)
        XCTAssertEqual(MapTileGrid.zoom(width: 1280, longitudeDelta: 0.000001), 20)
    }

    func testPrecisionDateLinePolesAndEdges() {
        XCTAssertEqual((0...21).map(MapTileGrid.precision),[10,10,10,10,10,10,12,14,16,18,20,22,24,26,28,30,32,34,36,38,40,40])
        let wrap = MapTileGrid.visible(BoundingBox(north:90,south:-90,east:-179,west:179),zoom:6)
        XCTAssertEqual(Set(wrap.map(\.x)),[0,7])
        let boxes = MapTileGrid.boxes(MapTileGrid.visible(BoundingBox(north:90,south:-90,east:180,west:-180),zoom:6))
        XCTAssertEqual(boxes.flatMap { $0 }.count,64)
        XCTAssertTrue(boxes.allSatisfy {$0.count <= 16})
        let box = boxes[0], b = MapTileGrid.bounds(box)
        let rows = MapTileGrid.split(box,[MapCluster(id:"edge",lat:b.north,lng:b.east,count:1,representativeId:1)])
        XCTAssertEqual(rows[box.last!]?.first?.id,"edge")
        XCTAssertEqual(rows.values.flatMap { $0 }.count,1)
    }
}
