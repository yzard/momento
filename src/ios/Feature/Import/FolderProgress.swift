import Foundation

struct FolderProgress {
    private(set) var total = 0
    private(set) var bytes: Int64 = 0
    private(set) var uploaded: Int64 = 0
    private(set) var sent = 0
    private(set) var verified = 0
    private(set) var failed = 0
    private var copies: [String: Int] = [:]
    private struct Snapshot {
        let state: BackupState
        let uploadedSize: Int64
        let byteSize: Int64

        init(_ record: BackupRecord) {
            state = record.state
            uploadedSize = record.uploadedSize
            byteSize = record.byteSize
        }
    }
    private var previous: [String: Snapshot] = [:]

    mutating func reset(files: Set<ImportFile>, fingerprints: [ImportFile: String], records: [String: BackupRecord]) {
        self = FolderProgress()
        total = files.count
        for file in files {
            bytes += file.size
            if let id = fingerprints[file], let record = records[id] { include(record) }
        }
    }

    mutating func include(_ record: BackupRecord) {
        copies[record.id, default: 0] += 1
        apply(Snapshot(record), count: 1)
        previous[record.id] = Snapshot(record)
    }

    mutating func update(_ record: BackupRecord) {
        guard let old = previous[record.id], let count = copies[record.id] else { return }
        apply(old, count: -count)
        apply(Snapshot(record), count: count)
        previous[record.id] = Snapshot(record)
    }

    private mutating func apply(_ record: Snapshot, count: Int) {
        uploaded += record.uploadedSize * Int64(count)
        if record.uploadedSize == record.byteSize { sent += count }
        if record.state == .completed { verified += count }
        if record.state == .failed || record.state == .terminalFailed { failed += count }
    }

    var fraction: Double { bytes > 0 ? Double(uploaded) / Double(bytes) : 0 }
    var summary: String {
        "\(sent)/\(total) uploaded · \(verified) verified" + (failed > 0 ? " · \(failed) failed" : "")
    }
    var volume: String {
        let tenths = Int(fraction * 1000)
        return "\(backupByteCount(uploaded)) / \(backupByteCount(bytes)) · \(tenths / 10).\(tenths % 10)%"
    }
}
