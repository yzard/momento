import SwiftUI

struct ViewerFilmstrip: View {
    let items: [Media]
    @Binding var selected: Int64
    @Binding var position: Int64?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var filmstripEdges = [false, false]

    var body: some View {
        let height = ViewerChrome.thumbnail(compact: horizontalSizeClass == .compact, selected: true).height
        GeometryReader { viewport in
            ScrollView(.horizontal) {
                LazyHStack(spacing: ViewerChrome.thumbGap) {
                    ForEach(items) { item in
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
                }.scrollTargetLayout()
            }
                .contentMargins(.horizontal, max(0, (viewport.size.width - height) / 2), for: .scrollContent)
                .scrollPosition(id: $position, anchor: .center)
                .scrollIndicators(.hidden)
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
        }.frame(height: height)
    }
}
