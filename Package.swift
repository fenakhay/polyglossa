// swift-tools-version: 6.4
import PackageDescription

let package = Package(
    name: "Polyglossa",
    platforms: [.macOS(.v12), .iOS(.v15), .tvOS(.v15), .watchOS(.v9)],
    products: [.library(name: "Polyglossa", targets: ["Polyglossa"])],
    targets: [
        .target(name: "Polyglossa", path: "swift/Sources/Polyglossa", resources: [.copy("Resources/catalog.tsv")]),
        .testTarget(name: "PolyglossaTests", dependencies: ["Polyglossa"], path: "swift/Tests/PolyglossaTests"),
    ]
)
