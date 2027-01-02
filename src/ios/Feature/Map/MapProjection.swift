import CoreLocation
import Foundation

/// MapKit’s Amap basemap uses GCJ-02 in mainland China and Hong Kong. Server coordinates and tile IDs stay in WGS84.
enum MapProjection {
    private struct Edge {
        let x: Double
        let y: Double
        let endY: Double
        let slope: Double
    }

    // Natural Earth 1:10m admin_0_countries, CHN exterior rings, alternating longitude/latitude.
    private static let bands: [Int: [Edge]] = {
        guard let url = Bundle.main.url(forResource: "MainlandBoundary", withExtension: "json"),
              let bytes = try? Data(contentsOf: url),
              let rings = try? JSONDecoder().decode([[Double]].self, from: bytes) else {
            assertionFailure("Missing mainland map boundary")
            return [:]
        }
        var index: [Int: [Edge]] = [:]
        for ring in rings {
            for i in stride(from: 2, to: ring.count, by: 2) {
                let x = ring[i-2], y = ring[i-1], endY = ring[i+1]
                guard y != endY else { continue }
                let edge = Edge(x: x, y: y, endY: endY, slope: (ring[i]-x)/(endY-y))
                for band in Int(min(y, endY))...Int(max(y, endY)) {
                    index[band, default: []].append(edge)
                }
            }
        }
        return index
    }()

    private static func mainland(_ lat: Double, _ lng: Double) -> Bool {
        guard (17...54).contains(lat), (73...136).contains(lng), let edges = bands[Int(lat)] else { return false }
        var inside = false
        for edge in edges where (edge.y > lat) != (edge.endY > lat) {
            if lng < edge.x + (lat-edge.y)*edge.slope { inside.toggle() }
        }
        return inside
    }

    private static func offset(_ lat: Double, _ lng: Double) -> (north: Double, east: Double) {
        let x = lng - 105, y = lat - 35
        let pi = Double.pi
        let ripple = 20 * (sin(6*x*pi) + sin(2*x*pi))
        var north = -100 + 2*x + 3*y + 0.2*y*y + 0.1*x*y + 0.2*sqrt(abs(x))
        north += (ripple + 20*sin(y*pi) + 40*sin(y*pi/3)
                  + 160*sin(y*pi/12) + 320*sin(y*pi/30)) * 2/3
        var east = 300 + x + 2*y + 0.1*x*x + 0.1*x*y + 0.1*sqrt(abs(x))
        east += (ripple + 20*sin(x*pi) + 40*sin(x*pi/3)
                 + 150*sin(x*pi/12) + 300*sin(x*pi/30)) * 2/3
        let radians = lat*pi/180
        let eccentricitySquared = 0.006693421622965943
        let factor = 1 - eccentricitySquared * sin(radians) * sin(radians)
        let scale = 180 * sqrt(factor) / (pi * 6378245)
        return (north * scale * factor / (1-eccentricitySquared), east * scale / cos(radians))
    }

    static func display(_ point: CLLocationCoordinate2D) -> CLLocationCoordinate2D {
        // The land mask omits Hong Kong, including reclaimed land at Chek Lap Kok.
        // Include its harbour and islands so offshore cluster means use the same datum.
        let hongKong = (22.15...22.57).contains(point.latitude) && (113.82...114.44).contains(point.longitude)
        guard hongKong || mainland(point.latitude, point.longitude) else { return point }
        let shift = offset(point.latitude, point.longitude)
        return .init(latitude: point.latitude + shift.north, longitude: point.longitude + shift.east)
    }

    // Always include the unshifted area at a border. Nearby offsets vary slowly,
    // so a street-level request needs less padding than a regional request.
    static func query(_ view: BoundingBox) -> BoundingBox {
        guard view.north >= 17, view.south <= 54, view.east >= 73, view.west <= 136,
              view.west < view.east else { return view }
        let span = max(view.north - view.south, view.east - view.west)
        let margin = min(0.02, 0.0002 + span * 0.02)
        let shift = span > 1 ? (north: 0.0, east: 0.0) :
            offset((view.north + view.south)/2, (view.east + view.west)/2)
        return BoundingBox(north: min(90, view.north + max(0, margin - shift.north)),
                           south: max(-90, view.south - max(0, margin + shift.north)),
                           east: min(180, view.east + max(0, margin - shift.east)),
                           west: max(-180, view.west - max(0, margin + shift.east)))
    }
}
