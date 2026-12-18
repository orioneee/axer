import Axer
import OSLog
import SwiftUI

@main
struct SwiftSampleApp: App {
    init() {
        Axer.start(.init {
            $0.redactedHeaders = ["Authorization"]
            $0.osLogSubsystems = [Samples.subsystem]
        })
        Axer.registerDatabase(at: Samples.databaseURL)
        Axer.startServer()
        Axer.startMCPServer()
    }

    var body: some Scene {
        WindowGroup {
            ContentWithAxerFab { ContentView() }
        }
    }
}

struct ContentView: View {
    @State private var isShowingSheet = false

    var body: some View {
        NavigationView {
            List {
                Section {
                    Button("Open Axer") { Axer.open() }
                    Button("Open Axer over a sheet") { isShowingSheet = true }
                    NavigationLink("Axer as a SwiftUI view") { AxerView().ignoresSafeArea(edges: .bottom) }
                }
                Section("Network") {
                    Button("GET") { Task { await Samples.get() } }
                    Button("POST JSON") { Task { await Samples.post() } }
                    Button("Redirect") { Task { await Samples.redirect() } }
                    Button("Image") { Task { await Samples.image() } }
                    Button("Failure") { Task { await Samples.failure() } }
                    Button("WebSocket") { Task { await Samples.webSocket() } }
                }
                Section("Everything else") {
                    Button("Logs") { Samples.logs() }
                    Button("Handled error") { Samples.handledError() }
                    Button("UserDefaults") { Samples.userDefaults() }
                    Button("Insert into SQLite") { Samples.insertRow() }
                }
                Section("Crashes (shown on the next launch)") {
                    Button("fatalError") { Samples.crash() }
                    Button("NSException") { Samples.raise() }
                }
            }
            .navigationTitle("Swift sample")
        }
        .navigationViewStyle(.stack)
        .sheet(isPresented: $isShowingSheet) {
            Button("Open Axer") { Axer.open() }
        }
    }
}
