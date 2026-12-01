import Foundation

struct CacheUsage: Sendable, Equatable {
    let bytes: Int
    let mediaItems: Int
    let mapTiles: Int
    let faceCrops: Int
    let budgetBytes: Int

    static func size(_ bytes: Int, limit: Bool) -> String {
        let mib = Double(bytes) / 1048576
        let gib = mib >= 1024
        let digits = gib ? (limit && mib.truncatingRemainder(dividingBy:1024) == 0 ? 0 : 1)
            : (bytes > 0 && mib < 10 && !limit ? 1 : 0)
        return (gib ? mib / 1024 : mib).formatted(.number.precision(.fractionLength(digits))) + (gib ? " GiB" : " MiB")
    }
    var primary: String { Self.size(bytes,limit:false) + " / " + Self.size(budgetBytes,limit:true) }
    var secondary: String {
        mediaItems + mapTiles + faceCrops == 0 ? "No cached items" : "\(mediaItems.formatted()) media · \(mapTiles.formatted()) map tiles" + (faceCrops > 0 ? " · \(faceCrops.formatted()) faces" : "")
    }
}
