# Stack — P1 candidate, 5 December 2026
Native SwiftUI (iOS 17+), Jetpack Compose (Android API 26+), separate com.skime.pro IDs.
- AGP 9.4.0 and Gradle 9.6.1: inherited Skime build baseline; official AGP compatibility https://developer.android.com/build/releases/about-agp and https://docs.gradle.org/9.6.1/release-notes.html.
- Kotlin 2.4.21 inherited from Skime; official 2.5.0 published 2 December 2026 (https://kotlinlang.org/docs/releases.html). Deliberately retain proven baseline pending CI; do not combine an untested compiler migration with foundations.
- Compose BOM 2026.11.01 (https://developer.android.com/develop/ui/compose/bom), Activity Compose 1.13.0 (https://developer.android.com/jetpack/androidx/versions/stable-channel).
- XcodeGen 2.46.0 (https://github.com/yonaskolb/XcodeGen/releases); Xcode runner version to be recorded by CI. JDK 17.
- JUnit 4.13.2; XCTest platform included.
Later dependencies (Filament, Media3, storage, networking, screenshots, lint and security tooling) remain unselected for implementation; complete release-note and licence audit for all tools required by doc 06 before P1 acceptance. No paid tools.

CI correction: Compose 1.13.0 AAR metadata requires compileSdk 37.1; use release(37) with minorApiLevel=1 per https://developer.android.com/build. TargetSdk 35/minSdk 26 retained.
