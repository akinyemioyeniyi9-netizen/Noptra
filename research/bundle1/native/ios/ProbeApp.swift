import SwiftUI
import UIKit

@main
struct OptovoxProbeApp: App {
    var body: some Scene {
        WindowGroup { ProbeView() }
    }
}

struct ProbeView: View {
    @State private var report = "Tap Refresh to read documented hardware capabilities."
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Read-only research probe").font(.title2.bold())
                    Text("No light activation, no camera capture, no projection. Public API capability only.")
                        .foregroundStyle(.secondary)
                    Text(report)
                        .font(.body.monospaced())
                        .textSelection(.enabled)
                        .accessibilityLabel(report)
                    Button("Refresh capabilities", action: refresh)
                        .buttonStyle(.borderedProminent)
                    ShareLink(item: report) { Label("Share report", systemImage: "square.and.arrow.up") }
                        .buttonStyle(.bordered)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
            }
            .navigationTitle("Optovox")
            .onAppear(perform: refresh)
        }
    }
    private func refresh() {
        let info = UIDevice.current
        var lines = ["OS: iOS \(info.systemVersion)", "Device family: \(info.model)"]
        if let c = readTorchCapability() {
            lines += ["Camera type: \(c.deviceType)", "Torch present: \(c.hasTorch)",
                      "Torch available: \(c.torchAvailable)", "Torch on supported: \(c.supportsTorchOn)"]
        } else {
            lines += ["Rear wide-angle camera: unavailable"]
        }
        lines += ["Spatial controls: not established", "Optical feasibility: not tested"]
        report = lines.joined(separator: "\n")
    }
}
