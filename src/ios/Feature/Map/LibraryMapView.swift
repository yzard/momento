import SwiftUI
import MapKit

struct LibraryMapView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.pageActive) private var active
    @State private var provider=CurrentLocationProvider()
    @State private var fix:CLLocation?
    @State private var moved=false
    @State private var locate=0
    @State private var span=MKCoordinateSpan(latitudeDelta:180,longitudeDelta:360)
    @State private var selectedMarker:Int64?
    @SceneStorage("libraryMapViewport") private var savedViewport = ""
    @State private var camera: MapCameraPosition = .rect(.world)
    @State private var restored = false
    @State private var selectionRequest: Task<Void, Never>?
    @State private var clusters: [MapCluster] = []
    @State private var bounds = BoundingBox(north: 85, south: -85, east: 180, west: -180)
    @State private var gallery: MediaPresentation?
    @State private var request: Task<Void, Never>?
    @State private var hasViewport = false
    @State private var checkedOnOpen = false
    @State private var mapSize: CGSize = .zero
    @Environment(\.scenePhase) private var scenePhase
    private static let debounce: Duration = .milliseconds(250)
    private func refresh() {
        guard active, hasViewport, mapSize.width > 0, let store = model.mapTiles else { return }
        guard let zoom = MapTileGrid.zoom(width: mapSize.width, longitudeDelta: span.longitudeDelta) else { return }
        let viewport = MapProjection.query(bounds)
        request?.cancel()
        request = Task {
            do {
                try await Task.sleep(for: Self.debounce)
                try await store.load(viewport, zoom: MapTileGrid.clusterZoom(zoom), afterCacheRead:{
                    if !checkedOnOpen {
                        checkedOnOpen = true
                        Task { await check(throttled:false) }
                    }
                }) { clusters = $0 }
            } catch is CancellationError {} catch { if !Task.isCancelled { model.error = error.localizedDescription } }
        }
    }
    private func check(throttled: Bool) async {
        guard active, let store = model.mapTiles else { return }
        if (try? await store.check(throttled:throttled)) == true { refresh() }
    }
    private func longitude(_ value: Double) -> Double {
        if (-180...180).contains(value) { return value }
        return (value + 540).truncatingRemainder(dividingBy:360) - 180
    }
    private func center(_ coordinate: CLLocationCoordinate2D, zoom: Int) {
        let scale = MKMapRect.world.width / (256 * exp2(Double(zoom)))
        let point = MKMapPoint(coordinate)
        let width = mapSize.width * scale
        let height = mapSize.height * scale
        camera = .rect(MKMapRect(x: point.x - width / 2, y: point.y - height / 2, width: width, height: height))
    }

    private func restoreViewport() {
        guard !restored, mapSize.width > 0, mapSize.height > 0 else { return }
        restored = true
        let values = savedViewport.split(separator: ",").map { Double($0) }
        guard values.count == 3, let lat = values[0], let lng = values[1], let zoom = values[2],
              (-90...90).contains(lat), (-180...180).contains(lng), (2...20).contains(zoom) else {
            center(CLLocationCoordinate2D(latitude: 0, longitude: 0), zoom: 2)
            return
        }
        center(CLLocationCoordinate2D(latitude: lat, longitude: lng), zoom: Int(zoom))
    }

    private var locateButton: some View {
        Button("Locate me", systemImage: "location") { moved = false; locate += 1 }
            .labelStyle(.iconOnly).buttonStyle(FloatingGlassButtonStyle(size: .large))
            .accessibilityIdentifier("mapLocate")
    }

    var body: some View {
        Map(position: $camera, interactionModes: [.pan, .zoom]) {
            if let fix {
                MapCircle(center:fix.coordinate,radius:fix.horizontalAccuracy).foregroundStyle(.blue.opacity(0.12))
                UserAnnotation()
            }
            ForEach(clusters) { cluster in
                Annotation("Media group", coordinate: MapProjection.display(.init(latitude: cluster.lat, longitude: cluster.lng))) {
                    Button { open(cluster) } label: {
                        MapClusterMarker(count: cluster.count) {
                            RemoteImage(ref: MediaAssetRef(cluster.representativeId,cluster.representativeAssetVersion,selectedMarker == cluster.representativeId ? .thumbnail : .tiny),rep: selectedMarker == cluster.representativeId ? .thumbnail : .tiny)
                        }
                    }.buttonStyle(.plain).accessibilityLabel("\(cluster.count) media")
                        .accessibilityIdentifier("mapCluster.\(cluster.id)")
                }.annotationTitles(.hidden)
            }
        }
        .mapControls { MapCompass(); MapScaleView() }
        .overlay(alignment: .bottomTrailing) {
            if provider.deniedHint {
                Text("Location access is turned off.").floatingGlassStatus().padding(.trailing, FloatingGlass.edgeInset)
            }
        }
        .preference(key: ShellTrailingKey.self, value: active ? [.map: .control(AnyView(locateButton))] : [:])
        .onChange(of:camera.positionedByUser){_,user in if user{moved=true}}
        .task(id:"\(active)-\(locate)-\(restored)"){
            guard active, restored else { return }
            fix=await provider.fix()
            guard !Task.isCancelled,let fix,!moved else{return}
            let level = MapTileGrid.zoom(width: mapSize.width, longitudeDelta: span.longitudeDelta) ?? 2
            center(fix.coordinate, zoom: max(12, level))
        }
        .onGeometryChange(for: CGSize.self) { $0.size } action: { size in
            mapSize = size
            restoreViewport()
            refresh()
        }
        .onMapCameraChange(frequency: .onEnd) { context in
            let region = context.region
            guard region.span.latitudeDelta > 0, region.span.longitudeDelta > 0,
                  CLLocationCoordinate2DIsValid(region.center) else { return }
            selectionRequest?.cancel()
            hasViewport = true
            if camera.positionedByUser, let level = MapTileGrid.zoom(width: mapSize.width, longitudeDelta: region.span.longitudeDelta) {
                savedViewport = "\(region.center.latitude),\(region.center.longitude),\(level)"
            }
            span=region.span
            bounds = BoundingBox(north: min(90, region.center.latitude + region.span.latitudeDelta / 2), south: max(-90, region.center.latitude - region.span.latitudeDelta / 2),
                east: region.span.longitudeDelta >= 360 ? 180 : longitude(region.center.longitude + region.span.longitudeDelta / 2),
                west: region.span.longitudeDelta >= 360 ? -180 : longitude(region.center.longitude - region.span.longitudeDelta / 2))
            refresh()
        }
        .task(id:"\(active)-\(model.mapTiles != nil)") {
            guard active else { selectionRequest?.cancel(); checkedOnOpen = false; request?.cancel(); model.mapTiles?.close(); return }
            model.mapTiles?.onVersionChange = { refresh() }
            refresh()
            while !Task.isCancelled {
                do { try await Task.sleep(for:.seconds(300)) } catch { return }
                if scenePhase == .active { await check(throttled:false); refresh() }
            }
        }
        .onChange(of:scenePhase) { _,phase in
            if phase == .active && checkedOnOpen { Task { await check(throttled:true); refresh() } }
        }
        .onReceive(NotificationCenter.default.publisher(for:MediaNetwork.networkChanged)) { _ in
            if checkedOnOpen && MediaNetwork.shared.online { Task { await check(throttled:true); refresh() } }
        }
        .onReceive(NotificationCenter.default.publisher(for:.mapLibraryChanged)) { _ in Task { await check(throttled:false) } }
        .onDisappear { selectionRequest?.cancel(); checkedOnOpen = false; request?.cancel(); model.mapTiles?.close() }
        .fullScreenCover(item: $gallery, onDismiss: { selectedMarker = nil }) { presentation in
            MediaViewer(media: presentation.media, initial: presentation.initial, removed: { _ in refresh() })
        }
    }

    private func open(_ cluster: MapCluster) {
        selectionRequest?.cancel()
        selectedMarker = cluster.representativeId
        let query = MapMediaRequest(bounds: MapProjection.query(bounds), geohashPrefixes: [cluster.id])
        selectionRequest = Task {
            do {
                let result: MapMediaResponse = try await model.api.call("map/media", query)
                guard !Task.isCancelled, let first = result.items.first else { return }
                let representative = result.items.first { $0.id == cluster.representativeId } ?? first
                gallery = MediaPresentation(media: result.items, initial: representative.id)
            } catch {
                if !Task.isCancelled { model.error = error.localizedDescription }
            }
        }
    }
}
