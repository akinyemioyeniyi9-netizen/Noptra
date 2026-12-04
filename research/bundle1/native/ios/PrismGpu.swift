import SwiftUI
#if SKIME_FILAMENT
private struct FilamentPrism: UIViewRepresentable {
    var elapsed:Double
    var tiltX:Double
    var tiltY:Double
    var ready:()->Void
    func makeUIView(context:Context)->PrismFilamentSurface {
        let view=PrismFilamentSurface(frame:.zero)
        view.onFirstFrame={DispatchQueue.main.async {ready()}}
        return view
    }
    func updateUIView(_ view:PrismFilamentSurface,context:Context) {
        view.setPose(elapsed:elapsed,tiltX:tiltX,tiltY:tiltY)
    }
    static func dismantleUIView(_ uiView:PrismFilamentSurface,coordinator:()) {
        uiView.onFirstFrame=nil
        uiView.stopRendering()
    }
}
#endif
struct PrismGpu:View {
    var elapsed:Double=2600
    var tiltX:Double=0
    var tiltY:Double=0
    var enabled=true
    @State private var ready=false
    private var gpuAvailable:Bool {
        #if targetEnvironment(simulator)
        return ProcessInfo.processInfo.arguments.contains("-skimeGPU")
        #else
        return true
        #endif
    }
    var body:some View {
        ZStack {
            if !ready || !enabled || !gpuAvailable {PrismMark(elapsed:elapsed,tiltX:tiltX,tiltY:tiltY)}
            #if SKIME_FILAMENT
            if enabled && gpuAvailable {FilamentPrism(elapsed:elapsed,tiltX:tiltX,tiltY:tiltY,ready:{ready=true})}
            #endif
        }.onChange(of:enabled){_,_ in ready=false}
        .accessibilityHidden(true).allowsHitTesting(false)
    }
}

#if SKIME_FILAMENT
private struct FilamentAudioScene:UIViewRepresentable {
    let scene:Int
    let angle:Double
    let energy:Double
    let lift:Double
    let spark:Double
    func makeUIView(context:Context)->PrismFilamentSurface{
        let view=PrismFilamentSurface(frame:.zero)
        view.audioSceneName="audio_scene_\(scene)"
        #if targetEnvironment(simulator)
        view.onFirstFrame={
            print("SKIME_GPU_FRAME scene=\(scene)")
            if PreviewRoute.fixture=="audio-\(scene)"{
                let url=FileManager.default.temporaryDirectory.appendingPathComponent("skime-gpu-frame-\(scene)")
                #if arch(x86_64)
                let backend="OpenGL ES"
                #else
                let backend="Metal"
                #endif
                try? Data(("rendered: "+backend).utf8).write(to:url,options:.atomic)
            }
        }
        #endif
        return view
    }
    func updateUIView(_ view:PrismFilamentSurface,context:Context){
        view.setAudioPose(angle:angle,energy:energy,lift:lift,spark:spark)
    }
    static func dismantleUIView(_ view:PrismFilamentSurface,coordinator:()){
        view.onFirstFrame=nil;view.stopRendering()
    }
}
#endif
struct AudioGpuScene:View{
    let scene:Int
    let angle:Double
    let energy:Double
    let lift:Double
    let spark:Double
    var body:some View{
        #if SKIME_FILAMENT
        #if targetEnvironment(simulator)
        if ProcessInfo.processInfo.arguments.contains("-skimeGPU"){
            FilamentAudioScene(scene:scene,angle:angle,energy:energy,lift:lift,spark:spark).id(scene).allowsHitTesting(false).accessibilityHidden(true)
        }
        #else
        FilamentAudioScene(scene:scene,angle:angle,energy:energy,lift:lift,spark:spark).id(scene).allowsHitTesting(false).accessibilityHidden(true)
        #endif
        #else
        EmptyView()
        #endif
    }
}
