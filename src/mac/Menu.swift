import AppKit

@MainActor @objc(MomentoMenu) final class MomentoMenu: NSObject, NSMenuDelegate {
    private let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    @objc var hasVisibleItem: Bool { item.isVisible && item.button?.image != nil && item.menu === menu }
    private let menu = NSMenu()
    private var state: [String: String] = [:]

    override init() {
        super.init()
        ProcessInfo.processInfo.disableAutomaticTermination("Momento menu bar")
        NotificationCenter.default.addObserver(self, selector: #selector(choose), name: .init("MomentoChoose"), object: nil)
        item.button?.image = NSImage(systemSymbolName: "photo.on.rectangle.angled", accessibilityDescription: "Momento")
        item.menu = menu
        menu.delegate = self
        NotificationCenter.default.addObserver(self, selector: #selector(update), name: .init("MomentoMenuState"), object: nil)
    }

    @objc private func update(_ note: Notification) {
        state = note.object as? [String: String] ?? [:]
        item.button?.toolTip = state["status"] ?? "Momento"
    }

    func menuNeedsUpdate(_ menu: NSMenu) {
        menu.removeAllItems()
        func add(_ title: String, _ command: String) {
            let entry = menu.addItem(withTitle: title, action: #selector(handle), keyEquivalent: "")
            entry.target = self
            entry.representedObject = command
        }
        add("Open Momento", "open")
        menu.addItem(.separator())
        menu.addItem(withTitle: state["status"] ?? "Sign in to import media", action: nil, keyEquivalent: "")
        if let folder = state["folder"] {
            menu.addItem(withTitle: folder, action: nil, keyEquivalent: "")
            add(state["paused"] == "true" ? "Resume Uploads" : "Pause Uploads", "toggle")
            add("Stop Watching", "remove")
        }
        if state["status"] != nil { add("Choose Import Folder…", "choose") }
        menu.addItem(.separator())
        add("Quit Momento", "quit")
    }

    @objc private func choose() {
        let panel = NSOpenPanel()
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.prompt = "Watch and Upload"
        panel.message = "Upload existing and new media in this folder and its subfolders to " + (state["account"] ?? "Momento")
        let account = state["account"]
        panel.begin { [weak self] result in
            guard result == .OK, let url = panel.url, account == self?.state["account"] else { return }
            NotificationCenter.default.post(name: .init("MomentoFolder"), object: url)
        }
    }

    @objc private func handle(_ sender: NSMenuItem) {
        guard let command = sender.representedObject as? String else { return }
        if command == "quit" { NSApp.terminate(nil); return }
        if command == "choose" { NSApp.activate(); choose(); return }
        if command == "open" { NSApp.activate() }
        if command == "open", let window = NSApp.windows.first(where: { $0.canBecomeMain }) {
            window.makeKeyAndOrderFront(nil)
            return
        }
        NotificationCenter.default.post(name: .init("MomentoMenuCommand"), object: command)
    }
}
