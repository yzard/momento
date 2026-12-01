import SwiftUI

struct RemoteImage: View {
    @Environment(AppModel.self) private var model
    @Environment(\.pageActive) private var active
    @Environment(\.displayScale) private var displayScale
    let ref: MediaAssetRef
    var tracksScroll = false
    @State private var visible = false
    var rep: MediaRep = .thumbnail
    @State private var image: UIImage?
    @State private var loadedRef: MediaAssetRef?
    @State private var loadedCache: MediaCache?
    @State private var cancelledRevision: Int?
    @State private var retry = 0
    @State private var failed = false
    private struct LoadIdentity: Equatable {
        let ref: MediaAssetRef
        let rep: MediaRep
        let cache: ObjectIdentifier?
        let visible: Bool
        let revision: Int
    }

    var body: some View {
        let revision = MediaLoadDisplay.shared.revision
        let held = loadedRef == ref && loadedCache === model.cache ? image : nil
        let shown = RemoteImage.displayedImage(held: held, ref: ref, rep: rep, cache: model.cache)
        ZStack {
            Rectangle().fill(.quaternary)
            if let shown { Image(uiImage: shown).resizable().scaledToFill() }
            else { Image(systemName: failed ? "photo.badge.exclamationmark" : "photo").foregroundStyle(.secondary) }
        }.clipped()
        .onScrollVisibilityChange(threshold: 0.01) { visible = $0 }
        .onChange(of: ref) { failed = false }
        .onChange(of: revision) { _, next in
            if let cancelledRevision, cancelledRevision != next {
                self.cancelledRevision = nil
                retry += 1
            }
        }
        .task(id: LoadIdentity(ref: ref, rep: rep, cache: model.cache.map(ObjectIdentifier.init),
                               visible: active && (!tracksScroll || visible), revision: rep == .tiny ? retry : revision)) {
            guard active, !tracksScroll || visible else { return }
            do {
                if let cache = model.cache {
                    if rep == .tiny, held != nil { return }
                    let result: UIImage?
                    if rep == .tiny {
                        result = try await cache.tinyImage(ref, api: model.api, priority: 2, displayScale: displayScale)
                    } else {
                        let bytes = try await cache.data(ref: ref, rep: rep, api: model.api, priority: 2)
                        result = UIImage(data: bytes)
                    }
                    try Task.checkCancellation()
                    loadedRef = ref
                    loadedCache = cache
                    image = result
                }
            } catch is CancellationError {
                guard rep == .tiny, !Task.isCancelled else { return }
                if revision == MediaLoadDisplay.shared.revision { cancelledRevision = revision }
                else { retry += 1 }
            } catch { failed = true }
        }
    }

    static func displayedImage(held: UIImage?, ref: MediaAssetRef, rep: MediaRep, cache: MediaCache?) -> UIImage? {
        held ?? (rep == .tiny ? cache?.tinyInMemory(ref) : nil)
    }
}

struct ProgressiveRemoteImage:View {
    @Environment(AppModel.self) private var model
    @Environment(\.displayScale) private var scale
    @Environment(\.pageActive) private var active
    @State private var thumbnail: UIImage?
    @State private var preview: UIImage?
    @State private var frame = CGRect.zero
    @State private var visible = false
    @State private var failed = false
    let mediaId: Int64
    let assetVersion: String?
    let variant: String
    let upgrade: Bool

    private var identity: String { "\(variant)/\(mediaId)#\(assetVersion ?? "")" }
    private var tileContext: String { "\(identity)-\(visible)-\(active)-\(model.cache != nil)-\(MediaLoadDisplay.shared.revision)" }

    var body: some View {
        ZStack {
            Rectangle().fill(.quaternary)
            if let image = preview ?? thumbnail {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                Image(systemName: failed ? "photo.badge.exclamationmark" : "photo").foregroundStyle(.secondary)
            }
        }
        .clipped()
        .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { frame = $0 }
        .onScrollVisibilityChange(threshold: 0.01) { visible = $0 }
        .onChange(of: identity) { thumbnail = nil; preview = nil; failed = false }
        .task(id: tileContext) {
            guard visible, active, thumbnail == nil, let cache = model.cache else { return }
            do {
                let bytes = try await cache.data(ref: MediaAssetRef(mediaId,assetVersion,.thumbnail,trash: variant == "trash"),rep: .thumbnail, api: model.api, priority: 2)
                try Task.checkCancellation()
                thumbnail = UIImage(data: bytes)
                failed = thumbnail == nil
            } catch { if !Task.isCancelled { failed = true } }
        }
        .task(id: "\(tileContext)-\(frame)-\(thumbnail != nil)") {
            guard upgrade, visible, active, thumbnail != nil, preview == nil, let cache = model.cache,
                  max(frame.width, frame.height) * scale > 0.75 * CGFloat(model.capabilities?.thumbnailsMaxSize ?? 400),
                  !MediaNetwork.shared.metered else { return }
            do {
                try await Task.sleep(for: .milliseconds(300))
                let bytes = try await cache.data(ref: MediaAssetRef(mediaId,assetVersion,.preview,trash: variant == "trash"),rep: .preview, api: model.api, priority: 5)
                try Task.checkCancellation()
                preview = UIImage(data: bytes)
            } catch { /* Keep the thumbnail. */ }
        }
    }
}
struct MediaGrid: View {
    @State private var width: CGFloat = 390
    let media: [Media]
    @Binding var selection: Set<Int64>
    let selecting: Bool
    let visibilityChanged: ((Int64, Bool) -> Void)?
    let open: (Media) -> Void
    static func columns(width: CGFloat) -> Int {
        switch width {
        case ..<360: 2
        case ..<480: 3
        case ..<600: 4
        case ..<840: 5
        case ..<1200: 6
        default: 8
        }
    }
    var body: some View {
        LazyVGrid(
            columns: Array(repeating: GridItem(.flexible(), spacing: InterfaceMetrics.gridGap), count: Self.columns(width: width)),
            spacing: InterfaceMetrics.gridGap
        ) {
            ForEach(media) { item in
                Button {
                    if selecting { if !selection.insert(item.id).inserted { selection.remove(item.id) } }
                    else { open(item) }
                } label: {
                    Color.clear.aspectRatio(1, contentMode: .fit)
                        .overlay { ProgressiveRemoteImage(mediaId:item.id,assetVersion:item.assetVersion,variant:"media",upgrade:item.mediaType=="image").allowsHitTesting(false) }
                        .overlay(alignment: .topLeading) {
                            if selecting {
                                SelectionMark(selected: selection.contains(item.id)).padding(6)
                            } else if item.mediaType == "video" {
                                Label(item.durationSeconds.map { Duration.seconds($0).formatted(.time(pattern: .minuteSecond)) } ?? "Video", systemImage: "play.fill")
                                    .font(.caption.weight(.medium))
                                    .monospacedDigit()
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 4)
                                    .background(InterfaceMetrics.mediaScrim, in: Capsule())
                                    .padding(6)
                            }
                        }.clipped().contentShape(Rectangle())
                }.buttonStyle(.plain).accessibilityLabel(item.originalFilename)
                    .onScrollVisibilityChange(threshold: 0.1) { visibilityChanged?(item.id, $0) }
            }
        }.onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
    }
}

struct FailureView: View {
    let message: String
    let retry: () -> Void
    var body: some View {
        ContentUnavailableView {
            Label("Could not load", systemImage: "wifi.exclamationmark")
        } description: { Text(message) } actions: { Button("Retry", action: retry).buttonStyle(.glass) }
    }
}
