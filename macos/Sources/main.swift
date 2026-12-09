import Cocoa
import WebKit
import UniformTypeIdentifiers

final class LocalWebAppSchemeHandler: NSObject, WKURLSchemeHandler {
    private let webRoot: URL

    init(webRoot: URL) {
        self.webRoot = webRoot
        super.init()
    }

    func webView(_ webView: WKWebView, start urlSchemeTask: WKURLSchemeTask) {
        guard let url = urlSchemeTask.request.url else {
            urlSchemeTask.didFailWithError(NSError(domain: "QalamScheme", code: 400))
            return
        }
        var relPath = url.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if relPath.isEmpty { relPath = "index.html" }

        let fileURL = webRoot.appendingPathComponent(relPath).standardizedFileURL
        guard fileURL.path.hasPrefix(webRoot.standardizedFileURL.path),
              let data = try? Data(contentsOf: fileURL) else {
            let notFound = HTTPURLResponse(url: url, statusCode: 404, httpVersion: "HTTP/1.1", headerFields: nil)!
            urlSchemeTask.didReceive(notFound)
            urlSchemeTask.didFinish()
            return
        }

        let mime = mimeType(for: fileURL.pathExtension.lowercased())
        let response = URLResponse(
            url: url,
            mimeType: mime,
            expectedContentLength: data.count,
            textEncodingName: mime.hasPrefix("text/") || mime.contains("javascript") || mime.contains("json") ? "utf-8" : nil
        )
        urlSchemeTask.didReceive(response)
        urlSchemeTask.didReceive(data)
        urlSchemeTask.didFinish()
    }

    func webView(_ webView: WKWebView, stop urlSchemeTask: WKURLSchemeTask) {}

    private func mimeType(for ext: String) -> String {
        switch ext {
        case "html", "htm": return "text/html"
        case "css": return "text/css"
        case "js": return "application/javascript"
        case "json", "webmanifest": return "application/json"
        case "svg": return "image/svg+xml"
        case "png": return "image/png"
        case "ttf": return "font/ttf"
        case "woff2": return "font/woff2"
        default: return "application/octet-stream"
        }
    }
}

final class AppDelegate: NSObject, NSApplicationDelegate, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate {
    private var window: NSWindow!
    private var webView: WKWebView!
    private lazy var urlSession: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 20
        cfg.timeoutIntervalForResource = 35
        cfg.httpAdditionalHeaders = [
            "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) AppleWebKit/605.1.15 (KHTML, like Gecko) QalamEInkMac/1.0"
        ]
        return URLSession(configuration: cfg)
    }()

    func applicationDidFinishLaunching(_ notification: Notification) {
        setupMenus()
        setupWindow()
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
        return true
    }

    private func setupWindow() {
        let screenFrame = NSScreen.main?.visibleFrame ?? NSRect(x: 0, y: 0, width: 1280, height: 860)
        let w = min(1240.0, screenFrame.width * 0.88)
        let h = min(860.0, screenFrame.height * 0.90)
        let rect = NSRect(
            x: screenFrame.midX - w / 2,
            y: screenFrame.midY - h / 2,
            width: w,
            height: h
        )

        window = NSWindow(
            contentRect: rect,
            styleMask: [.titled, .closable, .miniaturizable, .resizable],
            backing: .buffered,
            defer: false
        )
        window.title = "QALAM — Warm E-Ink Studio"
        window.titlebarAppearsTransparent = true
        window.isMovableByWindowBackground = true
        window.minSize = NSSize(width: 780, height: 560)
        window.backgroundColor = NSColor(red: 0.957, green: 0.922, blue: 0.816, alpha: 1.0) // #F4EBD0 Warm Amber

        let config = WKWebViewConfiguration()
        config.preferences.setValue(true, forKey: "developerExtrasEnabled")
        let contentController = WKUserContentController()
        contentController.add(self, name: "qalamMac")
        config.userContentController = contentController

        let webRoot = Bundle.main.resourceURL!.appendingPathComponent("webapp")
        config.setURLSchemeHandler(LocalWebAppSchemeHandler(webRoot: webRoot), forURLScheme: "qalam")

        webView = WKWebView(frame: window.contentView!.bounds, configuration: config)
        webView.autoresizingMask = [.width, .height]
        webView.navigationDelegate = self
        webView.uiDelegate = self
        webView.setValue(false, forKey: "drawsBackground")

        window.contentView?.addSubview(webView)
        window.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)

        if let startUrl = URL(string: "qalam://app/index.html") {
            webView.load(URLRequest(url: startUrl))
        }
    }

    // Open target="_blank" external links in default macOS browser
    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        if let url = navigationAction.request.url,
           url.scheme == "http" || url.scheme == "https" {
            NSWorkspace.shared.open(url)
        }
        return nil
    }

    // Support JS prompt(), confirm(), and alert() cleanly inside WKWebView
    func webView(
        _ webView: WKWebView,
        runJavaScriptAlertPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping () -> Void
    ) {
        let alert = NSAlert()
        alert.messageText = message
        alert.addButton(withTitle: "OK")
        alert.runModal()
        completionHandler()
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptConfirmPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (Bool) -> Void
    ) {
        let alert = NSAlert()
        alert.messageText = message
        alert.addButton(withTitle: "Confirm")
        alert.addButton(withTitle: "Cancel")
        completionHandler(alert.runModal() == .alertFirstButtonReturn)
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptTextInputPanelWithPrompt prompt: String,
        defaultText: String?,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (String?) -> Void
    ) {
        let alert = NSAlert()
        alert.messageText = prompt
        alert.addButton(withTitle: "Save")
        alert.addButton(withTitle: "Cancel")
        let input = NSTextField(frame: NSRect(x: 0, y: 0, width: 320, height: 24))
        input.stringValue = defaultText ?? ""
        alert.accessoryView = input
        let resp = alert.runModal()
        completionHandler(resp == .alertFirstButtonReturn ? input.stringValue : nil)
    }

    // Native File Picker for <input type="file"> (KITAB E-Book Importer)
    func webView(
        _ webView: WKWebView,
        runOpenPanelWith parameters: WKOpenPanelParameters,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping ([URL]?) -> Void
    ) {
        let panel = NSOpenPanel()
        panel.canChooseFiles = true
        panel.canChooseDirectories = false
        panel.allowsMultipleSelection = parameters.allowsMultipleSelection
        panel.prompt = "Open E-Book in KITAB"
        panel.beginSheetModal(for: window) { response in
            completionHandler(response == .OK ? panel.urls : nil)
        }
    }

    // ---------- Native Swift <-> JS Bridge (CORS-Free URLSession + ~/Documents/QalamVault) ----------

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any],
              let id = body["id"] as? String,
              let action = body["action"] as? String else { return }

        switch action {
        case "fetchText":
            guard let urlStr = body["url"] as? String, let url = URL(string: urlStr) else {
                sendCallback(id: id, ok: false, payload: "Invalid URL")
                return
            }
            var req = URLRequest(url: url)
            if let accept = body["accept"] as? String {
                req.setValue(accept, forHTTPHeaderField: "Accept")
            }
            if let headers = body["headers"] as? [String: String] {
                for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
            }
            urlSession.dataTask(with: req) { data, response, error in
                if let error = error {
                    self.sendCallback(id: id, ok: false, payload: error.localizedDescription)
                    return
                }
                if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                    self.sendCallback(id: id, ok: false, payload: "HTTP \(http.statusCode)")
                    return
                }
                guard let data = data else {
                    self.sendCallback(id: id, ok: false, payload: "Empty response")
                    return
                }
                let text = String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1) ?? ""
                self.sendCallback(id: id, ok: true, payload: text)
            }.resume()

        case "fetchBase64":
            guard let urlStr = body["url"] as? String, let url = URL(string: urlStr) else {
                sendCallback(id: id, ok: false, payload: "Invalid URL")
                return
            }
            urlSession.dataTask(with: url) { data, response, error in
                if let error = error {
                    self.sendCallback(id: id, ok: false, payload: error.localizedDescription)
                    return
                }
                if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                    self.sendCallback(id: id, ok: false, payload: "HTTP \(http.statusCode)")
                    return
                }
                guard let data = data else {
                    self.sendCallback(id: id, ok: false, payload: "Empty binary payload")
                    return
                }
                self.sendCallback(id: id, ok: true, payload: data.base64EncodedString())
            }.resume()

        case "saveVaultNote":
            let subFolder = (body["subFolder"] as? String ?? "notes")
                .replacingOccurrences(of: "..", with: "")
                .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            let fileName = (body["fileName"] as? String ?? "note.md")
                .replacingOccurrences(of: "/", with: "-")
            let content = body["content"] as? String ?? ""

            let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
            let targetDir = docs.appendingPathComponent("QalamVault").appendingPathComponent(subFolder)
            do {
                try FileManager.default.createDirectory(at: targetDir, withIntermediateDirectories: true)
                let fileUrl = targetDir.appendingPathComponent(fileName)
                try content.write(to: fileUrl, atomically: true, encoding: .utf8)
                sendCallback(id: id, ok: true, payload: "~/Documents/QalamVault/\(subFolder)/\(fileName)")
            } catch {
                sendCallback(id: id, ok: false, payload: error.localizedDescription)
            }

        case "openVaultFolder":
            let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
            let vaultDir = docs.appendingPathComponent("QalamVault")
            try? FileManager.default.createDirectory(at: vaultDir, withIntermediateDirectories: true)
            NSWorkspace.shared.open(vaultDir)
            sendCallback(id: id, ok: true, payload: "opened")

        case "startWindowDrag":
            DispatchQueue.main.async {
                if let event = NSApp.currentEvent {
                    self.window.performDrag(with: event)
                }
            }
            sendCallback(id: id, ok: true, payload: "ok")

        case "setWindowShade":
            let shade = body["shade"] as? String ?? "warm"
            DispatchQueue.main.async {
                switch shade {
                case "sepia":
                    self.window.backgroundColor = NSColor(red: 0.922, green: 0.851, blue: 0.655, alpha: 1.0)
                    self.window.appearance = NSAppearance(named: .aqua)
                case "daylight":
                    self.window.backgroundColor = NSColor(red: 0.973, green: 0.965, blue: 0.941, alpha: 1.0)
                    self.window.appearance = NSAppearance(named: .aqua)
                case "obsidian":
                    self.window.backgroundColor = NSColor(red: 0.071, green: 0.063, blue: 0.047, alpha: 1.0)
                    self.window.appearance = NSAppearance(named: .darkAqua)
                default:
                    self.window.backgroundColor = NSColor(red: 0.957, green: 0.922, blue: 0.816, alpha: 1.0)
                    self.window.appearance = NSAppearance(named: .aqua)
                }
            }
            sendCallback(id: id, ok: true, payload: "ok")

        default:
            sendCallback(id: id, ok: false, payload: "Unknown bridge action")
        }
    }

    private func sendCallback(id: String, ok: Bool, payload: String) {
        let encoded = (try? JSONEncoder().encode(payload)).flatMap { String(data: $0, encoding: .utf8) } ?? "\"\""
        let js = "window.__qalamMacCallback(\"\(id)\", \(ok ? "true" : "false"), \(encoded));"
        DispatchQueue.main.async {
            self.webView.evaluateJavaScript(js, completionHandler: nil)
        }
    }

    // ---------- Native macOS Menu Bar ----------

    private func setupMenus() {
        let mainMenu = NSMenu()

        // App Menu
        let appItem = NSMenuItem()
        let appMenu = NSMenu()
        appMenu.addItem(withTitle: "About QALAM E-Ink Studio", action: #selector(NSApplication.orderFrontStandardAboutPanel(_:)), keyEquivalent: "")
        appMenu.addItem(.separator())
        appMenu.addItem(withTitle: "Hide QALAM", action: #selector(NSApplication.hide(_:)), keyEquivalent: "h")
        appMenu.addItem(withTitle: "Quit QALAM", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q")
        appItem.submenu = appMenu
        mainMenu.addItem(appItem)

        // File Menu
        let fileItem = NSMenuItem()
        let fileMenu = NSMenu(title: "File")
        fileMenu.addItem(withTitle: "Open E-Book in KITAB…", action: #selector(menuOpenBook), keyEquivalent: "o")
        fileMenu.addItem(withTitle: "Sync Daily Feeds", action: #selector(menuSyncFeeds), keyEquivalent: "s")
        fileMenu.addItem(.separator())
        fileMenu.addItem(withTitle: "Open ~/Documents/QalamVault in Finder", action: #selector(menuOpenVault), keyEquivalent: "")
        fileItem.submenu = fileMenu
        mainMenu.addItem(fileItem)

        // Edit Menu (enables standard ⌘C / ⌘V / ⌘A inside WebView)
        let editItem = NSMenuItem()
        let editMenu = NSMenu(title: "Edit")
        editMenu.addItem(withTitle: "Cut", action: #selector(NSText.cut(_:)), keyEquivalent: "x")
        editMenu.addItem(withTitle: "Copy", action: #selector(NSText.copy(_:)), keyEquivalent: "c")
        editMenu.addItem(withTitle: "Paste", action: #selector(NSText.paste(_:)), keyEquivalent: "v")
        editMenu.addItem(withTitle: "Select All", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a")
        editItem.submenu = editMenu
        mainMenu.addItem(editItem)

        // E-Ink View Menu
        let viewItem = NSMenuItem()
        let viewMenu = NSMenu(title: "E-Ink Display")
        viewMenu.addItem(withTitle: "Warm Amber Paper (Default)", action: #selector(shadeWarm), keyEquivalent: "")
        viewMenu.addItem(withTitle: "Deep Sepia Evening", action: #selector(shadeSepia), keyEquivalent: "")
        viewMenu.addItem(withTitle: "Daylight Carta Paper", action: #selector(shadeDaylight), keyEquivalent: "")
        viewMenu.addItem(withTitle: "Obsidian Warm Night", action: #selector(shadeObsidian), keyEquivalent: "")
        viewMenu.addItem(.separator())
        viewMenu.addItem(withTitle: "Clean Ink Ghost Purge", action: #selector(menuCleanInk), keyEquivalent: "r")
        viewItem.submenu = viewMenu
        mainMenu.addItem(viewItem)

        // Suite Navigation Menu (⌘1 .. ⌘6)
        let suiteItem = NSMenuItem()
        let suiteMenu = NSMenu(title: "Suite")
        suiteMenu.addItem(withTitle: "TODAY — Daily Brief", action: #selector(tabToday), keyEquivalent: "1")
        suiteMenu.addItem(withTitle: "ASTROLB — Celestial HUD", action: #selector(tabAstrolb), keyEquivalent: "2")
        suiteMenu.addItem(withTitle: "BAYAN — Qur'an & Roots", action: #selector(tabBayan), keyEquivalent: "3")
        suiteMenu.addItem(withTitle: "WARAQ — Papers & Mermaid", action: #selector(tabWaraq), keyEquivalent: "4")
        suiteMenu.addItem(withTitle: "KITAB — E-Book Reader", action: #selector(tabKitab), keyEquivalent: "5")
        suiteMenu.addItem(withTitle: "VAULT — OPDS & Portals", action: #selector(tabVault), keyEquivalent: "6")
        suiteItem.submenu = suiteMenu
        mainMenu.addItem(suiteItem)

        NSApp.mainMenu = mainMenu
    }

    private func sendMenu(_ cmd: String, _ arg: String = "") {
        webView?.evaluateJavaScript("window.__qalamMenuCommand('\(cmd)', '\(arg)');", completionHandler: nil)
    }

    @objc private func menuOpenBook() { sendMenu("openBook") }
    @objc private func menuSyncFeeds() { sendMenu("sync") }
    @objc private func menuCleanInk() { sendMenu("cleanInk") }
    @objc private func menuOpenVault() {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        let vaultDir = docs.appendingPathComponent("QalamVault")
        try? FileManager.default.createDirectory(at: vaultDir, withIntermediateDirectories: true)
        NSWorkspace.shared.open(vaultDir)
    }

    @objc private func shadeWarm() { sendMenu("shade", "warm") }
    @objc private func shadeSepia() { sendMenu("shade", "sepia") }
    @objc private func shadeDaylight() { sendMenu("shade", "daylight") }
    @objc private func shadeObsidian() { sendMenu("shade", "obsidian") }

    @objc private func tabToday() { sendMenu("tab", "today") }
    @objc private func tabAstrolb() { sendMenu("tab", "astrolb") }
    @objc private func tabBayan() { sendMenu("tab", "bayan") }
    @objc private func tabWaraq() { sendMenu("tab", "waraq") }
    @objc private func tabKitab() { sendMenu("tab", "kitab") }
    @objc private func tabVault() { sendMenu("tab", "vault") }
}

let app = NSApplication.shared
app.setActivationPolicy(.regular)
let delegate = AppDelegate()
app.delegate = delegate
app.run()
