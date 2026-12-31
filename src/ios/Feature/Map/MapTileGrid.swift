import Foundation

struct MapTileID: Hashable, Sendable {
    let p: Int
    let x: Int
    let y: Int
    var id: String { "\(p)/\(x)/\(y)" }
    var side: Int { 1 << ((p-6)/2) }
}

enum MapTileGrid {
    // A Mapnik/Leaflet world is 256 logical points wide at zoom zero.
    static func zoom(width: Double, longitudeDelta: Double) -> Int? {
        guard width.isFinite, width > 0, longitudeDelta.isFinite, longitudeDelta > 0 else { return nil }
        let worldWidth = width * 360 / min(360, longitudeDelta)
        return Int(min(20, max(2, log2(worldWidth / 256).rounded())))
    }

    // Request finer distance groups without changing the camera or saved viewport.
    static func clusterZoom(_ cameraZoom: Int) -> Int { min(20, cameraZoom + 3) }

    static func precision(_ zoom: Int) -> Int { min(40, 10 + 2 * max(0,zoom-5)) }
    private static func index(_ value: Double, _ span: Double, _ side: Int) -> Int {
        min(side-1,max(0,Int(floor((value + span/2) * Double(side) / span))))
    }
    static func visible(_ bounds: BoundingBox, zoom: Int) -> Set<MapTileID> {
        let p = precision(zoom), side = 1 << ((p-6)/2)
        var tiles = Set<MapTileID>()
        let ranges: [(Double, Double)] = bounds.west <= bounds.east ? [(bounds.west,bounds.east)] : [(bounds.west,180),(-180,bounds.east)]
        for (west,east) in ranges {
            for x in index(west,360,side)...index(east,360,side) {
                for y in index(bounds.south,180,side)...index(bounds.north,180,side) {
                    tiles.insert(MapTileID(p:p,x:x,y:y))
                }
            }
        }
        return tiles
    }
    static func boxes(_ tiles: Set<MapTileID>) -> [[MapTileID]] {
        var missing = tiles, boxes: [[MapTileID]] = []
        for t in tiles.sorted(by: { ($0.y,$0.x) < ($1.y,$1.x) }) where missing.contains(t) {
            var width = 1, box: [MapTileID] = []
            while width < 16 && missing.contains(MapTileID(p:t.p,x:t.x+width,y:t.y)) { width += 1 }
            for y in t.y..<(t.y + 16/width) {
                let row = (0..<width).map { MapTileID(p:t.p,x:t.x+$0,y:y) }
                guard row.allSatisfy(missing.contains) else { break }
                missing.subtract(row)
                box.append(contentsOf:row)
            }
            boxes.append(box)
        }
        return boxes
    }
    static func bounds(_ box: [MapTileID]) -> BoundingBox {
        let first = box[0], last = box[box.count-1], n = Double(first.side)
        return BoundingBox(north:Double(last.y+1)*180/n-90, south:Double(first.y)*180/n-90,
                           east:Double(last.x+1)*360/n-180, west:Double(first.x)*360/n-180)
    }
    static func split(_ box: [MapTileID], _ clusters: [MapCluster]) -> [MapTileID:[MapCluster]] {
        let last = box[box.count-1]
        var rows = Dictionary(uniqueKeysWithValues:box.map { ($0,[MapCluster]()) })
        for c in clusters {
            let key = MapTileID(p:last.p,x:min(last.x,index(c.lng,360,last.side)),y:min(last.y,index(c.lat,180,last.side)))
            rows[key]?.append(c)
        }
        return rows
    }
    static func inside(_ b: BoundingBox,_ c: MapCluster) -> Bool {
        c.lat >= b.south && c.lat <= b.north && (b.west <= b.east ? c.lng >= b.west && c.lng <= b.east : c.lng >= b.west || c.lng <= b.east)
    }
}
