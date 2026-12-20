// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "OzgurNetAPI",
    platforms: [
        .iOS(.v14), .macOS(.v12)
    ],
    products: [
        .library(name: "OzgurNetCore", targets: ["OzgurNetCore"]),
    ],
    targets: [
        .target(name: "OzgurNetCore"),
        .testTarget(name: "OzgurNetCoreTests", dependencies: ["OzgurNetCore"]),
    ]
)
