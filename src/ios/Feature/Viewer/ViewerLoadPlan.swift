import Foundation

struct ViewerLoadPlan {
    struct Entry: Hashable {
        let ref: MediaAssetRef
        let rep: MediaRep
        let priority: Int
        var path: String { ref.path }
        var key: String { ref.loadKey(rep) }
    }
    static func strip(items: [Media], focus: Int, radius: Int = 12) -> [Entry] {
        guard items.indices.contains(focus) else { return [] }
        return items[max(0, focus - radius)...min(items.count - 1, focus + radius)].map {
            Entry(ref: MediaAssetRef($0.id, $0.assetVersion, .tiny), rep: .tiny, priority: 2)
        }
    }

    let entries: [Entry]
    init(items: [Media], focus: Int, idle: Bool, metered: Bool) {
        guard items.indices.contains(focus) else { entries = []; return }
        var plan: [Entry] = []
        func add(_ item: Media, _ priority: Int) {
            let rep: MediaRep = priority == 0 || priority == 4 ? .preview : .thumbnail
            plan.append(Entry(ref: MediaAssetRef(item.id,item.assetVersion,rep),rep: rep,priority: priority))
        }
        if items[focus].mediaType == "image" { add(items[focus], 0) }
        add(items[focus], 1)
        let offsets = [1, -1, 2, -2].filter { items.indices.contains(focus + $0) }
        for i in offsets { add(items[focus + i], 3) }
        for i in offsets where items[focus + i].mediaType == "image" && (abs(i) == 1 || idle && !metered) {
            add(items[focus + i], 4)
        }
        entries = plan
    }
}
