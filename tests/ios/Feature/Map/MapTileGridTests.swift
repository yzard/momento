import XCTest
@testable import Momento

final class MapTileGridTests: XCTestCase {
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
