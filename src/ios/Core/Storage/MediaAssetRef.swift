import Foundation

enum MediaRep: String, Codable, CaseIterable, Sendable {
    case thumbnail, tiny, preview
    var suffix: String { self == .tiny ? "thumbnail/tiny" : rawValue }
}

struct MediaAssetRef: Hashable, Sendable {
    let mediaId: Int64
    let assetVersion: String?
    let path: String

    init(_ id: Int64, _ version: String?, _ rep: MediaRep, trash: Bool = false) {
        mediaId = id
        assetVersion = version
        path = "\(trash ? "trash" : "media")/\(id)/\(rep.suffix)"
    }

    func unitKey(namespace: String) -> String? {
        assetVersion.map { SHA256Key.value("\(namespace)\n\(mediaId)\n\($0)") }
    }

    func loadKey(_ rep: MediaRep) -> String {
        assetVersion.map { "\(mediaId)\n\($0)\n\(rep.rawValue)" } ?? path
    }
}

