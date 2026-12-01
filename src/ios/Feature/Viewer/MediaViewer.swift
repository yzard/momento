import SwiftUI
import AVKit
import Photos

struct MediaPresentation: Identifiable {
    let media: [Media]
    let initial: Int64
    var id: Int64 { initial }
}

struct MediaViewer: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let media: [Media]
    let initial: Int64
    let removed: (Set<Int64>) -> Void
    @State private var selected: Int64 = 0
    @State private var details = false
    @State private var deleting = false
    @State private var album = false
    @State private var shareURL: URL?
    @State private var share = false
    @State private var playback = VideoPlayback()
    @Environment(\.scenePhase) private var scenePhase
    @State private var controls = true
    @State private var busy = false
    @State private var removedIds: Set<Int64> = []
    @State private var size: CGSize = .zero
    @State private var infoWidth: CGFloat = 320
    @GestureState private var infoDrag: CGFloat = 0
    @State private var prefetcher=ViewerPrefetcher()
    @State private var interaction = 0
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var filmstripEdges = [false, false]
    private var remaining: [Media] { media.filter { !removedIds.contains($0.id) } }
    private var current: Media? { remaining.first { $0.id == selected } }
    private var wide: Bool { size.width > size.height && size.width >= 600 }
    private var maximumPanelWidth: CGFloat { min(size.width * 0.6, max(240, size.width - 326)) }
    private var panelWidth: CGFloat { min(max(240, infoWidth - infoDrag), maximumPanelWidth) }
    private var takenDate: Date? {
        let value = current?.dateTaken ?? current?.createdAt ?? ""
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter.date(from: value) ?? ISO8601DateFormatter().date(from: value)
    }
    private var place: String? {
        [current?.locationCity, current?.locationState, current?.locationCountry]
            .compactMap { $0 }.first { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    }
    init(media: [Media], initial: Int64, removed: @escaping (Set<Int64>) -> Void) {
        self.media = media
        self.initial = initial
        self.removed = removed
        _selected = State(initialValue: initial)
    }
    var body: some View {
        NavigationStack {
            GeometryReader { geometry in
            HStack(spacing: 0) {
            ZStack {
                Color.black.ignoresSafeArea()
                TabView(selection: $selected) {
                    ForEach(remaining) { item in
                        MediaPage(item: item, active: item.id == selected, playback: playback, controls: controls, toggleControls: { controls.toggle(); interaction += 1 }).id(MediaAssetRef(item.id,item.assetVersion,.preview)).tag(item.id)
                    }
                }.tabViewStyle(.page(indexDisplayMode: .never))
                    .scrollEdgeEffectHidden(true, for: [.top, .bottom])
                if busy { ProgressView().floatingGlassStatus() }
            }
            .frame(minWidth: 0, maxWidth: .infinity)
            .safeAreaBar(edge: .top) { if controls { header } }
            .safeAreaBar(edge: .bottom) { if controls { footer } }
            if details && wide, let current {
                Rectangle().fill(.secondary).frame(width: 6).contentShape(Rectangle())
                    .gesture(DragGesture().updating($infoDrag) { value, state, _ in state = value.translation.width }
                        .onEnded { infoWidth = min(max(240, infoWidth - $0.translation.width), maximumPanelWidth) })
                    .accessibilityLabel("Resize information panel")
                MediaInformation(item: current, embedded: true, close: { details = false }).frame(width: panelWidth)
            }
            }
            .frame(width: geometry.size.width, height: geometry.size.height)
            }
            .onGeometryChange(for: CGSize.self) { $0.size } action: { size = $0 }
            .environment(\.colorScheme, .dark)
            .toolbar(.hidden, for: .navigationBar)
            .onChange(of: selected) { _, _ in interaction += 1; controls = true }
            .task(id: "\(interaction):\(controls):\(details):\(album):\(share):\(busy):\(deleting):\(voiceOver)") {
                guard controls && current?.mediaType != "video" && !details && !album && !share && !busy && !deleting && !voiceOver else { return }
                do { try await Task.sleep(for: .seconds(4)); controls = false } catch { }
            }
            .sheet(isPresented: Binding(get: { details && !wide }, set: { if !wide { details = $0 } })) { if let current { MediaInformation(item: current, embedded: false, close: { details = false }) } }
            .sheet(isPresented: $album) { AlbumPicker(mediaIds: [selected]) }
            .sheet(isPresented: $share, onDismiss: cleanupShare) { if let shareURL { ShareSheet(url: shareURL) } }
            .confirmationDialog("Move this item to Trash?", isPresented: $deleting) {
                Button("Move to Trash", role: .destructive) { Task { await model.perform {
                    let id = selected
                    let index = remaining.firstIndex(where: { $0.id == id }) ?? 0
                    try await model.trash([id]); removedIds.insert(id); removed([id])
                    if remaining.isEmpty { dismiss() }
                    else { selected = remaining[min(index, remaining.count - 1)].id }
                } } }
            }
            .task(id: current.map { MediaAssetRef($0.id,$0.assetVersion,.preview) }) {
                if let cache=model.cache,let index=remaining.firstIndex(where:{$0.id==selected}){
                    await prefetcher.focus(items:remaining,index:index,cache:cache,api:model.api)
                }
            }
            .task(id: current.map { MediaAssetRef($0.id,$0.assetVersion,.thumbnail) }) {
                guard let current, current.mediaType == "video" else { playback.stop(); return }
                let id = current.id
                playback.load(media: current, api: model.api)
                if let cache = model.cache,
                   let data = try? await cache.data(ref: MediaAssetRef(id,current.assetVersion,.thumbnail),rep: .thumbnail, api: model.api,priority:1),
                   !Task.isCancelled, playback.mediaID == id { playback.poster = UIImage(data: data) }
                while !Task.isCancelled && playback.mediaID == id {
                    playback.synchronize()
                    do { try await Task.sleep(for: .milliseconds(200)) } catch { break }
                }
            }
            .onChange(of: scenePhase) { _, phase in if phase != .active { playback.pause() } }
            .onDisappear { prefetcher.stop();playback.stop();cleanupShare(); Task{await model.api.loads.begin(api:model.api)} }
        }
    }

    private var header: some View {
        GlassEffectContainer(spacing: ViewerChrome.controlGap) {
            HStack(spacing: ViewerChrome.controlGap) {
                Button("Close", systemImage: "chevron.left") { dismiss() }
                    .labelStyle(.iconOnly).buttonStyle(FloatingGlassButtonStyle(size: .regular))
                    .accessibilityIdentifier("viewerClose")
                Spacer(minLength: 0)
                Button { details.toggle() } label: {
                    VStack(spacing: 1) {
                        let heading = ViewerChrome.heading(place: place, date: takenDate)
                        Text(heading.title).font(.headline)
                        if !heading.subtitle.isEmpty {
                            Text(heading.subtitle).font(.footnote).foregroundStyle(FloatingGlass.secondaryForeground)
                        }
                    }.lineLimit(1).minimumScaleFactor(0.8).padding(.horizontal, 20)
                }.buttonStyle(FloatingGlassButtonStyle(size: .regular)).layoutPriority(1)
                    .accessibilityIdentifier("viewerDateLocation")
                Spacer(minLength: 0)
                Menu {
                    Button("Information", systemImage: "info.circle") { details = true }
                    Button("Add to album", systemImage: "rectangle.stack.badge.plus") { album = true }
                    Button("Share original", systemImage: "square.and.arrow.up") { Task { await export(saveToPhotos: false) } }
                    Button("Save to Photos", systemImage: "square.and.arrow.down") { Task { await export(saveToPhotos: true) } }
                    Button("Move to Trash", systemImage: "trash", role: .destructive) { deleting = true }
                } label: { Label("More", systemImage: "ellipsis").labelStyle(.iconOnly) }
                    .buttonStyle(FloatingGlassButtonStyle(size: .regular)).disabled(busy)
                    .accessibilityIdentifier("viewerMore")
            }
        }.font(.title3).foregroundStyle(.white).padding(.horizontal, ViewerChrome.edgeInset).padding(.vertical, 8)
    }

    private var footer: some View {
        VStack(spacing: ViewerChrome.filmstripGap) {
            ScrollViewReader { proxy in
                ScrollView(.horizontal) {
                    LazyHStack(spacing: ViewerChrome.thumbGap) {
                        ForEach(remaining) { item in
                            let compact = horizontalSizeClass == .compact
                            let thumb = ViewerChrome.thumbnail(compact: compact, selected: selected == item.id)
                            Button { selected = item.id } label: {
                                RemoteImage(ref: MediaAssetRef(item.id,item.assetVersion,.tiny),rep: .tiny)
                                    .frame(width: thumb.width, height: thumb.height)
                                    .clipShape(.rect(cornerRadius: compact ? 3 : 4))
                                    .animation(reduceMotion ? nil : .smooth(duration: 0.2), value: selected)
                            }.buttonStyle(.plain).id(item.id)
                                .accessibilityIdentifier("viewerThumbnail.\(item.id)")
                                .accessibilityLabel("View \(item.originalFilename)")
                                .accessibilityAddTraits(selected == item.id ? .isSelected : [])
                        }
                    }
                }.scrollIndicators(.hidden)
                    .onScrollGeometryChange(for: [Bool].self) { geometry in
                        [geometry.visibleRect.minX > 0, geometry.visibleRect.maxX < geometry.contentSize.width]
                    } action: { _, edges in filmstripEdges = edges }
                    .mask {
                        HStack(spacing: 0) {
                            LinearGradient(colors: [filmstripEdges[0] ? .clear : .black, .black], startPoint: .leading, endPoint: .trailing).frame(width: ViewerChrome.filmstripFade)
                            Color.black
                            LinearGradient(colors: [.black, filmstripEdges[1] ? .clear : .black], startPoint: .leading, endPoint: .trailing).frame(width: ViewerChrome.filmstripFade)
                        }
                    }.accessibilityIdentifier("viewerFilmstrip")
                    .onAppear { proxy.scrollTo(selected, anchor: .center) }
                    .onChange(of: selected) { _, id in
                        if reduceMotion { proxy.scrollTo(id, anchor: .center) }
                        else { withAnimation { proxy.scrollTo(id, anchor: .center) } }
                    }
            }
            GlassEffectContainer(spacing: 8) {
                HStack(spacing: 8) {
                    Button("Share", systemImage: "square.and.arrow.up") { Task { await export(saveToPhotos: false) } }
                        .buttonStyle(FloatingGlassButtonStyle(size: .large)).accessibilityIdentifier("viewerShare")
                    Spacer(minLength: 0)
                    HStack(spacing: 0) {
                        Button { album = true } label: { Label("Albums", systemImage: "rectangle.stack").frame(width: FloatingGlass.height(.large), height: FloatingGlass.height(.large)) }
                        Button { details.toggle() } label: { Label("Information", systemImage: "info.circle").frame(width: FloatingGlass.height(.large), height: FloatingGlass.height(.large)) }
                        Button { Task { await export(saveToPhotos: true) } } label: { Label("Save to Photos", systemImage: "square.and.arrow.down").frame(width: FloatingGlass.height(.large), height: FloatingGlass.height(.large)) }
                    }.floatingGlassGroup(size: .large).font(.title2)
                        .accessibilityIdentifier("viewerActions")
                    Spacer(minLength: 0)
                    Button("Trash", systemImage: "trash") { deleting = true }
                        .buttonStyle(FloatingGlassButtonStyle(size: .large)).accessibilityIdentifier("viewerTrash")
                }
            }.labelStyle(.iconOnly).font(.title2).foregroundStyle(.white)
                .buttonBorderShape(.circle).disabled(busy).padding(.horizontal, ViewerChrome.edgeInset).padding(.bottom, 8)
        }
    }

    private func export(saveToPhotos: Bool) async {
        guard let current else { return }; playback.pause(); busy = true; defer { busy = false }
        await model.perform {
            let directory = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            let file = directory.appending(path: (current.originalFilename as NSString).lastPathComponent)
            shareURL = file
            try await model.api.download(path: "media/\(current.id)/original", destination: file)
            if saveToPhotos {
                let authorization = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
                guard authorization == .authorized || authorization == .limited else { throw ClientError.message("Allow Photos access to save this original.") }
                try await PhotoLibrary.saveOriginal(file, isVideo: current.mediaType == "video")
                cleanupShare()
            } else { share = true }
        }
    }
    private func cleanupShare() {
        if let shareURL { try? FileManager.default.removeItem(at: shareURL.deletingLastPathComponent()) }
        shareURL = nil
    }
}

enum ViewerImageLayout {
    static func aspect(preview: CGSize?, width: Int?, height: Int?) -> CGFloat? {
        if let preview, preview.width > 0, preview.height > 0 { return preview.width / preview.height }
        guard let width, let height, width > 0, height > 0 else { return nil }
        return CGFloat(width) / CGFloat(height)
    }

    static func fit(_ aspect: CGFloat, in viewport: CGSize) -> CGSize {
        let width = min(viewport.width, viewport.height * aspect)
        return CGSize(width: width, height: width / aspect)
    }
}

private struct MediaPage: View {
    @Environment(AppModel.self) private var model
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let item: Media
    let active: Bool
    let playback: VideoPlayback
    let controls: Bool
    let toggleControls: () -> Void
    @State private var thumbnail:UIImage?
    @State private var loadedPreview: UIImage?
    @State private var localMiss = false
    private var previewRef: MediaAssetRef { MediaAssetRef(item.id, item.assetVersion, .preview) }
    private var image: UIImage? {
        loadedPreview ?? (localMiss ? nil : model.cache?.previewInMemory(previewRef))
    }
    @State private var error: String?
    @State private var zoom: CGFloat = 1
    @GestureState private var magnification: CGFloat = 1
    var body: some View {
        GeometryReader { viewport in
            let image = self.image
            let aspect = ViewerImageLayout.aspect(preview: image?.size, width: item.width, height: item.height)
            ZStack {
                if item.mediaType == "video" {
                    if active && playback.mediaID == item.id {
                        VideoPlaybackView(playback: playback, controls: controls, toggleControls: toggleControls)
                    } else { RemoteImage(ref: MediaAssetRef(item.id,item.assetVersion,.thumbnail)) }
                } else if let aspect, image != nil || (localMiss && thumbnail != nil) {
                    let fitted = ViewerImageLayout.fit(aspect, in: viewport.size)
                    let width = fitted.width * zoom * magnification
                    let height = fitted.height * zoom * magnification
                    ScrollView([.horizontal, .vertical]) {
                        Color.clear.frame(width: width, height: height)
                            .overlay {
                                ZStack {
                                    if let image {
                                        Image(uiImage: image).resizable().scaledToFit().transition(.opacity)
                                    } else if localMiss, let thumbnail {
                                        Image(uiImage: thumbnail).resizable().scaledToFill().transition(.opacity)
                                    }
                                }
                            }.clipped()
                            .frame(width: max(width, viewport.size.width), height: max(height, viewport.size.height))
                            .accessibilityLabel("Media preview").accessibilityIdentifier("viewerImage")
                            .gesture(MagnifyGesture().updating($magnification) { value, state, _ in state = value.magnification }.onEnded { zoom = min(5, max(1, zoom * $0.magnification)) })
                            .onTapGesture(count: 2) {
                                if reduceMotion { zoom = zoom > 1 ? 1 : 2.5 }
                                else { withAnimation { zoom = zoom > 1 ? 1 : 2.5 } }
                            }
                    }.simultaneousGesture(TapGesture().onEnded(toggleControls))
                } else if let error { Text(error).foregroundStyle(.white).padding() }
                else { ProgressView().tint(.white) }
            }.frame(width: viewport.size.width, height: viewport.size.height)
        }
        .task(id: "\(active)-\(localMiss)-\(MediaLoadDisplay.shared.revision)") {
            guard active, localMiss, loadedPreview == nil, let cache = model.cache else { return }
            let ref = MediaAssetRef(item.id, item.assetVersion, .thumbnail)
            if let bytes = try? await cache.data(ref: ref, rep: .thumbnail, api: model.api, priority: 1),
               !Task.isCancelled { thumbnail = UIImage(data: bytes) }
        }
        .task(id: "\(active)-\(MediaLoadDisplay.shared.revision)") {
            guard active else { localMiss = false; thumbnail = nil; return }
            guard item.mediaType != "video", loadedPreview == nil, let cache = model.cache else { return }
            do {
                let result = try await cache.viewerPreview(previewRef, api: model.api) {
                    if !Task.isCancelled { localMiss = true }
                }
                try Task.checkCancellation()
                let placeholderAspect = ViewerImageLayout.aspect(preview: nil, width: item.width, height: item.height)
                let animate = !result.cached && thumbnail != nil && placeholderAspect != nil && !reduceMotion
                withAnimation(animate ? .easeOut(duration: 0.15) : nil) { loadedPreview = result.image }
            } catch is CancellationError { }
            catch { self.error = error.localizedDescription }
        }
    }
}

private struct MediaInformation: View {
    let item: Media
    let embedded: Bool
    let close: () -> Void
    var body: some View {
        if embedded {
            VStack(spacing: 0) {
                HStack {
                    Text("Information").font(.headline)
                    Spacer()
                    Button("Done", action: close).buttonStyle(.glass)
                }.padding(16)
                information
            }.background(Color(uiColor: .systemGroupedBackground))
        } else {
            NavigationStack {
                information.navigationTitle("Information").navigationBarTitleDisplayMode(.inline)
                    .toolbar { Button("Done", action: close) }
            }
        }
    }
    private var information: some View {
            List {
                LabeledContent("Media ID", value: String(item.id))
                LabeledContent("Filename", value: item.originalFilename)
                LabeledContent("Taken", value: item.dateTaken ?? "Unknown")
                LabeledContent("Added", value: item.createdAt)
                LabeledContent("Type", value: item.mimeType ?? item.mediaType)
                if let size = item.fileSize { LabeledContent("Size", value: ByteCountFormatter.string(fromByteCount: size, countStyle: .file)) }
                if let width = item.width, let height = item.height { LabeledContent("Dimensions", value: "\(width) × \(height)") }
                if let duration = item.durationSeconds { LabeledContent("Duration", value: Duration.seconds(duration).formatted(.time(pattern: .hourMinuteSecond))) }
                if let make = item.cameraMake { LabeledContent("Camera", value: "\(make) \(item.cameraModel ?? "")") }
                if let lens = item.lensModel { LabeledContent("Lens", value: lens) }
                if let make = item.lensMake { LabeledContent("Lens make", value: make) }
                if let iso = item.iso { LabeledContent("ISO", value: String(iso)) }
                if let exposure = item.exposureTime { LabeledContent("Exposure", value: exposure) }
                if let f = item.fNumber { LabeledContent("Aperture", value: "f/\(f)") }
                if let length = item.focalLength { LabeledContent("Focal length", value: "\(length) mm") }
                if let length = item.focalLength35mm { LabeledContent("35 mm equivalent", value: "\(length) mm") }
                if item.locationCity != nil || item.locationState != nil || item.locationCountry != nil { LabeledContent("Place", value: [item.locationCity, item.locationState, item.locationCountry].compactMap { $0 }.joined(separator: ", ")) }
                if let lat = item.gpsLatitude, let lon = item.gpsLongitude { LabeledContent("GPS", value: "\(lat), \(lon)") }
                if let altitude = item.gpsAltitude { LabeledContent("Altitude", value: "\(altitude) m") }
                if let codec = item.videoCodec { LabeledContent("Video codec", value: codec) }
                if let keywords = item.keywords { LabeledContent("Keywords", value: keywords) }
                if let hash = item.contentHash { LabeledContent("SHA-256", value: hash).font(.caption).textSelection(.enabled) }
            }
    }
}

private struct ShareSheet: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> UIActivityViewController { UIActivityViewController(activityItems: [url], applicationActivities: nil) }
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}
