import SwiftUI

enum InterfaceMetrics {
    static let radiusSmall: CGFloat = 10
    static let radiusMedium: CGFloat = 14
    static let radiusLarge: CGFloat = 20
    static let radiusExtraLarge: CGFloat = 28

    static let gridGap: CGFloat = 2

    static let mediaScrim = Color.black.opacity(0.55)
}

enum ViewerChrome {
    static let edgeInset: CGFloat = 24
    static let controlGap: CGFloat = 12
    static let filmstripGap: CGFloat = 16
    static let thumbGap: CGFloat = 2
    static let filmstripFade: CGFloat = 24

    static func thumbnail(compact: Bool, selected: Bool) -> CGSize {
        let height: CGFloat = compact ? 30 : 44
        return CGSize(width: selected ? height : compact ? 20 : 30, height: height)
    }

    static func heading(place: String?, date: Date?) -> (title: String, subtitle: String) {
        let day = date?.formatted(date: .abbreviated, time: .omitted) ?? "Unknown date"
        let time = date?.formatted(date: .omitted, time: .shortened) ?? ""
        guard let place, !place.isEmpty else { return (day, time) }
        return (place, [day, time].filter { !$0.isEmpty }.joined(separator: "  "))
    }
}
