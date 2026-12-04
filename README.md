# Skime

Skime — research and development of computational projection technology using existing smartphone hardware, computational photonics and intelligent optical engineering.

## What the app does today
A native iOS (SwiftUI) and Android (Jetpack Compose) presentation app that prepares content for an external screen, a pico projector, a phone-behind-a-lens setup or a plain wall:

- **Projection** (home): Screen, Lens and Plain wall modes, mirror, flip, keystone and margin correction, a test pattern, external-screen status with Cast / AirPlay entry points, Projector mode (max brightness, screen kept awake, immersive).
- **Presenting**: full-screen presentation with timer, blackout and pointer.
- **Library**: local photos, video, audio, documents (PDF, Office, OpenDocument, text) and YouTube links, in a persistent grouped queue with preview-first scheduling.
- **Settings**: playback defaults, equaliser, Projector mode, launch sound, and Advanced diagnostics (device checks).

## What it does not do
The phone cannot form an optical image by itself: the public torch interface gives only one brightness value. Skime never claims physical wall projection; "Start projection" unlocks after a successful preview and sends that item to the screen, pico projector or lens mode you chose. See `design/PROJECTOR_PRODUCT.md`.

## Layout
- `research/bundle1/native/ios`, `research/bundle1/native/android`: the two apps and their portable policy tests.
- `design/`: brand, tokens (`tokens.json`, generated Swift/Kotlin layout tokens), asset generators and checks.
- `research/bundle1/`: optical feasibility tools and tests (`python -m pytest research/bundle1`).
- `.github/workflows/`: CI (numerical tests, iOS build and simulator captures, Android build and emulator captures).

## Working agreements
Product Owner merges. CI must be green. Do not weaken tests or change the Android emulator GPU mode (`-gpu swangle`).
