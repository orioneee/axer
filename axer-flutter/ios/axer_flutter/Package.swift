// swift-tools-version: 5.9
import Foundation
import PackageDescription

// Inside the Axer repository the plugin uses the sources around it, otherwise the released package.
// Flutter builds a copy of the plugin, in the build folder of the app, so look in every folder above.
let repository = sequence(first: URL(fileURLWithPath: Context.packageDirectory).resolvingSymlinksInPath()) {
    $0.path == "/" ? nil : $0.deletingLastPathComponent()
}.first { FileManager.default.fileExists(atPath: $0.appendingPathComponent("axer-ios/swift").path) }
let axerPackage = repository?.lastPathComponent ?? "Axer"
let axer: Package.Dependency = repository.map { .package(path: $0.path) }
    // The version in pubspec.yaml.
    ?? .package(url: "https://github.com/orioneee/Axer", exact: "2.0.0-beta11")

// AXER_NO_OP=1 flutter build ipa
// Leaves Axer out of the app. A manifest can't tell a release build by itself.
let isNoOp = Context.environment["AXER_NO_OP"] == "1"

let package = Package(
    name: "axer_flutter",
    platforms: [.iOS("15.0")],
    products: [
        .library(name: "axer-flutter", targets: ["axer_flutter"])
    ],
    dependencies: [
        .package(name: "FlutterFramework", path: "../FlutterFramework"),
    ] + (isNoOp ? [] : [axer]),
    targets: [
        .target(
            name: "axer_flutter",
            dependencies: [
                .product(name: "FlutterFramework", package: "FlutterFramework"),
            ] + (isNoOp ? [] : [
                .product(name: "Axer", package: axerPackage),
                .product(name: "AxerCore", package: axerPackage),
            ]),
            swiftSettings: isNoOp ? [] : [.define("AXER_ENABLED", .when(configuration: .debug))]
        )
    ]
)
