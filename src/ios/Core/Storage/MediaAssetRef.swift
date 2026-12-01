import Foundation

enum MediaRep: String, Codable, CaseIterable, Sendable {
    case thumbnail, tiny, preview
    var suffix: String { self == .tiny ? "thumbnail/tiny" : rawValue }
}

struct MediaAssetRef: Hashable, Sendable {
    enum Subject: String, Codable, Sendable { case media, faceCrop }
    let subject: Subject
    let mediaId: Int64
    let assetVersion: String?
    let path: String

    init(_ id: Int64, _ version: String?, _ rep: MediaRep, trash: Bool = false) {
        subject = .media
        mediaId = id
        assetVersion = version
        path = "\(trash ? "trash" : "media")/\(id)/\(rep.suffix)"
    }

    init(faceCrop id: Int64, version: String?) {
        subject = .faceCrop
        mediaId = id
        assetVersion = version
        path = "faces/detections/\(id)/thumbnail"
    }

    init(legacyPath: String) {
        subject = .media
        mediaId = 0
        assetVersion = nil
        path = legacyPath
    }

    private var identity: String { (subject == .faceCrop ? "face\n" : "") + String(mediaId) }

    func unitKey(namespace: String) -> String? {
        assetVersion.map { SHA256Key.value("\(namespace)\n\(identity)\n\($0)") }
    }

    func loadKey(_ rep: MediaRep) -> String {
        assetVersion.map { "\(identity)\n\($0)\n\(rep.rawValue)" } ?? path
    }
}

