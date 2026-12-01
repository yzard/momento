import SwiftUI

enum ShellTrailing {
    case selectionActions(AnyView)
    case control(AnyView)
}

struct ShellTrailingKey: PreferenceKey {
    static var defaultValue: [Destination: ShellTrailing] { [:] }
    static func reduce(value: inout [Destination: ShellTrailing], nextValue: () -> [Destination: ShellTrailing]) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}
