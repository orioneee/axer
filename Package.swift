// swift-tools-version:5.9
import Foundation
import PackageDescription

// Placeholders: .github/workflows/publish-swift-package.yml fills both in, in the release tag only.
let coreURL = "https://github.com/orioneee/axer/releases/download/2.0.0-beta09/AxerCore.xcframework.zip"
let coreChecksum = "d330ce4eff860bd183ca1ecc5a6731c3e715fdfe0ff43320b6c423445de4cb76"

// A framework built in this checkout wins over the released one:
// ./gradlew :axer-ios:assembleAxerCoreReleaseXCFramework (or Debug, which links faster)
// Xcode caches the choice: after the first build here, use File > Packages > Reset Package Caches.
let localCore = ["release", "debug"]
    .map { "axer-ios/build/XCFrameworks/\($0)/AxerCore.xcframework" }
    .first { FileManager.default.fileExists(atPath: Context.packageDirectory + "/" + $0) }
let core: Target = localCore.map { .binaryTarget(name: "AxerCore", path: $0) }
    ?? .binaryTarget(name: "AxerCore", url: coreURL, checksum: coreChecksum)

let package = Package(
    name: "Axer",
    platforms: [.iOS(.v15)],
    products: [
        // Works in Debug builds. In Release every call is an empty function.
        .library(name: "Axer", targets: ["Axer"]),
        // The same API with nothing behind it and no AxerCore framework in the app.
        .library(name: "AxerNoOp", targets: ["AxerNoOp"]),
    ],
    targets: [
        core,
        .target(name: "AxerCrash", path: "axer-ios/swift/AxerCrash"),
        .target(
            name: "Axer",
            dependencies: ["AxerCore", "AxerCrash"],
            path: "axer-ios/swift/Axer",
            swiftSettings: [.define("AXER_ENABLED", .when(configuration: .debug))]
        ),
        .target(name: "AxerNoOp", path: "axer-ios/swift/AxerNoOp"),
        .testTarget(name: "AxerTests", dependencies: ["Axer"], path: "axer-ios/swift/AxerTests"),
    ]
)
