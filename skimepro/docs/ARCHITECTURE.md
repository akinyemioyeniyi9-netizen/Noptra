# SkimePro architecture
Separate native app IDs: com.skime.pro on both platforms, display name SkimePro. No dependency on legacy research/ source. P1 exposes only a static Stage; functionality will arrive in its assigned vertical slice.

UI → feature state/intents → domain → data. iOS SwiftUI and structured concurrency; Android Compose and immutable StateFlow. Shared JSON policy fixtures define parity.

Module boundaries (Gradle libraries and Swift package skeletons, feature logic not yet implemented): core-design (tokens/components), core-domain (pure policy), core-data (storage/media), feature-stage, feature-library, feature-preview, feature-present, feature-outputs, feature-settings, render-3d, render-effects. P2 establishes the component gallery; P3 introduces persistence; P8 introduces OutputRouter. Do not expose future functionality as inert controls.

No accounts, cloud, telemetry, or camera/torch projection. Bluetooth control and sound only. £0 spending limit.
