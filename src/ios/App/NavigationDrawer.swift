import SwiftUI

private enum NavArrowDirection {
    case right, down

    var systemImage: String {
        switch self {
        case .right: "chevron.forward"
        case .down: "chevron.down"
        }
    }
}

struct NavigationDrawer: View {
    @Environment(AppModel.self) private var model
    @SceneStorage("drawerTimelineExpanded") private var timelineExpanded = true
    @SceneStorage("drawerUtilityExpanded") private var utilityExpanded = false
    @SceneStorage("drawerAdminExpanded") private var adminExpanded = false
    let selected: Destination
    let collapsed: Bool
    let toggleRail: (() -> Void)?
    let select: (Destination) -> Void

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Image("BrandMark").resizable().scaledToFit().frame(width: 36, height: 36).accessibilityHidden(true)
                if !collapsed { Text("Momento").font(.title.bold()).lineLimit(1) }
            }.frame(maxWidth: .infinity, alignment: collapsed ? .center : .leading).padding(collapsed ? 8 : 24)
            ScrollView {
                VStack(spacing: 4) {
                    group("Timeline", icon: Destination.timeline.icon, expanded: $timelineExpanded,
                          active: selected == .timeline || ((collapsed || !timelineExpanded) && selected.timeline)) {
                        if !selected.timeline { timelineExpanded = true }
                        select(.timeline)
                    }
                    if timelineExpanded {
                        children([.photos, .videos, .screenshots, .documents].filter { $0.available(model) })
                    }
                    ForEach([Destination.albums, .map, .places, .faces].filter { $0.available(model) }) {
                        row($0, indented: false, compact: false, leafArrow: true)
                    }
                    if Destination.duplicates.available(model) {
                        group("Utility", icon: "wrench.and.screwdriver", expanded: $utilityExpanded,
                              active: (collapsed || !utilityExpanded) && selected == .duplicates) {
                            if selected != .duplicates { utilityExpanded = true }
                            select(.duplicates)
                        }
                        if utilityExpanded { children([.duplicates]) }
                    }
                    row(.trash, indented: false, compact: false, leafArrow: true)
                    if model.session?.user.role == "admin" {
                        group("Admin", icon: "person.badge.shield.checkmark", expanded: $adminExpanded,
                              active: (collapsed || !adminExpanded) && selected.admin) {
                            if !selected.admin { adminExpanded = true }
                            select(.imports)
                        }
                        if adminExpanded { children(Destination.allCases.filter(\.admin)) }
                    }
                }.padding(.horizontal, collapsed ? 8 : 12)
            }
            Divider()
            VStack(spacing: 4) {
                row(.settings, indented: false, compact: false, leafArrow: true)
                if let toggleRail {
                    let title = collapsed ? "Expand navigation" : "Collapse navigation"
                    Button(action: toggleRail) {
                        label(title, icon: collapsed ? "chevron.forward" : "chevron.backward", compact: false, leafArrow: false)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(title)
                    .help(title)
                    .accessibilityIdentifier("navigationRailToggle")
                }
            }.padding(.horizontal, collapsed ? 8 : 12).padding(.vertical, 12)
        }.clipped().accessibilityElement(children: .contain).accessibilityIdentifier("libraryNavigation")
    }

    private func children(_ destinations: [Destination]) -> some View {
        VStack(spacing: collapsed ? 2 : 4) {
            ForEach(destinations) { row($0, indented: !collapsed, compact: collapsed, leafArrow: false) }
        }
    }

    private func row(_ destination: Destination, indented: Bool, compact: Bool, leafArrow: Bool) -> some View {
        Button { select(destination) } label: {
            label(destination.rawValue, icon: destination.icon, compact: compact, leafArrow: leafArrow)
        }
        .buttonStyle(.plain)
        .background(selected == destination ? Color.primary.opacity(0.12) : .clear, in: .capsule)
        .accessibilityAddTraits(selected == destination ? .isSelected : [])
        .padding(.leading, indented ? 20 : 0)
        .accessibilityLabel(destination.rawValue)
        .help(destination.rawValue)
        .accessibilityIdentifier("nav.\(destination.rawValue)")
    }

    private func group(_ title: String, icon: String, expanded: Binding<Bool>, active: Bool, action: @escaping () -> Void) -> some View {
        HStack(spacing: 0) {
            Button(action: action) { label(title, icon: icon, compact: false, leafArrow: false) }
                .buttonStyle(.plain)
                .background(collapsed && active ? Color.primary.opacity(0.12) : .clear, in: .capsule)
                .accessibilityAddTraits(active ? .isSelected : [])
                .accessibilityLabel(title).help(title).accessibilityIdentifier("nav.\(title)")
            Button { expanded.wrappedValue.toggle() } label: {
                Image(systemName: (expanded.wrappedValue ? NavArrowDirection.down : .right).systemImage)
                    .font(collapsed ? .system(size: 16) : .body)
                    .foregroundStyle(.secondary)
                    .frame(width: collapsed ? 32 : 44, height: 48)
                    .contentShape(Rectangle())
            }.buttonStyle(.plain)
                .accessibilityLabel("\(expanded.wrappedValue ? "Collapse" : "Expand") \(title)")
                .accessibilityValue(expanded.wrappedValue ? "Expanded" : "Collapsed")
                .accessibilityIdentifier("nav.arrow.\(title)")
        }
        .background(!collapsed && active ? Color.primary.opacity(0.12) : .clear, in: .capsule)
    }

    private func label(_ title: String, icon: String, compact: Bool, leafArrow: Bool) -> some View {
        HStack(spacing: collapsed ? 0 : 12) {
            Image(systemName: icon).imageScale(compact ? .small : .medium).frame(width: collapsed && leafArrow ? 32 : 24)
            if !collapsed {
                Text(title).font(.subheadline.weight(.medium)).lineLimit(1)
                Spacer(minLength: 0)
            }
            if leafArrow {
                Image(systemName: NavArrowDirection.right.systemImage)
                    .font(collapsed ? .system(size: 16) : .body)
                    .foregroundStyle(.secondary)
                    .frame(width: collapsed ? 32 : 44, height: 48).accessibilityHidden(true)
            }
        }
        .padding(.leading, collapsed ? 0 : 16)
        .padding(.trailing, collapsed || leafArrow ? 0 : 16)
        .frame(maxWidth: .infinity, minHeight: compact ? 36 : 48)
        .contentShape(Rectangle())
    }
}
