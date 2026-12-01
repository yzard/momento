import SwiftUI

struct CollectionCover: View {
    let cornerRadius: CGFloat
    let title: String?
    let subtitle: String?
    let badge: String
    let aspect: CGFloat
    let refs: [MediaAssetRef]
    var progressiveId:Int64?
    var assetVersion: String?
    var imageMedia=false
    var body: some View {
        Color.clear.aspectRatio(aspect, contentMode: .fit)
            .overlay {
                if refs.count > 1 {
                    VStack(spacing: 1) {
                        HStack(spacing: 1) { thumbnail(0); thumbnail(1) }
                        HStack(spacing: 1) { thumbnail(2); thumbnail(3) }
                    }
                } else { thumbnail(0) }
            }
            .overlay(alignment: .bottom) {
                HStack(alignment: .bottom) {
                    if let title {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(title).font(.headline).lineLimit(2)
                            if let subtitle { Text(subtitle).font(.caption).lineLimit(2) }
                        }
                    }
                    Spacer(minLength: 2)
                    Text(badge).font(.caption.weight(.semibold)).monospacedDigit().padding(.horizontal, 8).padding(.vertical, 4).background(InterfaceMetrics.mediaScrim, in: .capsule)
                }.foregroundStyle(.white).padding(10)
                    .background(LinearGradient(colors: [.clear, .black.opacity(0.6)], startPoint: .top, endPoint: .bottom))
            }
            .clipShape(.rect(cornerRadius: cornerRadius, style: .continuous))
    }
    @ViewBuilder private func thumbnail(_ index: Int) -> some View {
        if let progressiveId {
            ProgressiveRemoteImage(mediaId:progressiveId,assetVersion:assetVersion,variant:refs.first?.path.hasPrefix("trash/")==true ? "trash":"media",upgrade:imageMedia)
        } else if refs.indices.contains(index) { RemoteImage(ref: refs[index], tracksScroll: true) }
        else { Rectangle().fill(.quaternary).overlay { Image(systemName: "photo") } }
    }
}

struct DuplicateMediaCard: View {
    let item: Media
    @Binding var selected: Bool
    let open: () -> Void
    private var dimensions: String {
        guard let width = item.width, let height = item.height else { return "Unknown dimensions" }
        return "\(width) × \(height)"
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Button(action: open) { CollectionCover(cornerRadius: InterfaceMetrics.radiusMedium, title: nil, subtitle: nil, badge: item.mediaType, aspect: 1,refs: [MediaAssetRef(item.id,item.assetVersion,.thumbnail)],progressiveId:item.id,assetVersion:item.assetVersion,imageMedia:item.mediaType=="image") }.buttonStyle(.plain)
                .overlay(alignment: .topLeading) {
                    Button { selected.toggle() } label: { SelectionMark(selected: selected).frame(width: 44, height: 44).contentShape(Rectangle()) }
                        .buttonStyle(.plain).accessibilityLabel("Select \(item.originalFilename)")
                }
            Text(item.originalFilename).font(.caption).lineLimit(2)
            Text(item.fileSize.map { ByteCountFormatter.string(fromByteCount: $0, countStyle: .binary) } ?? "Unknown size").font(.caption)
            Text(dimensions).font(.caption)
            Text(item.dateTaken ?? item.createdAt).font(.caption2).foregroundStyle(.secondary)
        }
    }
}

enum CollectionPolicy {
    static func placeColumns(width: CGFloat) -> Int {
        switch width { case ..<360: 1; case ..<600: 2; case ..<840: 3; case ..<1200: 4; default: 5 }
    }
    static func comparisonColumns(width: CGFloat) -> Int { width < 560 ? 2 : width < 840 ? 3 : 4 }
    static func keepsOriginalInEveryGroup(_ groups: [DeduplicateGroup], selected: Set<Int64>) -> Bool {
        !groups.contains { !$0.items.isEmpty && $0.items.allSatisfy { selected.contains($0.id) } }
    }
    static func trashDaysRemaining(deletedAt: String, now: Date) -> Int? {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let deleted = formatter.date(from: deletedAt) ?? ISO8601DateFormatter().date(from: deletedAt)
        guard let deleted else { return nil }
        return max(0, Int(ceil(deleted.addingTimeInterval(30 * 86400).timeIntervalSince(now) / 86400)))
    }
}
