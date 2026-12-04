# Native read-only capability probes

The minimal iPhone and Android apps display public API information and let the user share a report explicitly. They do not activate lights, request camera access, capture media, use networking or claim projection. The Android research probe uses standard native widgets to avoid a Compose dependency for a small diagnostic; the intended full product UI remains Jetpack Compose. iOS uses SwiftUI.

iPhone: CI compiles an arm64 device executable and packages an **unsigned** IPA for personal signing/testing. It cannot be installed as-is and is not a release. On macOS with Xcode, use the exact workflow build commands. Existing personal signing arrangements may be used only by the device owner; no credentials are requested or stored here.

Android: build with Gradle 8.13, AGP 8.13.2, Kotlin 2.3.10, JDK 17, compile SDK 35; the workflow checks the Gradle distribution checksum. The debug APK is a diagnostic, not a production build. On Android Studio, open the android project and build the debug variant.

On a real phone, open the probe, tap Refresh, and report the displayed values and actual device model/OS. No automatic telemetry. A reported flash, torch or brightness level does not prove independent spatial control. Physical observation and repeated calibrated measurements remain distinct experiments.
