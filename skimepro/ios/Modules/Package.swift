// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "SkimeProModules",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "CoreDesign", targets: ["CoreDesign"]),
        .library(name: "CoreDomain", targets: ["CoreDomain"]),
        .library(name: "CoreData", targets: ["CoreData"]),
        .library(name: "FeatureStage", targets: ["FeatureStage"]),
        .library(name: "FeatureLibrary", targets: ["FeatureLibrary"]),
        .library(name: "FeaturePreview", targets: ["FeaturePreview"]),
        .library(name: "FeaturePresent", targets: ["FeaturePresent"]),
        .library(name: "FeatureOutputs", targets: ["FeatureOutputs"]),
        .library(name: "FeatureSettings", targets: ["FeatureSettings"]),
        .library(name: "Render3D", targets: ["Render3D"]),
        .library(name: "RenderEffects", targets: ["RenderEffects"])
    ],
    targets: [
        .target(name: "CoreDesign"),
        .target(name: "CoreDomain"),
        .target(name: "CoreData"),
        .target(name: "FeatureStage"),
        .target(name: "FeatureLibrary"),
        .target(name: "FeaturePreview"),
        .target(name: "FeaturePresent"),
        .target(name: "FeatureOutputs"),
        .target(name: "FeatureSettings"),
        .target(name: "Render3D"),
        .target(name: "RenderEffects")
    ]
)
