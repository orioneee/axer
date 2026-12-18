#if AXER_ENABLED
import AxerCore
import AxerCrash
import Foundation

/// A dying process can't use the database, so a crash goes to a file that the next launch imports.
///
/// The file: `key=value` lines, an empty line, the message, `--stack--`, the stack.
enum CrashReporter {
    struct Report: Equatable {
        var session: String
        var name: String
        var timeMillis: Int64
        var message: String
        var stack: [String]
    }

    private static let stackMarker = "--stack--"
    private static let reportURL = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
        .appendingPathComponent("axer-crash.txt")
    private static var previousHandler: (@convention(c) (NSException) -> Void)?

    private static var nowMillis: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    static func install() {
        importReport()
        axer_crash_install(reportURL.path, "session=\(AxerBridge.shared.sessionId)")
        previousHandler = NSGetUncaughtExceptionHandler()
        NSSetUncaughtExceptionHandler { exception in
            CrashReporter.write(exception)
            CrashReporter.previousHandler?(exception)
        }
    }

    private static func write(_ exception: NSException) {
        let report = """
        session=\(AxerBridge.shared.sessionId)
        name=\(exception.name.rawValue)
        time=\(nowMillis)

        \(exception.reason ?? "")
        \(stackMarker)
        \(exception.callStackSymbols.joined(separator: "\n"))
        """
        try? report.write(to: reportURL, atomically: true, encoding: .utf8)
        axer_crash_mark_reported()
    }

    private static func importReport() {
        guard let data = try? Data(contentsOf: reportURL) else { return }
        try? FileManager.default.removeItem(at: reportURL)
        guard let report = parse(String(decoding: data, as: UTF8.self)) else { return }
        AxerBridge.shared.recordCrash(
            name: report.name,
            message: report.message,
            stackTrace: report.stack.map(StackTrace.demangle).joined(separator: "\n"),
            timeMillis: report.timeMillis,
            sessionId: report.session
        )
    }

    static func parse(_ text: String) -> Report? {
        guard let headerEnd = text.range(of: "\n\n") else { return nil }
        var fields: [String: String] = [:]
        for line in text[..<headerEnd.lowerBound].split(separator: "\n") {
            let parts = line.split(separator: "=", maxSplits: 1)
            if parts.count == 2 { fields[String(parts[0])] = String(parts[1]) }
        }
        guard let session = fields["session"], let name = fields["name"] else { return nil }
        let rest = text[headerEnd.upperBound...].components(separatedBy: stackMarker)
        let message = rest[0].trimmingCharacters(in: .whitespacesAndNewlines)
        return Report(
            session: session,
            name: name,
            timeMillis: fields["time"].flatMap(Int64.init) ?? nowMillis,
            message: message.isEmpty ? "The app was terminated by \(name)" : message,
            stack: rest.dropFirst().joined().split(separator: "\n").map(String.init)
        )
    }
}
#endif
