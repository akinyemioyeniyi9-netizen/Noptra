import SwiftUI
import ARKit
import SceneKit
import AVFoundation

// Projection Lab: the back camera senses the wall (distance, angle, brightness, focus) and the torch
// can be tested. Neither can put a picture on the wall: the camera only takes light in.
final class ProjectionLabModel:NSObject,ObservableObject,ARSessionDelegate {
    @Published private(set) var running=false
    @Published private(set) var note="Camera off"
    @Published private(set) var brightness:Double?
    @Published private(set) var sharpness:Double?
    @Published private(set) var distanceCM:Double?
    @Published private(set) var angle:Double?
    @Published private(set) var torchOn=false
    @Published var torchLevel=0.10
    @Published var flashAck=false
    @Published var burstRate=5.0
    @Published private(set) var bursting=false
    @Published private(set) var results:[String]=[]
    let session=ARSession()
    private var lastReading:TimeInterval=0
    private var trace:[Double]=[]
    private var recording=false
    private var torchTask:Task<Void,Never>?
    private var burstTask:Task<Void,Never>?
    override init(){super.init();session.delegate=self}
    var supported:Bool{ARWorldTrackingConfiguration.isSupported}

    @MainActor func start(){
        guard supported else{note="This phone does not support camera wall tracking.";return}
        switch AVCaptureDevice.authorizationStatus(for:.video){
        case .authorized:run()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for:.video){granted in Task{@MainActor in if granted{self.run()}else{self.note="Camera access was declined. Allow it in Settings to use the Lab."}}}
        default:note="Camera access is off. Allow it in Settings to use the Lab."
        }
    }
    @MainActor private func run(){
        let configuration=ARWorldTrackingConfiguration()
        configuration.planeDetection=[.vertical]
        session.run(configuration,options:[.resetTracking,.removeExistingAnchors])
        running=true;note="Point the back camera at the wall."
    }
    @MainActor func stop(){
        burstTask?.cancel();burstTask=nil;bursting=false;recording=false
        setTorch(false)
        session.pause()
        running=false;note="Camera off";distanceCM=nil;angle=nil
    }

    // Steady torch within the Device checks limits: at most 30% and 15 seconds.
    @MainActor func toggleTorch(){
        if torchOn{setTorch(false);return}
        guard LabPolicy.levelAllowed(torchLevel),setTorch(true,level:torchLevel) else{return}
        torchTask?.cancel()
        torchTask=Task{@MainActor in
            try? await Task.sleep(for:.seconds(LabPolicy.duration))
            if !Task.isCancelled{self.setTorch(false)}
        }
    }
    // One short flash, like a slide-change cue.
    @MainActor func cue(){
        guard !torchOn,!bursting,setTorch(true,level:torchLevel) else{return}
        Task{@MainActor in try? await Task.sleep(for:.milliseconds(150));self.setTorch(false)}
    }
    // Flashes at the chosen rate for two seconds and counts what the camera saw.
    @MainActor func burst(){
        guard running,flashAck,!bursting,ProjectionLabPolicy.rateAllowed(burstRate),LabPolicy.levelAllowed(torchLevel) else{return}
        torchTask?.cancel();setTorch(false)
        bursting=true;trace=[];recording=true
        let rate=burstRate,level=torchLevel
        burstTask=Task{@MainActor in
            let half=0.5/rate
            let started=Date()
            var on=false
            while !Task.isCancelled && Date().timeIntervalSince(started)<ProjectionLabPolicy.burstSeconds{
                on.toggle()
                if !self.setTorch(on,level:level){break}
                try? await Task.sleep(for:.seconds(half))
            }
            self.setTorch(false)
            try? await Task.sleep(for:.milliseconds(200))
            self.recording=false
            let seconds=Date().timeIntervalSince(started)
            let seen=ProjectionLabPolicy.flashes(self.trace)
            let observed=ProjectionLabPolicy.observedRate(flashes:seen,seconds:seconds)
            self.results.insert(String(format:"Asked %.0f flashes/s · camera saw %.1f/s (%d flashes in %.1f s)",rate,observed,seen,seconds),at:0)
            self.bursting=false
        }
    }
    @MainActor @discardableResult private func setTorch(_ on:Bool,level:Double=0.1)->Bool{
        guard let device=AVCaptureDevice.default(.builtInWideAngleCamera,for:.video,position:.back),device.hasTorch else{
            if on{note="This phone has no controllable torch."};torchOn=false;return false
        }
        do{
            try device.lockForConfiguration()
            defer{device.unlockForConfiguration()}
            if on{try device.setTorchModeOn(level:Float(level))}else if device.torchMode != .off{device.torchMode = .off}
            torchOn=on
            return true
        }catch{
            torchOn=false
            note="The torch is not available while the camera is tracking on this phone."
            return false
        }
    }

    func session(_ session:ARSession,didUpdate frame:ARFrame){
        let buffer=frame.capturedImage
        let now=frame.timestamp
        let (centre,grid)=Self.sample(buffer)
        if recording,let c=centre{trace.append(c)}
        guard now-lastReading>=0.25 else{return}
        lastReading=now
        var distance:Double?,wall:Double?
        let query=frame.raycastQuery(from:CGPoint(x:0.5,y:0.5),allowing:.estimatedPlane,alignment:.vertical)
        if let hit=session.raycast(query).first{
            let camera=frame.camera.transform.columns.3,point=hit.worldTransform.columns.3
            distance=Double(simd_distance(SIMD3(camera.x,camera.y,camera.z),SIMD3(point.x,point.y,point.z)))*100
            let normal=hit.worldTransform.columns.1,forward=frame.camera.transform.columns.2
            wall=ProjectionLabPolicy.angleDegrees(normalDot:Double(simd_dot(SIMD3(normal.x,normal.y,normal.z),SIMD3(forward.x,forward.y,forward.z))))
        }
        brightness=grid.flatMap{ProjectionLabPolicy.brightness($0.luma)}
        sharpness=grid.flatMap{ProjectionLabPolicy.sharpness($0.luma,width:$0.width,height:$0.height)}
        distanceCM=distance;angle=wall
    }
    func session(_ session:ARSession,didFailWithError error:Error){note="Camera tracking stopped: "+error.localizedDescription;running=false}
    func sessionWasInterrupted(_ session:ARSession){note="Camera paused."}

    // Reads a small luma grid and the centre brightness from the camera's Y plane.
    private static func sample(_ buffer:CVPixelBuffer)->(Double?,(luma:[UInt8],width:Int,height:Int)?){
        CVPixelBufferLockBaseAddress(buffer,.readOnly)
        defer{CVPixelBufferUnlockBaseAddress(buffer,.readOnly)}
        guard CVPixelBufferGetPlaneCount(buffer)>0,let base=CVPixelBufferGetBaseAddressOfPlane(buffer,0) else{return (nil,nil)}
        let width=CVPixelBufferGetWidthOfPlane(buffer,0),height=CVPixelBufferGetHeightOfPlane(buffer,0),row=CVPixelBufferGetBytesPerRowOfPlane(buffer,0)
        guard width>64,height>48 else{return (nil,nil)}
        let bytes=base.assumingMemoryBound(to:UInt8.self)
        let gw=64,gh=48
        var grid=[UInt8](repeating:0,count:gw*gh)
        // The grid covers the central half of the frame, where the image would land.
        for y in 0..<gh{for x in 0..<gw{
            let px=width/4+x*(width/2)/gw,py=height/4+y*(height/2)/gh
            grid[y*gw+x]=bytes[py*row+px]
        }}
        let centre=ProjectionLabPolicy.brightness(Array(grid[(gh/2-4)*gw..<(gh/2+4)*gw]))
        return (centre,(grid,gw,gh))
    }
}

private struct ARCameraView:UIViewRepresentable {
    let session:ARSession
    func makeUIView(context:Context)->ARSCNView{
        let view=ARSCNView(frame:.zero)
        view.session=session
        view.automaticallyUpdatesLighting=false
        return view
    }
    func updateUIView(_ view:ARSCNView,context:Context){}
}

struct ProjectionLabView:View {
    @ObservedObject var lab:OpticalLab
    @ObservedObject var library:StudioLibrary
    @StateObject private var model=ProjectionLabModel()
    @StateObject private var glow=GlowRunner()
    @State private var glowGap=2.0
    @State private var glowPicture=0
    @Environment(\.scenePhase) private var phase
    @State private var idea=""
    private func value(_ number:Double?,_ unit:String,_ format:String="%.0f")->String{number.map{String(format:format,$0)+unit} ?? "—"}
    var body:some View {
        ScrollView{
            VStack(alignment:.leading,spacing:14){
                Text("The back camera can only see. It measures your wall and tests the torch, but it can't put a picture on the wall.").font(.callout)
                PrismPanel(title:"01 / BACK CAMERA",subtitle:"Live view") {
                    if model.running{ARCameraView(session:model.session).aspectRatio(3/4,contentMode:.fit).clipShape(RoundedRectangle(cornerRadius:SkimeTokens.radiusControl)).accessibilityLabel("Live back camera view")}
                    Text(model.note).font(.subheadline).foregroundStyle(.secondary)
                    Button(model.running ? "Stop camera":"Start camera"){model.running ? model.stop():model.start()}.buttonStyle(.borderedProminent).frame(minHeight:44)
                }
                PrismPanel(title:"02 / WALL",subtitle:"Distance, angle, light and focus") {
                    Grid(alignment:.leading,horizontalSpacing:16,verticalSpacing:6){
                        GridRow{Text("Distance");Text(value(model.distanceCM," cm")).monospacedDigit()}
                        GridRow{Text("Angle to wall");Text(value(model.angle,"°")).monospacedDigit()}
                        GridRow{Text("Brightness");Text(value(model.brightness," / 100")).monospacedDigit()}
                        GridRow{Text("Sharpness");Text(value(model.sharpness," / 100")).monospacedDigit()}
                        GridRow{Text("Throw ratio for 14 in");Text(value(model.distanceCM.flatMap{ProjectionLabPolicy.throwRatio(distanceCM:$0)},"","%.2f")).monospacedDigit()}
                    }.font(.subheadline)
                    Text(WallCalibration.status(model.brightness)).font(.subheadline)
                    Button("Nudge picture to this wall"){library.updateProjection(WallCalibration.next(library.projection,measured:model.brightness))}
                        .buttonStyle(.bordered).frame(minHeight:44).disabled(model.brightness==nil)
                    Text("Angle 0° means square-on. Brightness and sharpness are camera readings, not calibrated measurements.").font(.caption).foregroundStyle(.secondary)
                }
                PrismPanel(title:"03 / TORCH",subtitle:"Steady light and cues") {
                    Text("Torch level: \(Int(model.torchLevel*100))%").font(.headline)
                    Slider(value:$model.torchLevel,in:0.05...0.30,step:0.01).disabled(model.torchOn || model.bursting).accessibilityLabel("Torch level")
                    HStack(spacing:8){
                        Button(model.torchOn ? "Torch off":"Torch on"){model.toggleTorch()}.buttonStyle(.bordered).frame(minHeight:44).disabled(model.bursting)
                        Button("Slide cue flash"){model.cue()}.buttonStyle(.bordered).frame(minHeight:44).disabled(model.torchOn || model.bursting)
                    }
                    Text("Never aim at eyes. Steady light turns off after 15 seconds.").font(.caption).foregroundStyle(.secondary)
                }
                PrismPanel(title:"04 / FLASH TEST",subtitle:"How fast can this torch blink?") {
                    Picker("Flashes per second",selection:$model.burstRate){ForEach(ProjectionLabPolicy.rates,id:\.self){Text("\(Int($0))").tag($0)}}.pickerStyle(.segmented).frame(minHeight:44)
                    Toggle("No one nearby is sensitive to flashing light, and the torch faces the wall",isOn:$model.flashAck).disabled(model.bursting)
                    Button(model.bursting ? "Flashing…":"Run 2-second flash test"){model.burst()}.buttonStyle(.borderedProminent).frame(minHeight:44).disabled(!model.running || !model.flashAck || model.bursting)
                    Text("Start the camera and point it at the torch spot on the wall. The camera counts up to about 30 flashes a second.").font(.caption).foregroundStyle(.secondary)
                    ForEach(model.results,id:\.self){Text($0).font(.footnote.monospacedDigit()).textSelection(.enabled)}
                }
                PrismPanel(title:"06 / CLOSE-RANGE GLOW",subtitle:"A real, very small projection") {
                    let zones=GlowPolicy.zones(gapCM:glowGap)
                    Text("Hold the screen facing a plain wall a few centimetres away, in a dim room. With no lens, each lit pixel spreads into a soft patch about \(String(format:"%.1f",GlowPolicy.spreadFactor)) times the distance wide. The wall shows a coarse, blurry picture of about \(zones.cols) × \(zones.rows) zones. It is a glow, not a sharp image.").font(.subheadline)
                    Picker("Distance from wall",selection:$glowGap){ForEach(GlowPolicy.gaps,id:\.self){Text("\(Int($0)) cm").tag($0)}}.pickerStyle(.segmented).frame(minHeight:44)
                    Picker("Picture",selection:$glowPicture){ForEach(0..<GlowPolicy.pictures.count,id:\.self){Text(GlowPolicy.pictures[$0].name).tag($0)}}.pickerStyle(.segmented).frame(minHeight:44)
                    Button("Show glow picture (10 s)"){model.stop();glow.startPicture(index:glowPicture,gap:glowGap)}.buttonStyle(.borderedProminent).frame(minHeight:44).disabled(model.running)
                    Button("Measure the glow with the front camera"){model.stop();glow.startGlow(gap:glowGap)}.buttonStyle(.bordered).frame(minHeight:44).disabled(model.running)
                    Text("A 6-second countdown lets you place the phone. The test takes about 15 seconds at full screen brightness, with no flashing. The front camera faces the wall and counts how well four screen zones can be told apart. At very close range it sees little wall, so treat the number as a trend. Stop the back camera first.").font(.caption).foregroundStyle(.secondary)
                    ForEach(glow.results,id:\.self){Text($0).font(.footnote).textSelection(.enabled)}
                }
                PrismPanel(title:"07 / MAGNIFIER EVENNESS",subtitle:"Even out a magnifier's dim edges") {
                    Text("With a household magnifier in front of the screen, the picture is dimmer at the edges. The front camera sees the patch on the wall, measures the edge against the centre, then the screen dims its centre to match. This evens the picture and costs some light.").font(.subheadline)
                    Button("Measure and correct (about 20 s)"){model.stop();glow.startEvenness()}.buttonStyle(.bordered).frame(minHeight:44).disabled(model.running)
                    Text("Set up Magnifier mode first, in a dark room. The result appears under the close-range glow results.").font(.caption).foregroundStyle(.secondary)
                }
                PrismPanel(title:"05 / YOUR IDEA",subtitle:"Try it and record what happened") {
                    TextField("What did you try and what did you see?",text:$idea,axis:.vertical).lineLimit(3...6).padding(10).background(.regularMaterial,in:RoundedRectangle(cornerRadius:SkimeTokens.radiusControl))
                    Button("Save with current readings"){
                        if let d=model.distanceCM{lab.distance=min(50,max(5,Int(d.rounded())))}
                        let readings="Lab readings: distance \(value(model.distanceCM," cm")), angle \(value(model.angle,"°")), brightness \(value(model.brightness,"")), sharpness \(value(model.sharpness,""))"
                        lab.save(idea+"\n"+readings+(model.results.first.map{"\n"+$0} ?? ""));idea=""
                    }.buttonStyle(.bordered).disabled(idea.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
                    Text("Saved notes appear in Device observations.").font(.caption).foregroundStyle(.secondary)
                }
            }.padding(16)
        }
        .fullScreenCover(isPresented:Binding(get:{glow.running},set:{if !$0{glow.cancel()}})){GlowRunView(runner:glow)}
        .onDisappear{model.stop();glow.cancel()}
        .onChange(of:phase){_,new in if new != .active{model.stop()}}
    }
}
