import SwiftUI
import UIKit
import AVFoundation

private let graphite = Color(red: 16/255, green: 24/255, blue: 38/255)
private let optical = Color(red: 120/255, green: 217/255, blue: 1)

struct LightPath: View {
    var body: some View {
        Canvas { c, s in
            let k = min(s.width,s.height)/100
            let ox = (s.width-100*k)/2, oy = (s.height-100*k)/2
            func pt(_ x: CGFloat,_ y: CGFloat)->CGPoint { CGPoint(x:ox+x*k,y:oy+y*k) }
            var rays=Path()
            for y: CGFloat in [25,50,75] { rays.move(to:pt(20,50)); rays.addLine(to:pt(72,y)) }
            rays.addRect(CGRect(x:ox+72*k,y:oy+18*k,width:19*k,height:64*k))
            c.stroke(rays,with:.color(optical),style:StrokeStyle(lineWidth:3*k,lineCap:.round,lineJoin:.round))
            c.fill(Path(ellipseIn:CGRect(x:ox+13*k,y:oy+43*k,width:14*k,height:14*k)),with:.color(.white))
        }.accessibilityHidden(true)
    }
}

@main struct OptovoxProbeApp: App {
    var body: some Scene { WindowGroup { RootView() } }
}

struct RootView: View {
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.scenePhase) private var phase
    @StateObject private var lab = OpticalLab()
    @State private var intro = true
    @State private var reveal = false
    @State private var tab = 0
    var body: some View {
        Group {
            if intro && !reduced {
                ZStack {
                    graphite.ignoresSafeArea()
                    VStack(spacing: 18) {
                        LightPath().frame(width:180,height:180).scaleEffect(reveal ? 1 : 0.94)
                        Text("Optovox").font(.system(.largeTitle,design:.rounded,weight:.bold)).foregroundStyle(.white)
                        Text("Beyond the screen").foregroundStyle(optical)
                        Button("Skip") { intro = false }.foregroundStyle(.white).padding(16)
                    }.opacity(reveal ? 1 : 0.65)
                }.task {
                    withAnimation(.easeOut(duration:0.7)) { reveal = true }
                    try? await Task.sleep(for:.milliseconds(1200))
                    if !Task.isCancelled { intro = false }
                }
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
    @State private var note = ""
    var accent: Color { scheme == .dark ? optical : Color(red:0,green:101/255,blue:138/255) }
    var body: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:20) {
                HStack(spacing:16) {
                    LightPath().frame(width:84,height:84)
                    VStack(alignment:.leading) {
                        Text("Optical laboratory").font(.title2.bold())
                        Text("Hardware research").font(.subheadline).foregroundStyle(.secondary)
                    }
                }.padding(16).frame(maxWidth:.infinity,alignment:.leading).foregroundStyle(.white).background(graphite,in:RoundedRectangle(cornerRadius:20))
                Text(lab.status).font(.headline).accessibilityLabel("Light state: \(lab.status)")
                Text("Steady torch only. Spatial control and projection are not established. Never aim at eyes; use a matte wall, stop if uncomfortable or warm.").font(.body)
                Toggle("I have prepared a safe setup",isOn:$lab.ack).disabled(lab.engaged)
                VStack(alignment:.leading,spacing:12) {
                    Text("Requested torch level: \(Int(lab.level*100))%").font(.headline)
                    Slider(value:$lab.level,in:0.05...0.30,step:0.01).disabled(lab.engaged)
                    Text("Set before starting. Level is a request, not measured brightness.").font(.caption).foregroundStyle(.secondary)
                    HStack {
                        Button("Start steady light") { lab.start() }.buttonStyle(.borderedProminent).tint(accent).disabled(!lab.canStart)
                        Button("Stop light") { lab.stop("Manual stop") }.buttonStyle(.bordered).tint(.red)
                    }.controlSize(.large)
                    Text("15-second maximum · 30-second cooldown · no automatic restart").font(.caption)
                }.padding(16).background(.thinMaterial,in:RoundedRectangle(cornerRadius:20))
                Text("Observation").font(.title2.bold())
                Stepper("Distance: \(lab.distance) cm",value:$lab.distance,in:5...50).disabled(lab.engaged)
                TextField("Describe observed pattern",text:$note,axis:.vertical).lineLimit(3...5).disabled(lab.engaged)
                Button("Save observation") { lab.save(note); note="" }.buttonStyle(.bordered).disabled(lab.engaged || note.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                Text(lab.capability).font(.footnote).textSelection(.enabled)
                Button("Refresh capabilities") { lab.refresh() }.disabled(lab.engaged)
            }.padding(20)
        }.navigationTitle("Optovox")
        .onAppear { lab.refresh() }.onDisappear { lab.stop("Left laboratory") }
    }
}

struct RecordsView: View {
    @ObservedObject var lab: OpticalLab
    var body: some View {
        List {
            Text("Local user observations, not calibrated measurements.").foregroundStyle(.secondary)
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
                LightPath().frame(width:120,height:120).background(graphite,in:RoundedRectangle(cornerRadius:20))
                Text("Beyond the screen").font(.title.bold())
                Text("Optovox is an optical research platform. This laboratory controls only the documented steady torch. A capability report, screen graphic or observation is not proof of physical image projection.")
                Text("No account, networking, camera capture or personal content required. Observations are stored locally and shared only by you.")
            }.padding(20)
        }.navigationTitle("About")
    }
}
