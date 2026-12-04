import SwiftUI
#if OPTOVOX_FILAMENT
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
    var body:some View {
        ZStack {
            if !ready || !enabled {PrismMark(elapsed:elapsed)}
            #if OPTOVOX_FILAMENT
            if enabled {FilamentPrism(elapsed:elapsed,tiltX:tiltX,tiltY:tiltY,ready:{ready=true})}
            #endif
        }.onChange(of:enabled){_,_ in ready=false}
        .accessibilityHidden(true).allowsHitTesting(false)
    }
}
