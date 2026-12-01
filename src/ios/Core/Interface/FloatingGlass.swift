import SwiftUI

enum FloatingGlassSize: CaseIterable { case regular, large, compact }

enum FloatingGlass {
    static func height(_ size: FloatingGlassSize) -> CGFloat {
        switch size { case .regular: 44; case .large: 48; case .compact: 36 }
    }
    static func hitSize(_ size: FloatingGlassSize) -> CGFloat { max(44, height(size)) }
    static let segmentPadding: CGFloat = 0
    static let groupPadding: CGFloat = 4
    static let textPadding: CGFloat = 16
    static let fieldPadding: CGFloat = 18
    static let edgeInset: CGFloat = 16
    static let controlGap: CGFloat = 8
    static let secondaryForeground = Color.white.opacity(0.85)
    static let selected = Color.white.opacity(0.22)
}

extension View {
    fileprivate func floatingMaterial(size: FloatingGlassSize, interactive: Bool) -> some View {
        foregroundStyle(.white).tint(.white)
            .frame(minHeight: FloatingGlass.height(size))
            .contentShape(.capsule)
            .glassEffect(interactive ? .regular.interactive() : .regular, in: .capsule)
            .environment(\.colorScheme, .dark)
    }

    func floatingGlassGroup(size: FloatingGlassSize) -> some View {
        floatingGroup(size: size, padding: FloatingGlass.groupPadding)
    }
    func floatingGlassSegmentedGroup(size: FloatingGlassSize) -> some View {
        floatingGroup(size: size, padding: FloatingGlass.segmentPadding)
    }
    fileprivate func floatingGroup(size: FloatingGlassSize, padding: CGFloat) -> some View {
        self.padding(.horizontal, padding)
            .font(.subheadline.weight(.semibold)).buttonStyle(FloatingGroupSlotStyle(size: size))
            .floatingMaterial(size: size, interactive: true)
    }
    func floatingGlassField() -> some View {
        self.padding(.horizontal, FloatingGlass.fieldPadding).floatingMaterial(size: .large, interactive: true)
    }
    func floatingGlassStatus() -> some View {
        self.padding(.horizontal, FloatingGlass.textPadding).floatingMaterial(size: .regular, interactive: false)
    }
}

private struct FloatingGroupSlotStyle: ButtonStyle {
    let size: FloatingGlassSize
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.foregroundStyle(.white)
            .frame(minWidth: FloatingGlass.height(size), minHeight: FloatingGlass.height(size))
            .contentShape(.capsule)
            .background(configuration.isPressed ? Color.white.opacity(0.14) : .clear, in: .capsule)
    }
}

struct FloatingGlassButtonStyle: ButtonStyle {
    let size: FloatingGlassSize
    var textPadding: CGFloat = 0
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(textPadding > 0 ? .subheadline.weight(.semibold) : size == .large ? .title2 : size == .regular ? .title3 : .body)
            .padding(.horizontal, textPadding)
            .frame(minWidth: FloatingGlass.height(size))
            .floatingMaterial(size: size, interactive: true)
            .frame(minWidth: FloatingGlass.hitSize(size), minHeight: FloatingGlass.hitSize(size))
            .contentShape(.capsule)
    }
}
