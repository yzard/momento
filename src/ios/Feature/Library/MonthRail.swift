#if targetEnvironment(macCatalyst)
import SwiftUI

struct MonthRail: View {
    struct Query: Encodable, Equatable {
        let search: String
        let mediaType: String?
        let classification: String?
    }
    struct Marker: Decodable {
        let label: String
        let anchorDate: String
    }
    struct Response: Decodable { let markers: [Marker] }

    @Environment(AppModel.self) private var model
    let query: Query
    let jump: (String) -> Void
    @State private var markers: [Marker] = []
    @State private var hover: Int?

    var body: some View {
        Group {
            if markers.count > 1 {
                GeometryReader { geometry in
                    let height = max(1, geometry.size.height)
                    let last = markers.count - 1
                    let index = { (y: CGFloat) in min(last, max(0, Int((y / height * CGFloat(last)).rounded()))) }
                    ZStack(alignment: .trailing) {
                        Capsule().fill(.secondary.opacity(0.45)).frame(width: 5, height: height)
                        if let hover, markers.indices.contains(hover) {
                            Text(markers[hover].label).monospacedDigit().fixedSize().padding(8)
                                .glassEffect().padding(.trailing, 12)
                                .offset(y: (CGFloat(hover) / CGFloat(last) - 0.5) * height)
                        }
                    }
                    .frame(width: 22, height: height, alignment: .trailing)
                    .contentShape(Rectangle())
                    .onContinuousHover { phase in
                        if case let .active(point) = phase { hover = index(point.y) } else { hover = nil }
                    }
                    .gesture(DragGesture(minimumDistance: 0).onChanged { hover = index($0.location.y) }
                        .onEnded { jump(markers[index($0.location.y)].anchorDate); hover = nil })
                    .accessibilityLabel("Jump to month")
                }.frame(width: 22).padding(.vertical, 60).padding(.trailing, 8)
            } else { Color.clear.frame(width: 0, height: 0) }
        }
        .task(id: query) {
            let response: Response? = try? await model.api.call("timeline/markers", query)
            if !Task.isCancelled { markers = response?.markers ?? [] }
        }
    }
}
#endif
