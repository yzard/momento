import Foundation
import Security

@objc(MomentoVault) final class MomentoVault: NSObject {
    @objc func access(_ request: NSDictionary) -> NSDictionary {
        let service = request["service"] as! String
        let account = "current"
        var item: SecKeychainItem?
        var length: UInt32 = 0
        var bytes: UnsafeMutableRawPointer?
        var status = SecKeychainFindGenericPassword(nil, UInt32(service.utf8.count), service,
            UInt32(account.utf8.count), account, &length, &bytes, &item)
        defer { if let bytes { SecKeychainItemFreeContent(nil, bytes) } }
        if let payload = request["write"] as? Data, !payload.isEmpty {
            status = payload.withUnsafeBytes { raw in
                if status == errSecItemNotFound {
                    return SecKeychainAddGenericPassword(nil, UInt32(service.utf8.count), service,
                        UInt32(account.utf8.count), account, UInt32(raw.count), raw.baseAddress!, nil)
                }
                guard status == errSecSuccess, let item else { return status }
                return SecKeychainItemModifyAttributesAndData(item, nil, UInt32(raw.count), raw.baseAddress!)
            }
        } else if request["clear"] != nil, let item {
            status = SecKeychainItemDelete(item)
        } else if status == errSecSuccess, let bytes {
            return ["status": status, "value": Data(bytes: bytes, count: Int(length))]
        }
        return ["status": status]
    }
}
