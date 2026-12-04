import SwiftUI
import UIKit
import AVFoundation

private let graphite = midnight
private let optical = glacial

@main struct SkimeProbeApp: App {
    var body: some Scene { WindowGroup { RootView() } }
}

private enum PreviewRoute {
    static func markReady(_ route:String) {
        #if targetEnvironment(simulator)
        let marker = FileManager.default.temporaryDirectory.appendingPathComponent("skime-ui-ready")
        let pid = ProcessInfo.processInfo.processIdentifier
        try? Data("\(pid):\(route)".utf8).write(to:marker,options:.atomic)
        #endif
    }
    static var tab: Int? {
        #if targetEnvironment(simulator)
        if let n=ProcessInfo.processInfo.arguments.firstIndex(of:"-skimeTab"), n+1<ProcessInfo.processInfo.arguments.count, let v=Int(ProcessInfo.processInfo.arguments[n+1]), (0...2).contains(v) {return v}
        #endif
        return nil
    }
    static var frame: Double? {
        #if targetEnvironment(simulator)
        if let n=ProcessInfo.processInfo.arguments.firstIndex(of:"-skimeFrame"), n+1<ProcessInfo.processInfo.arguments.count, let v=Double(ProcessInfo.processInfo.arguments[n+1]), v.isFinite {return min(2600,max(0,v))}
        #endif
        return nil
    }
}
struct RootView: View {
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.scenePhase) private var phase
    @StateObject private var lab = OpticalLab()
    @StateObject private var library = StudioLibrary()
    @State private var checks = false
    @State private var notes = false
    @Environment(\.colorScheme) private var scheme
    @AppStorage("skime.launchSoundEnabled") private var launchSoundEnabled = false
    @State private var launchPlayer: AVAudioPlayer?
    @State private var soundAttempted = false
    @State private var intro = PreviewRoute.tab == nil
    @State private var tab = PreviewRoute.tab ?? 0
    var body: some View {
        Group {
            if intro && !reduced && !ProcessInfo.processInfo.isLowPowerModeEnabled {
                PrismLaunch(fixedFrame:PreviewRoute.frame) { stopLaunchSound(); withAnimation(.easeInOut(duration:0.38)) {intro=false} }.transition(.opacity)
                    .onAppear { startLaunchSound() }.task { try? await Task.sleep(for:.seconds(2)); if !Task.isCancelled { PreviewRoute.markReady("launch") } }
                    .onDisappear { stopLaunchSound() }
            } else {
                VStack(spacing:0) {
                    HStack {
                        if tab==2 && (checks || notes) {Button {lab.stop("Left device checks");checks=false;notes=false} label:{Image(systemName:"chevron.left").frame(width:44,height:44)}}
                        Text(tab==0 ? "Skime" : tab==1 ? "Library" : checks ? "Device checks" : notes ? "Observations" : "Settings").font(.title2.bold())
                        Spacer()
                    }.padding(.horizontal,18).padding(.vertical,10).background(scheme == .dark ? midnight : Color.white)
                    Divider()
                    Group {
                        if tab==0 {ProjectorScreen(library:library).task {try? await Task.sleep(for:.seconds(2));if !Task.isCancelled {PreviewRoute.markReady("tab-0")}}}
                        else if tab==1 {StudioLibraryScreen(library:library,open:{tab=0}).task {try? await Task.sleep(for:.seconds(2));if !Task.isCancelled {PreviewRoute.markReady("tab-1")}}}
                        else if checks {LabView(lab:lab)}
                        else if notes {RecordsView(lab:lab)}
                        else {AboutView(library:library,openChecks:{checks=true},openNotes:{notes=true}).task {try? await Task.sleep(for:.seconds(2));if !Task.isCancelled {PreviewRoute.markReady("tab-2")}}}
                    }.frame(maxWidth:.infinity,maxHeight:.infinity)
                    if lab.engaged {
                        Button {lab.stop("Manual stop")} label:{Label("STOP LIGHT",systemImage:"stop.fill").font(.headline).frame(maxWidth:.infinity,minHeight:48)}.buttonStyle(.borderedProminent).tint(.red).padding(8)
                    }
                    Divider()
                    HStack(spacing:0) {
                        ForEach(0..<3){n in
                            Button {
                                if tab != n {lab.stop("Left device checks")}
                                checks=false;notes=false;tab=n
                            } label:{
                                VStack(spacing:4){
                                    Image(systemName:["play.rectangle","photo.on.rectangle","gearshape"][n]).font(.title3)
                                    Text(["Projector","Library","Settings"][n]).font(.caption).lineLimit(1).minimumScaleFactor(0.5).padding(.horizontal,4)
                                }.frame(maxWidth:.infinity,minHeight:52).foregroundStyle(tab==n ? (scheme == .dark ? glacial : Color(red:0,green:0.39,blue:0.54)) : Color.primary)
                            }.buttonStyle(.plain).accessibilityAddTraits(tab==n ? .isSelected : [])
                        }
                    }.padding(.horizontal,8).padding(.vertical,6).background(scheme == .dark ? midnight : Color.white)
                }.background(scheme == .dark ? midnight : Color(red:243.0/255,green:247.0/255,blue:252.0/255))

            }
        }
        .onChange(of:phase) { _, new in if new != .active { stopLaunchSound(); lab.stop("Application inactive") } }
        .onChange(of:reduced) { _, value in if value { stopLaunchSound() } }
        .onChange(of:tab) { _, _ in lab.stop("Left laboratory") }
        .onReceive(NotificationCenter.default.publisher(for:ProcessInfo.thermalStateDidChangeNotification)) { _ in lab.checkSafety() }
        .onReceive(Timer.publish(every:0.25,on:.main,in:.common).autoconnect()) { _ in lab.checkSafety() }
    }
    private func startLaunchSound() {
        guard !soundAttempted else { return }
        soundAttempted = true
        guard launchSoundEnabled, !reduced, PreviewRoute.frame == nil, PreviewRoute.tab == nil,
              !UIAccessibility.isVoiceOverRunning, !ProcessInfo.processInfo.isLowPowerModeEnabled,
              !AVAudioSession.sharedInstance().isOtherAudioPlaying,
              let url = Bundle.main.url(forResource:"launch_signature",withExtension:"mp3") else { return }
        do {
            try AVAudioSession.sharedInstance().setCategory(.ambient, mode:.default)
            let player = try AVAudioPlayer(contentsOf:url)
            player.volume = 0.65
            launchPlayer = player
            player.play()
        } catch { launchPlayer = nil }
    }
    private func stopLaunchSound() { launchPlayer?.stop(); launchPlayer = nil }
}

struct LabView: View {
    @ObservedObject var lab: OpticalLab
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.scenePhase) private var scenePhase
    @State private var note = ""
    @State private var entered = false
    var accent: Color { scheme == .dark ? optical : Color(red:0,green:101/255,blue:138/255) }
    var body: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:14) {
                Text("Device checks do not project media.").font(.callout)
                PrismPanel(title:"01 / LIVE STATE",subtitle:"Instrument status") {
                    Text(lab.status).font(.headline).accessibilityLabel("Light state: \(lab.status)")
                }
                PrismPanel(title:"SAFETY / PREPARE",subtitle:"Safe setup") {
                    Label("Steady torch only. Spatial control and projection are not established. Never aim at eyes; use a matte wall, stop if uncomfortable or warm.",systemImage:"exclamationmark.shield").font(.body)
                    Toggle("I have prepared a safe setup",isOn:$lab.ack).disabled(lab.engaged)
                }
                PrismPanel(title:"02 / LIGHT CONTROL",subtitle:"Steady illumination") {
                    Text("Requested torch level: \(Int(lab.level*100))%").font(.headline)
                    Slider(value:$lab.level,in:0.05...0.30,step:0.01).disabled(lab.engaged)
                    Text("Set before starting. Level is a request, not measured brightness.").font(.caption).foregroundStyle(.secondary)
                    VStack(spacing:10) {
                        Button("Start steady light") { lab.start() }.buttonStyle(.borderedProminent).tint(accent).disabled(!lab.canStart)
                            .frame(maxWidth:.infinity,minHeight:44)
                        Button("Stop light") { lab.stop("Manual stop") }.buttonStyle(.bordered).tint(.red).frame(maxWidth:.infinity,minHeight:44)
                    }.controlSize(.large)
                    Text("15-second maximum · 30-second cooldown · no automatic restart").font(.caption)
                }
                PrismPanel(title:"03 / OBSERVATION",subtitle:"Observations") {
                Stepper("Distance: \(lab.distance) cm",value:$lab.distance,in:5...50).disabled(lab.engaged)
                TextField("Describe observed pattern",text:$note,prompt:Text("Enter a note").foregroundStyle(.secondary),axis:.vertical).lineLimit(3...5).padding(10).background(.regularMaterial,in:RoundedRectangle(cornerRadius:10)).disabled(lab.engaged)
                Button("Save observation") { lab.save(note); note="" }.buttonStyle(.bordered).disabled(lab.engaged || note.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                }
                PrismPanel(title:"04 / DEVICE",subtitle:"Available capabilities") {
                Text(lab.capability).font(.footnote).textSelection(.enabled)
                Button("Refresh capabilities") { lab.refresh() }.disabled(lab.engaged)
                }
            }.padding(16)
        }.background(scheme == .dark ? midnight:Color(red:243.0/255,green:247.0/255,blue:252.0/255)).navigationTitle("Skime")
        .onAppear { lab.refresh(); if reduced || ProcessInfo.processInfo.isLowPowerModeEnabled {entered=true} else { withAnimation(.easeOut(duration:0.38)) {entered=true} } }.onDisappear { lab.stop("Left laboratory"); entered=false }
    }
}

struct RecordsView: View {
    @ObservedObject var lab: OpticalLab
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var entered=false
    var body: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:18) {
                ZStack {
                    midnight
                    OpticalDepth(frozen:reduced || lab.engaged || ProcessInfo.processInfo.isLowPowerModeEnabled)
                    VStack(alignment:.leading,spacing:12) {
                        Text("SKIME / NOTES").font(.caption.weight(.semibold)).tracking(2).foregroundStyle(glacial)
                        Image(systemName:"waveform.path").font(.system(size:42,weight:.light)).foregroundStyle(glacial).accessibilityHidden(true)
                        Text("Device observations").font(.largeTitle.bold()).foregroundStyle(.white)
                        Text("\(lab.records.count) local observations").foregroundStyle(.white.opacity(0.85))
                    }.frame(maxWidth:.infinity,alignment:.leading).padding(24)
                }.clipShape(RoundedRectangle(cornerRadius:26)).opacity(entered || reduced ? 1 : 0.78).scaleEffect(entered || reduced ? 1 : 0.97)
                PrismPanel(title:"LOCAL RECORDS",subtitle:"Observation archive") {
                    Text("Local user observations, not calibrated measurements.").foregroundStyle(.secondary)
                    if lab.records.isEmpty { ContentUnavailableView("No observations",systemImage:"waveform.path",description:Text("Save an observation in the device checks to begin your observations.")) }
                    else {
                        ShareLink(item:lab.records.joined(separator:"\n\n")) { Label("Share observations",systemImage:"square.and.arrow.up") }.buttonStyle(.bordered)
                        Button("Delete all observations",role:.destructive) { lab.clear() }.buttonStyle(.bordered)
                    }
                }
                ForEach(Array(lab.records.enumerated()),id:\.offset) { n,row in
                    PrismPanel(title:"RECORD \(lab.records.count-n)",subtitle:"User observation") { Text(row).textSelection(.enabled) }
                }
            }.padding(20)
        }.background(scheme == .dark ? midnight:Color(red:243.0/255,green:247.0/255,blue:252.0/255)).navigationTitle("Records")
            .onAppear { if reduced {entered=true} else {withAnimation(.easeOut(duration:0.38)){entered=true}} }.onDisappear{entered=false}
    }
}
struct AboutView: View {
    @ObservedObject var library:StudioLibrary
    var openChecks:()->Void
    var openNotes:()->Void
    @AppStorage("skime.launchSoundEnabled") private var launchSoundEnabled = false
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduced
    var body: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:18) {
                PrismPanel(title:"PLAYBACK",subtitle:"Playback preferences") {GlobalPlaybackSettings(library:library)}
                PrismPanel(title:"IDENTITY",subtitle:"Beyond the screen") {
                    PrismWordmark()
                    Text("Inspired by the Scots word skime, a gleam or flash of light. Six prismatic blades converge around an open aperture.")
                }
                PrismPanel(title:"OUTPUT",subtitle:"Device capability") {
                    Text("On-device media preview is available. Physical image projection is not established on this phone.")
                    DisclosureGroup("Advanced diagnostics") {
                        Button("Device checks",action:openChecks).buttonStyle(.bordered)
                        Button("Device observations",action:openNotes).buttonStyle(.bordered)
                    }
                }
                PrismPanel(title:"EXPERIENCE",subtitle:"Launch sound") {
                    Toggle("Signature launch sound",isOn:$launchSoundEnabled)
                    Text("Optional stereo sound on the next launch. Respects silent mode and reduced motion.").font(.caption).foregroundStyle(.secondary)
                }
                PrismPanel(title:"LOCAL BY DESIGN",subtitle:"Privacy") {
                    Text("Media is stored locally. YouTube opens in an external player only when requested. No account required.")
                }
            }.padding(20)
        }.background(scheme == .dark ? midnight:Color(red:243.0/255,green:247.0/255,blue:252.0/255)).navigationTitle("About")
    }
}
