import Foundation
import Security

struct SavedSession: Codable, Sendable {
    var origin: URL
    var tokens: TokenPair
    var user: User
    var namespace: String
}

#if targetEnvironment(macCatalyst)
struct SessionVault {
    private func access(_ request: [String: Any]) throws -> Data? {
        guard let url = Bundle.main.builtInPlugInsURL?.appending(path: "Menu.bundle"),
              let bundle = Bundle(url: url), bundle.load(),
              let type = bundle.classNamed("MomentoVault") as? NSObject.Type else {
            throw ClientError.message("Mac Keychain component unavailable.")
        }
        var input = request
        input["service"] = "io.github.yzard.momento.mac.session" +
            (ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] == nil ? "" : ".tests")
        let vault = type.init()
        guard let reply = vault.perform(NSSelectorFromString("access:"), with: input as NSDictionary)?.takeUnretainedValue() as? NSDictionary,
              let status = reply["status"] as? Int32 else { throw ClientError.message("Invalid Keychain response.") }
        if status == errSecItemNotFound && request["write"] == nil { return nil }
        guard status == errSecSuccess else { throw ClientError.message("Mac Keychain error (\(status)).") }
        return reply["value"] as? Data
    }
    func read() throws -> SavedSession? {
        try access([:]).map { try JSONDecoder().decode(SavedSession.self, from: $0) }
    }
    func write(_ session: SavedSession) throws {
        _ = try access(["write": JSONEncoder().encode(session)])
    }
    func clear() throws { _ = try access(["clear": true]) }
}
#else
struct SessionVault {
    private let service = "io.github.yzard.momento.ios.session"

    func read() throws -> SavedSession? {
        var item: CFTypeRef?
        let status = SecItemCopyMatching([
            kSecClass: kSecClassGenericPassword, kSecAttrService: service,
            kSecReturnData: true, kSecMatchLimit: kSecMatchLimitOne
        ] as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data else { throw failure(status) }
        return try JSONDecoder().decode(SavedSession.self, from: data)
    }

    func write(_ session: SavedSession) throws {
        let data = try JSONEncoder().encode(session)
        let query = [kSecClass: kSecClassGenericPassword, kSecAttrService: service] as CFDictionary
        let status = SecItemUpdate(query, [kSecValueData: data] as CFDictionary)
        if status == errSecItemNotFound {
            let added = SecItemAdd([
                kSecClass: kSecClassGenericPassword, kSecAttrService: service,
                kSecValueData: data, kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
            ] as CFDictionary, nil)
            guard added == errSecSuccess else { throw failure(added) }
        } else if status != errSecSuccess { throw failure(status) }
    }

    func clear() throws {
        let status = SecItemDelete([kSecClass: kSecClassGenericPassword, kSecAttrService: service] as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw failure(status) }
    }

    private func failure(_ status: OSStatus) -> ClientError {
        .message("Secure storage failed (\(status)). Unlock your device and try again.")
    }
}
#endif
