import SwiftUI
import AVKit

// Applies mirror, flip and keystone to presented content.
struct ProjectionTransform:ViewModifier {
    let settings:ProjectionSettings
    func body(content:Content)->some View {
        content
            .contrast(1+Double(settings.contrast)/100)
            .brightness(Double(settings.brightness)/100)
            .scaleEffect(x:settings.scaleX,y:settings.scaleY)
            .rotation3DEffect(.degrees(Double(settings.keystoneH)),axis:(x:0,y:1,z:0),perspective:0.35)
            .rotation3DEffect(.degrees(Double(settings.keystoneV)),axis:(x:1,y:0,z:0),perspective:0.35)
    }
}
extension View {
    func projectionTransform(_ settings:ProjectionSettings)->some View{modifier(ProjectionTransform(settings:settings))}
}

struct ProjectionCard:View {
    @ObservedObject var library:StudioLibrary
    @State private var adjust=false
    @State private var pattern=false
    @StateObject private var output=ExternalOutputMonitor()
    @Environment(\.dynamicTypeSize) private var textSize
    @ViewBuilder private var modePicker:some View{
        let binding=Binding<ProjectionMode>(get:{library.projection.mode},set:{library.updateProjection(library.projection.withMode($0))})
        if textSize.isAccessibilitySize{
            Picker("Projection mode",selection:binding){ForEach(ProjectionMode.allCases,id:\.self){Text($0.label).tag($0)}}.pickerStyle(.menu).frame(minHeight:44)
        }else{
            Picker("Projection mode",selection:binding){ForEach(ProjectionMode.allCases,id:\.self){Text($0.label).tag($0)}}.pickerStyle(.segmented).frame(minHeight:44)
        }
    }
    var body:some View {
        VStack(alignment:.leading,spacing:10){
            Text("Projection").font(.title3.weight(.semibold))
            modePicker
            Text(library.projection.mode.summary).font(.subheadline).foregroundStyle(.secondary)
            HStack(spacing:8){
                VStack(alignment:.leading,spacing:2){
                    Text(output.connected ? "External screen connected":"No external screen").font(.headline)
                    Text(output.connected ? "Full screen plays on the connected screen. Your phone becomes the remote.":"Connect over USB-C or HDMI, or use AirPlay.").font(.caption).foregroundStyle(.secondary)
                }
                Spacer(minLength:4)
                AirPlayPicker().frame(width:44,height:44).accessibilityLabel("Choose AirPlay screen")
            }
            HStack(spacing:8){
                Button("Adjust"){adjust=true}.buttonStyle(.bordered).frame(minHeight:44)
                Button("Test pattern"){pattern=true}.buttonStyle(.bordered).frame(minHeight:44)
            }
            Text("Skime prepares and corrects the image your screen shows. It does not make the phone's torch or camera project.").font(.caption).foregroundStyle(.secondary)
        }.padding(16).frame(maxWidth:.infinity,alignment:.leading).background(.thinMaterial,in:RoundedRectangle(cornerRadius:SkimeTokens.radiusCard))
        .sheet(isPresented:$adjust){ProjectionAdjustSheet(library:library)}
        .fullScreenCover(isPresented:$pattern){TestPatternView(settings:library.projection,close:{pattern=false})}
    }
}
struct ProjectionAdjustSheet:View {
    @ObservedObject var library:StudioLibrary
    @Environment(\.dismiss) private var dismiss
    var body:some View {
        let s=library.projection
        NavigationStack{
            Form{
                Toggle("Mirror horizontally",isOn:Binding(get:{s.mirror},set:{var n=s;n.mirror=$0;library.updateProjection(n)}))
                Toggle("Flip vertically",isOn:Binding(get:{s.flip},set:{var n=s;n.flip=$0;library.updateProjection(n)}))
                Section("Horizontal keystone: \(s.keystoneH)"){
                    Slider(value:Binding(get:{Double(s.keystoneH)},set:{var n=s;n.keystoneH=Int($0);library.updateProjection(n)}),in:-30...30,step:1).accessibilityLabel("Horizontal keystone")
                }
                Section("Vertical keystone: \(s.keystoneV)"){
                    Slider(value:Binding(get:{Double(s.keystoneV)},set:{var n=s;n.keystoneV=Int($0);library.updateProjection(n)}),in:-30...30,step:1).accessibilityLabel("Vertical keystone")
                }
                Section("Contrast: \(s.contrast)"){
                    Slider(value:Binding(get:{Double(s.contrast)},set:{var n=s;n.contrast=Int($0);library.updateProjection(n)}),in:-20...40,step:1).accessibilityLabel("Contrast")
                }
                Section(header:Text("Brightness: \(s.brightness)"),footer:Text("Lens and plain wall start with a lift because phone screens are dim at a distance.")){
                    Slider(value:Binding(get:{Double(s.brightness)},set:{var n=s;n.brightness=Int($0);library.updateProjection(n)}),in:-20...20,step:1).accessibilityLabel("Brightness")
                }
                Section("Detail sharpening (stills): \(s.sharpen)"){
                    Slider(value:Binding(get:{Double(s.sharpen)},set:{var n=s;n.sharpen=Int($0);library.updateProjection(n)}),in:0...100,step:1).accessibilityLabel("Detail sharpening")
                }
                Section(header:Text("Lens distortion (stills): \(s.lensWarp)"),footer:Text("Set it until the test pattern grid looks straight through your lens.")){
                    Slider(value:Binding(get:{Double(s.lensWarp)},set:{var n=s;n.lensWarp=Int($0);library.updateProjection(n)}),in:-30...30,step:1).accessibilityLabel("Lens distortion correction")
                }
                Section(header:Text("Edge evenness (stills): \(s.evenness)%"),footer:Text("100 leaves the picture as is. Lower it to the edge brightness the Projection Lab measured, to even out dim lens edges. It costs some light.")){
                    Slider(value:Binding(get:{Double(s.evenness)},set:{var n=s;n.evenness=Int($0);library.updateProjection(n)}),in:20...100,step:1).accessibilityLabel("Edge evenness")
                }
                Section("Margin: \(s.margin) pt"){
                    Slider(value:Binding(get:{Double(s.margin)},set:{var n=s;n.margin=Int($0);library.updateProjection(n)}),in:0...48,step:1).accessibilityLabel("Margin")
                }
                Button("Reset to \(s.mode.label) defaults"){library.updateProjection(s.withMode(s.mode))}
            }.navigationTitle("Adjust projection").navigationBarTitleDisplayMode(.inline)
            .toolbar{ToolbarItem(placement:.confirmationAction){Button("Done"){dismiss()}}}
        }.presentationDetents([.medium,.large])
    }
}
// A full-screen alignment pattern: use it to set distance, focus and keystone before presenting.
struct TestPatternView:View {
    let settings:ProjectionSettings
    var close:()->Void
    var body:some View {
        ZStack(alignment:.topTrailing){
            Color.black.ignoresSafeArea()
            ZStack{
                Canvas{context,size in
                    let w=size.width,h=size.height,steps=8
                    // Grid lines go through the same lens correction as stills, so they look straight through the lens.
                    func at(_ fx:CGFloat,_ fy:CGFloat)->CGPoint{
                        let d=LensWarp.displayed(Float(fx*2-1),Float(fy*2-1),settings.lensWarp)
                        return CGPoint(x:CGFloat((d.0+1)/2)*w,y:CGFloat((d.1+1)/2)*h)
                    }
                    for i in 0...steps{
                        let t=CGFloat(i)/CGFloat(steps)
                        let centre=i==steps/2
                        var v=Path(),hz=Path()
                        v.move(to:at(t,0));hz.move(to:at(0,t))
                        for j in 1...24{let a=CGFloat(j)/24;v.addLine(to:at(t,a));hz.addLine(to:at(a,t))}
                        context.stroke(v,with:.color(.white.opacity(centre ? 0.9:0.35)),lineWidth:centre ? 3:1.5)
                        context.stroke(hz,with:.color(.white.opacity(centre ? 0.9:0.35)),lineWidth:centre ? 3:1.5)
                    }
                    context.stroke(Path(CGRect(origin:.zero,size:size)),with:.color(.white),lineWidth:6)
                    let m:CGFloat=48
                    let corners:[(CGPoint,Color)]=[(.zero,glacial),(CGPoint(x:w-m,y:0),ember),(CGPoint(x:0,y:h-m),ember),(CGPoint(x:w-m,y:h-m),glacial)]
                    for (origin,color) in corners{context.fill(Path(CGRect(x:origin.x,y:origin.y,width:m,height:m)),with:.color(color))}
                    let r=min(w,h)*0.18
                    context.stroke(Path(ellipseIn:CGRect(x:w/2-r,y:h/2-r,width:2*r,height:2*r)),with:.color(.white),lineWidth:4)
                    var arrow=Path();arrow.move(to:CGPoint(x:w/2,y:h*0.12));arrow.addLine(to:CGPoint(x:w/2-24,y:h*0.12+44));arrow.addLine(to:CGPoint(x:w/2+24,y:h*0.12+44));arrow.closeSubpath()
                    context.fill(arrow,with:.color(.white))
                }
                VStack(spacing:4){
                    Text("SKIME TEST PATTERN").font(.headline).foregroundStyle(.white)
                    Text("Corners sharp and square: aligned").font(.caption).foregroundStyle(.white)
                }
            }.padding(CGFloat(settings.margin)).projectionTransform(settings)
            Button("Done",action:close).foregroundStyle(.white).frame(minWidth:44,minHeight:44).padding()
        }
        .statusBarHidden(true).persistentSystemOverlays(.hidden)
        .onAppear{UIApplication.shared.isIdleTimerDisabled=true}.onDisappear{UIApplication.shared.isIdleTimerDisabled=false}
    }
}

// Tracks connected external screens (wired video or AirPlay mirroring).
@MainActor final class ExternalOutputMonitor:ObservableObject {
    @Published private(set) var connected=false
    private var tokens:[NSObjectProtocol]=[]
    init(){
        refresh()
        let center=NotificationCenter.default
        for name in [UIScreen.didConnectNotification,UIScreen.didDisconnectNotification]{
            tokens.append(center.addObserver(forName:name,object:nil,queue:.main){[weak self] _ in Task{@MainActor in self?.refresh()}})
        }
    }
    private func refresh(){connected=UIScreen.screens.count>1}
}
// System AirPlay route picker.
struct AirPlayPicker:UIViewRepresentable {
    func makeUIView(context:Context)->AVRoutePickerView{
        let view=AVRoutePickerView()
        view.prioritizesVideoDevices=true
        view.tintColor=UIColor(glacial)
        return view
    }
    func updateUIView(_ view:AVRoutePickerView,context:Context){}
}

// Presenter state for one full-screen presentation: blackout, laser pointer and elapsed time.
@MainActor final class PresenterState:ObservableObject {
    @Published var blackout=false
    @Published var pointer=false
    @Published var pointerAt:CGPoint?
    // Pointer position on an external screen, 0...1 on each axis.
    @Published var remotePointer:CGPoint?
    @Published private(set) var startedAt=Date()
    func reset(){blackout=false;pointer=false;pointerAt=nil;remotePointer=nil;startedAt=Date()}
}
struct PresenterBar:View {
    @ObservedObject var state:PresenterState
    private var timer:some View{
        TimelineView(.periodic(from:state.startedAt,by:1)){context in
            Text(formatElapsed(context.date.timeIntervalSince(state.startedAt))).font(.headline.monospacedDigit()).accessibilityLabel("Elapsed presentation time")
        }
    }
    @ViewBuilder private var controls:some View{
        Toggle("Pointer",isOn:$state.pointer).toggleStyle(.button).frame(minHeight:44).onChange(of:state.pointer){_,_ in state.pointerAt=nil}
        Button("Blackout"){state.blackout=true}.buttonStyle(.bordered).frame(minHeight:44)
    }
    var body:some View {
        ViewThatFits(in:.horizontal){
            HStack(spacing:8){timer;Spacer();controls}
            VStack(alignment:.leading,spacing:4){timer;HStack(spacing:8){controls}}
        }.padding(.horizontal)
    }
}
// Blackout hides the content until tapped; pointer mode shows a glowing dot where the finger touches.
struct PresenterOverlay:View {
    @ObservedObject var state:PresenterState
    var body:some View {
        ZStack{
            if state.pointer && !state.blackout{
                Color.clear.contentShape(Rectangle())
                    .gesture(DragGesture(minimumDistance:0).onChanged{state.pointerAt=$0.location}.onEnded{_ in state.pointerAt=nil})
                if let at=state.pointerAt{
                    Circle().fill(RadialGradient(colors:[.red.opacity(0.95),.red.opacity(0.35),.clear],center:.center,startRadius:0,endRadius:28)).frame(width:56,height:56)
                        .overlay(Circle().fill(.white).frame(width:10,height:10)).position(at).allowsHitTesting(false)
                }
            }
            if state.blackout{
                Color.black.ignoresSafeArea().contentShape(Rectangle()).onTapGesture{state.blackout=false}
                    .accessibilityLabel("Blackout. Tap to resume.").accessibilityAddTraits(.isButton)
            }
        }
    }
}
