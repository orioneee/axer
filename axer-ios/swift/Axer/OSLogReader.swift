#if AXER_ENABLED
import AxerCore
import Foundation
import OSLog

/// Copies what the app writes with `os.Logger` to the Logs tab. The system has no callback for new
/// entries, so the store is read every few seconds.
enum OSLogReader {
    private static let interval: UInt64 = 2_000_000_000

    static func start(subsystems: Set<String>) {
        Task.detached(priority: .utility) {
            guard let store = try? OSLogStore(scope: .currentProcessIdentifier) else { return }
            var last = Date()
            while !Task.isCancelled {
                // The position is approximate: entries up to `last` may come again.
                let entries = (try? store.getEntries(
                    at: store.position(date: last),
                    matching: NSPredicate(format: "subsystem IN %@", Array(subsystems))
                )) ?? AnySequence([])
                for case let entry as OSLogEntryLog in entries where entry.date > last {
                    last = entry.date
                    AxerBridge.shared.recordLog(
                        level: level(of: entry),
                        tag: entry.category,
                        message: entry.composedMessage,
                        timeMillis: Int64(entry.date.timeIntervalSince1970 * 1000)
                    )
                }
                try? await Task.sleep(nanoseconds: interval)
            }
        }
    }

    private static func level(of entry: OSLogEntryLog) -> Int32 {
        switch entry.level {
        case .debug: return 1
        case .error: return 4
        case .fault: return 5
        default: return 2
        }
    }
}
#endif
