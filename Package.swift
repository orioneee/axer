// swift-tools-version:5.9
import Foundation
import PackageDescription

// Placeholders: .github/workflows/publish-swift-package.yml fills both in, in the release tag only.
let coreURL = "https://github.com/orioneee/axer/releases/download/2.0.0-beta10/AxerCore.xcframework.zip"
let coreChecksum = "f8e718ebb0ab99ace8830d172420baa9d4066a06e3b6736ff5255f84f685c9c2"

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
        // For the Flutter plugin, which hands over what it captured in Dart. Not meant for apps.
        .library(name: "AxerCore", targets: ["AxerCore"]),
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
