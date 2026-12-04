import SwiftUI
import UIKit
import AVFoundation

private let graphite = midnight
private let optical = glacial

@main struct OptovoxProbeApp: App {
    var body: some Scene { WindowGroup { RootView() } }
}

struct RootView: View {
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.scenePhase) private var phase
    @StateObject private var lab = OpticalLab()
    @State private var intro = true
    @State private var tab = 0
    var body: some View {
        Group {
            if intro && !reduced {
                PrismLaunch { withAnimation(.easeInOut(duration:0.38)) {intro=false} }.transition(.opacity)
            } else {
                TabView(selection:$tab) {
                    NavigationStack { LabView(lab:lab) }.tabItem { Label("Laboratory",systemImage:"lightbulb") }.tag(0)
                    NavigationStack { RecordsView(lab:lab) }.tabItem { Label("Records",systemImage:"list.bullet.rectangle") }.tag(1)
                    NavigationStack { AboutView() }.tabItem { Label("About",systemImage:"info.circle") }.tag(2)
                }
            }
        }
        .onChange(of:phase) { _, new in if new != .active { lab.stop("Application inactive") } }
        .onChange(of:tab) { _, _ in lab.stop("Left laboratory") }
        .onReceive(NotificationCenter.default.publisher(for:ProcessInfo.thermalStateDidChangeNotification)) { _ in lab.checkSafety() }
        .onReceive(Timer.publish(every:0.25,on:.main,in:.common).autoconnect()) { _ in lab.checkSafety() }
    }
}

struct LabView: View {
    @ObservedObject var lab: OpticalLab
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var note = ""
    var accent: Color { scheme == .dark ? optical : Color(red:0,green:101/255,blue:138/255) }
    var body: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:20) {
                InstrumentHero(frozen:reduced || lab.engaged || ProcessInfo.processInfo.isLowPowerModeEnabled)
                PrismPanel(title:"01 / LIVE STATE",subtitle:"Instrument status") {
                    Text(lab.status).font(.headline).accessibilityLabel("Light state: \(lab.status)")
                }
                Text("Steady torch only. Spatial control and projection are not established. Never aim at eyes; use a matte wall, stop if uncomfortable or warm.").font(.body)
                Toggle("I have prepared a safe setup",isOn:$lab.ack).disabled(lab.engaged)
                PrismPanel(title:"02 / LIGHT CONTROL",subtitle:"Steady illumination") {
                    Text("Requested torch level: \(Int(lab.level*100))%").font(.headline)
                    Slider(value:$lab.level,in:0.05...0.30,step:0.01).disabled(lab.engaged)
                    Text("Set before starting. Level is a request, not measured brightness.").font(.caption).foregroundStyle(.secondary)
                    HStack {
                        Button("Start steady light") { lab.start() }.buttonStyle(.borderedProminent).tint(accent).disabled(!lab.canStart)
                        Button("Stop light") { lab.stop("Manual stop") }.buttonStyle(.bordered).tint(.red)
                    }.controlSize(.large)
                    Text("15-second maximum · 30-second cooldown · no automatic restart").font(.caption)
                }
                PrismPanel(title:"03 / OBSERVATION",subtitle:"Research journal") {
                Stepper("Distance: \(lab.distance) cm",value:$lab.distance,in:5...50).disabled(lab.engaged)
                TextField("Describe observed pattern",text:$note,axis:.vertical).lineLimit(3...5).disabled(lab.engaged)
                Button("Save observation") { lab.save(note); note="" }.buttonStyle(.bordered).disabled(lab.engaged || note.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                }
                PrismPanel(title:"04 / DEVICE",subtitle:"Available capabilities") {
                Text(lab.capability).font(.footnote).textSelection(.enabled)
                Button("Refresh capabilities") { lab.refresh() }.disabled(lab.engaged)
                }
            }.padding(20)
        }.background(scheme == .dark ? midnight:Color(red:243.0/255,green:247.0/255,blue:252.0/255)).navigationTitle("Optovox")
        .onAppear { lab.refresh() }.onDisappear { lab.stop("Left laboratory") }
    }
}

struct RecordsView: View {
    @ObservedObject var lab: OpticalLab
    var body: some View {
        List {
            Section { Text("Local user observations, not calibrated measurements.").foregroundStyle(.secondary)
                if lab.records.isEmpty { ContentUnavailableView("No observations",systemImage:"waveform.path",description:Text("Save an observation in the laboratory to begin your research journal.")) }
            }
            ForEach(Array(lab.records.enumerated()),id:\.offset) { _, row in Text(row).textSelection(.enabled) }
            if !lab.records.isEmpty {
                ShareLink(item:lab.records.joined(separator:"\n\n")) { Label("Share observations",systemImage:"square.and.arrow.up") }
                Button("Delete all observations",role:.destructive) { lab.clear() }
            }
        }.navigationTitle("Records")
    }
}
struct AboutView: View {
    var body: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:16) {
                PrismMark().frame(width:160,height:160).frame(maxWidth:.infinity).padding(20).background(graphite,in:RoundedRectangle(cornerRadius:24))
                PrismWordmark()
                Text("Beyond the screen").font(.title.bold())
                Text("Optovox is an optical research platform. This laboratory controls only the documented steady torch. A capability report, screen graphic or observation is not proof of physical image projection.")
                Text("No account, networking, camera capture or personal content required. Observations are stored locally and shared only by you.")
            }.padding(20)
        }.navigationTitle("About")
    }
}
