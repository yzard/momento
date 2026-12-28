import SwiftUI
import BackgroundTasks
#if targetEnvironment(macCatalyst)
import AuthenticationServices
#endif

@main struct MomentoApp: App {
    @UIApplicationDelegateAdaptor(BackupAppDelegate.self) private var delegate
    @State private var model = AppModel.shared
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            Group {
                #if targetEnvironment(macCatalyst)
                if !model.inMenuBar { interface }
                #else
                interface
                #endif
            }
            .environment(model)
            .preferredColorScheme(model.theme == "system" ? nil : model.theme == "dark" ? .dark : .light)
            .tint(Color("InterfaceAccent"))
            .toggleStyle(SystemSwitchToggleStyle())
            .task { await model.prepareSession() }
            .alert("Momento", isPresented: Binding(get: { model.error != nil }, set: { if !$0 { model.error = nil } })) {
                Button("OK") { model.error = nil }
            } message: { Text(model.error ?? "") }
        }
        .onChange(of: phase) { _, phase in
            if phase == .background {
                #if !targetEnvironment(macCatalyst)
                FolderWatcher.shared.schedule()
                model.backup?.schedule()
                #endif
                Task { await model.api.loads.end(api: model.api) }
            } else if phase == .active && model.session != nil {
                #if !targetEnvironment(macCatalyst)
                FolderWatcher.shared.resume()
                #endif
                Task { await model.api.loads.begin(api: model.api) }
            }
        }
    }

    @ViewBuilder private var interface: some View {
        if let session = model.session {
            if session.user.mustChangePassword { PasswordView(required: true) }
            else { MainShell(namespace: session.namespace).id(session.namespace) }
        } else { LoginView() }
    }
}

final class BackupAppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        #if targetEnvironment(macCatalyst)
        FolderWatcher.shared.install()
        #else
        BGTaskScheduler.shared.register(forTaskWithIdentifier: FolderWatcher.identifier, using: .main) { task in
            MainActor.assumeIsolated {
                let work = Task { @MainActor in
                    await AppModel.shared.prepareSession()
                    await FolderWatcher.shared.backgroundPass()
                    task.setTaskCompleted(success: !Task.isCancelled)
                }
                task.expirationHandler = { work.cancel() }
            }
        }
        BGTaskScheduler.shared.register(forTaskWithIdentifier: BackupController.taskIdentifier, using: .main) { task in
            MainActor.assumeIsolated {
                let work = Task { @MainActor in
                    let model = AppModel.shared
                    await model.prepareSession()
                    await model.backup?.runScheduled()
                    task.setTaskCompleted(success: !Task.isCancelled && model.backup?.latestError == nil)
                }
                task.expirationHandler = { work.cancel() }
            }
        }
        #endif
        return true
    }
}

struct LoginView: View {
    @Environment(AppModel.self) private var model
    #if targetEnvironment(macCatalyst)
    @Environment(\.authorizationController) private var authorization
    @State private var choosingPassword = false
    private var matchesWebsite: Bool {
        guard let domain = Bundle.main.object(forInfoDictionaryKey: "MomentoAutoFillDomain") as? String,
              !domain.isEmpty, let origin = try? APIClient.origin(model.loginOrigin, allowHTTP: false) else { return false }
        return origin.absoluteString == "https://" + domain
    }

    private func choosePassword() async {
        guard matchesWebsite, !choosingPassword else { return }
        choosingPassword = true
        defer { choosingPassword = false }
        do {
            let result = try await authorization.performRequest(ASAuthorizationPasswordProvider().createRequest())
            guard matchesWebsite, case let .password(credential) = result else { return }
            username = credential.user
            password = credential.password
            focused = nil
        } catch let error as ASAuthorizationError where error.code == .canceled {
            return
        } catch { model.error = error.localizedDescription }
    }
    #endif
    @State private var username = ""
    @State private var password = ""
    @FocusState private var focused: LoginField?
    private enum LoginField { case server, username, password }
    var body: some View {
        @Bindable var model = model
        NavigationStack {
            Form {
                Section {
                    VStack(alignment: .leading, spacing: 12) {
                        Image("BrandMark").resizable().scaledToFit().frame(width: 72, height: 72).accessibilityLabel("Momento")
                        Text("Your moments. Your home.").font(.largeTitle.bold())
                        Text("Connect to your Momento server to browse and back up your library.").foregroundStyle(.secondary)
                    }.padding(.vertical, 22)
                }
                Section("Server") {
                    TextField("https://photos.example.com", text: $model.loginOrigin).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled().accessibilityIdentifier("server").focused($focused, equals: .server)
                }
                Section("Account") {
                    TextField("Username", text: $username).textContentType(.username).textInputAutocapitalization(.never).autocorrectionDisabled().accessibilityIdentifier("username").focused($focused, equals: .username)
                    SecureField("Password", text: $password).textContentType(.password).accessibilityIdentifier("password").focused($focused, equals: .password)
                    #if targetEnvironment(macCatalyst)
                    if matchesWebsite {
                        Button("AutoFill Password", systemImage: "key") { Task { await choosePassword() } }
                            .disabled(choosingPassword || model.busy)
                    }
                    #endif
                }
                Button { focused = nil; Task { await model.login(origin: model.loginOrigin, username: username, password: password) } } label: {
                    HStack { Spacer(); if model.busy { ProgressView() }; Text("Sign in"); Spacer() }
                }.buttonStyle(ProminentGlassButtonStyle()).disabled(model.busy || model.loginOrigin.isEmpty || username.isEmpty || password.isEmpty)
            }
                .toolbar(.hidden, for: .navigationBar)
                .scrollEdgeEffectHidden(true, for: .top)
                .onChange(of: model.loginOrigin) { _, _ in username = ""; password = "" }
        }
    }
}
