import AppKit

@MainActor @objc(MomentoMenu) final class MomentoMenu: NSObject, NSMenuDelegate {
    private let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    @objc var hasVisibleItem: Bool { item.isVisible && item.button?.image != nil && item.button?.target === self }
    private let menu = NSMenu()
    private let progressPanel = NSView(frame: NSRect(x: 0, y: 0, width: 344, height: 96))
    private let summary = NSTextField(labelWithString: "")
    private let volume = NSTextField(labelWithString: "")
    private let detail = NSTextField(labelWithString: "")
    private let bar = NSProgressIndicator()
    private var pendingMenu: Task<Void, Never>?
    private var windows: [NSWindow] {
        NSApp.windows.filter { isInterface($0) && ($0.isVisible || $0.isMiniaturized) }
    }
    private var state: [String: String] = [:]

    override init() {
        super.init()
        ProcessInfo.processInfo.disableAutomaticTermination("Momento menu bar")
        NotificationCenter.default.addObserver(self, selector: #selector(choose), name: .init("MomentoChoose"), object: nil)
        item.button?.image = NSImage(systemSymbolName: "photo.on.rectangle.angled", accessibilityDescription: "Momento")
        item.button?.target = self
        item.button?.action = #selector(clicked)
        item.button?.sendAction(on: [.leftMouseUp, .rightMouseUp])
        let center = NotificationCenter.default
        center.addObserver(self, selector: #selector(becameMain), name: NSWindow.didBecomeMainNotification, object: nil)
        center.addObserver(self, selector: #selector(closing), name: NSWindow.willCloseNotification, object: nil)
        menu.delegate = self
        configureProgress()
        NotificationCenter.default.addObserver(self, selector: #selector(update), name: .init("MomentoMenuState"), object: nil)
    }

    private func isInterface(_ window: NSWindow) -> Bool {
        !(window is NSPanel) && window.styleMask.contains(.closable) && window.parent == nil
    }

    @objc private func becameMain(_ note: Notification) {
        guard let window = note.object as? NSWindow else { return }
        if isInterface(window), NSApp.activationPolicy() == .accessory {
            NSApp.setActivationPolicy(.regular)
            NotificationCenter.default.post(name: .init("MomentoMenuCommand"), object: "show")
        }
    }

    @objc private func closing(_ note: Notification) {
        guard let window = note.object as? NSWindow, isInterface(window) else { return }
        guard !windows.contains(where: { $0 !== window }), hasVisibleItem else { return }
        NSApp.setActivationPolicy(.accessory)
        NotificationCenter.default.post(name: .init("MomentoMenuCommand"), object: "close")
    }

    @objc private func clicked() {
        guard let button = item.button else { return }
        pendingMenu?.cancel()
        let event = NSApp.currentEvent
        if event?.type == .rightMouseUp || event?.modifierFlags.contains(.control) == true {
            showMenu(button)
        } else if event?.clickCount == 2 || pendingMenu != nil {
            pendingMenu = nil
            open()
        } else {
            pendingMenu = Task { [weak self, weak button] in
                do { try await Task.sleep(for: .seconds(NSEvent.doubleClickInterval)) }
                catch { return }
                guard let self, let button else { return }
                self.showMenu(button)
            }
        }
    }

    private func showMenu(_ button: NSStatusBarButton) {
        pendingMenu = nil
        menu.popUp(positioning: nil, at: NSPoint(x: 0, y: button.bounds.maxY), in: button)
    }

    private func open() {
        NSApp.setActivationPolicy(.regular)
        NSApp.activate()
        if let window = windows.first {
            if window.isMiniaturized { window.deminiaturize(nil) }
            window.makeKeyAndOrderFront(nil)
        } else {
            NotificationCenter.default.post(name: .init("MomentoMenuCommand"), object: "open")
        }
    }

    private func configureProgress() {
        for (label, y) in [(summary, 70), (volume, 26), (detail, 5)] {
            label.frame = NSRect(x: 16, y: y, width: 312, height: 19)
            label.lineBreakMode = .byTruncatingMiddle
            label.font = .monospacedDigitSystemFont(ofSize: 13, weight: .regular)
            progressPanel.addSubview(label)
        }
        summary.font = .systemFont(ofSize: 13, weight: .semibold)
        detail.textColor = .secondaryLabelColor
        bar.frame = NSRect(x: 16, y: 47, width: 312, height: 18)
        bar.isIndeterminate = false
        bar.maxValue = 1
        progressPanel.addSubview(bar)
    }

    @objc private func update(_ note: Notification) {
        state = note.object as? [String: String] ?? [:]
        summary.stringValue = state["summary"] ?? "Import Folder"
        volume.stringValue = state["volume"] ?? ""
        detail.stringValue = state["status"] ?? "Sign in to import media"
        detail.toolTip = detail.stringValue
        bar.doubleValue = Double(state["fraction"] ?? "") ?? 0
        bar.isHidden = state["fraction"] == nil
        item.button?.toolTip = state["summary"] ?? detail.stringValue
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
        if state["folder"] != nil {
            let progress = NSMenuItem()
            progress.view = progressPanel
            menu.addItem(progress)
        } else {
            menu.addItem(withTitle: state["status"] ?? "Sign in to import media", action: nil, keyEquivalent: "")
        }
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
        if command == "open" { open(); return }
        NotificationCenter.default.post(name: .init("MomentoMenuCommand"), object: command)
    }
}
