import SwiftUI
import UIKit
import Combine

let midnight=Color(red:7.0/255,green:13.0/255,blue:25.0/255)
let glacial=Color(red:117.0/255,green:223.0/255,blue:1)
let ember=Color(red:1,green:197.0/255,blue:125.0/255)
let prismBlades:[[CGPoint]] = [
    [CGPoint(x:50,y:7),CGPoint(x:82,y:25),CGPoint(x:69,y:42),CGPoint(x:50,y:30),CGPoint(x:50,y:19)],
    [CGPoint(x:87.239,y:28.5),CGPoint(x:87.651,y:65.213),CGPoint(x:66.428,y:62.454),CGPoint(x:67.321,y:40),CGPoint(x:76.847,y:34.5)],
    [CGPoint(x:87.239,y:71.5),CGPoint(x:55.651,y:90.213),CGPoint(x:47.428,y:70.454),CGPoint(x:67.321,y:60),CGPoint(x:76.847,y:65.5)],
    [CGPoint(x:50,y:93),CGPoint(x:18,y:75),CGPoint(x:31,y:58),CGPoint(x:50,y:70),CGPoint(x:50,y:81)],
    [CGPoint(x:12.761,y:71.5),CGPoint(x:12.349,y:34.787),CGPoint(x:33.572,y:37.546),CGPoint(x:32.679,y:60),CGPoint(x:23.153,y:65.5)],
    [CGPoint(x:12.761,y:28.5),CGPoint(x:44.349,y:9.787),CGPoint(x:52.572,y:29.546),CGPoint(x:32.679,y:40),CGPoint(x:23.153,y:34.5)]
]
private let bladeTints:[Color]=[Color(red:226.0/255,green:250.0/255,blue:255.0/255),Color(red:117.0/255,green:223.0/255,blue:255.0/255),Color(red:68.0/255,green:156.0/255,blue:207.0/255),Color(red:255.0/255,green:189.0/255,blue:115.0/255),Color(red:255.0/255,green:225.0/255,blue:178.0/255),Color(red:169.0/255,green:238.0/255,blue:255.0/255)]

private func polyVertices(_ poly:[CGPoint],scale:CGFloat,angle:CGFloat,project:(CGFloat,CGFloat)->CGPoint)->[CGPoint] {
    poly.map { p in
        let x=(p.x-50)*scale,y=(p.y-50)*scale
        return project(50+x*cos(angle)-y*sin(angle),50+x*sin(angle)+y*cos(angle))
    }
}
struct PrismMark: View {
    var elapsed:Double=2600
    var tiltX:Double=0
    var tiltY:Double=0
    var body:some View {
        Canvas { c,s in
            let k=min(s.width,s.height)/100
            let center=CGPoint(x:s.width/2,y:s.height/2)
            func pt(_ x:CGFloat,_ y:CGFloat)->CGPoint { CGPoint(x:center.x+(x-50)*k,y:center.y+(y-50)*k) }
            let core=CGFloat(PrismMotion.core(elapsed))
            let r=49*k
            c.fill(Path(ellipseIn:CGRect(x:center.x-r,y:center.y-r,width:r*2,height:r*2)),with:.radialGradient(Gradient(colors:[glacial.opacity(0.16*core),ember.opacity(0.07*core),.clear]),center:center,startRadius:0,endRadius:r))
            for idx in prismBlades.indices {
                let q=PrismMotion.blade(elapsed,idx)
                guard q>0 else {continue}
                let angle=CGFloat((1-q)*0.9), scale=CGFloat(0.65+0.35*q)
                var blade=Path()
                for (j,p) in prismBlades[idx].enumerated() {
                    let x=(p.x-50)*scale,y=(p.y-50)*scale
                    let v=pt(50+x*cos(angle)-y*sin(angle),50+x*sin(angle)+y*cos(angle))
                    if j==0 {blade.move(to:v)} else {blade.addLine(to:v)}
                }
                blade.closeSubpath()
                // Project the extruded rear face and visible side walls for the portable renderer.
                let depth=CGFloat(3.8 + 4.0*(1-q))
                let dx=depth*(0.55+CGFloat(tiltY/28)),dy=depth*(0.70-CGFloat(tiltX/28))
                let vertices=polyVertices(prismBlades[idx],scale:scale,angle:angle,project:pt)
                for j in vertices.indices {
                    let a=vertices[j],b=vertices[(j+1)%vertices.count]
                    let edge=b.x-a.x
                    if edge<0 {
                        var side=Path();side.move(to:a);side.addLine(to:b)
                        side.addLine(to:CGPoint(x:b.x+dx*k,y:b.y+dy*k));side.addLine(to:CGPoint(x:a.x+dx*k,y:a.y+dy*k));side.closeSubpath()
                        c.fill(side,with:.linearGradient(Gradient(colors:[bladeTints[idx].opacity(q*0.65),midnight.opacity(q)]),startPoint:a,endPoint:CGPoint(x:a.x+dx*k,y:a.y+dy*k)))
                    }
                }
                c.fill(blade,with:.linearGradient(Gradient(colors:[bladeTints[idx].opacity(q),bladeTints[idx].opacity(0.65*q)]),startPoint:pt(20,8),endPoint:pt(80,95)))
                c.stroke(blade,with:.color(.white.opacity(0.20*q)),lineWidth:0.45*k)
            }
            var d=Path()
            d.move(to:pt(50,50-7*core));d.addLine(to:pt(50+7*core,50));d.addLine(to:pt(50,50+7*core));d.addLine(to:pt(50-7*core,50));d.closeSubpath()
            c.fill(d,with:.color(.white.opacity(core)))
        }.accessibilityHidden(true)
    }
}
struct PrismWordmark:View {
    var body:some View {
        (Text("Ski").fontWeight(.light)+Text("me").fontWeight(.heavy)).font(.largeTitle).tracking(1.6).accessibilityLabel("Skime")
    }
}
struct OpticalDepth:View {
    var frozen:Bool
    var body:some View {
        TimelineView(.animation(minimumInterval:1.0/30,paused:frozen)) { timeline in
            let t=frozen ? 0.35 : timeline.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy:18)/18
            Canvas { c,s in
                let center=CGPoint(x:s.width*0.5,y:s.height*0.42)
                let r=min(s.width,s.height)*0.7
                c.fill(Path(ellipseIn:CGRect(x:center.x-r,y:center.y-r,width:2*r,height:2*r)),with:.radialGradient(Gradient(colors:[glacial.opacity(0.15),.clear]),center:center,startRadius:0,endRadius:r))
                for j in 0..<64 {
                    let x=CGFloat(sin(Double(j)*13.17)),y=CGFloat(cos(Double(j)*7.31))
                    let z=CGFloat((Double(j)*0.618033+t).truncatingRemainder(dividingBy:1))
                    let depth=0.45+z*1.6
                    let px=center.x+x*s.width*0.38/depth,py=center.y+y*s.height*0.42/depth
                    if px<0 || py<0 || px>s.width || py>s.height {continue}
                    let dot=0.7+(1-z)*1.9
                    c.fill(Path(ellipseIn:CGRect(x:px-dot,y:py-dot,width:dot*2,height:dot*2)),with:.color((j%5==0 ? ember:glacial).opacity(0.14+0.35*(1-z))))
                }
                for j in 0..<4 {
                    let q=CGFloat(j+1)/4
                    let width=s.width*(0.28+q*0.65),height=width*0.34
                    let y=center.y+(q-0.5)*s.height*0.25
                    c.stroke(Path(ellipseIn:CGRect(x:center.x-width/2,y:y-height/2,width:width,height:height)),with:.color(glacial.opacity(0.08+0.04*Double(j))),lineWidth:1)
                }
            }
        }.accessibilityHidden(true).allowsHitTesting(false)
    }
}
struct PrismLaunch:View {
    var fixedFrame:Double? = nil
    var onFinish:()->Void
    @State private var began=Date()
    var body:some View {
        ZStack {
            midnight.ignoresSafeArea()
            OpticalDepth(frozen:fixedFrame != nil).ignoresSafeArea()
            TimelineView(.animation(minimumInterval:1.0/30,paused:fixedFrame != nil)) { context in
                let t=fixedFrame ?? max(0,context.date.timeIntervalSince(began)*1000)
                let word=PrismMotion.word(t)
                VStack(spacing:18) {
                    ZStack {
                        Circle().strokeBorder(LinearGradient(colors:[glacial.opacity(0.7),.clear,ember.opacity(0.65)],startPoint:.topLeading,endPoint:.bottomTrailing),lineWidth:1).frame(width:226,height:226).rotation3DEffect(.degrees(24*(1-PrismMotion.phase(t,0,1900))),axis:(x:1,y:0,z:0))
                        PrismGpu(elapsed:t,enabled:t>=1250).frame(width:205,height:205)
                    }.accessibilityHidden(true)
                    PrismWordmark().foregroundStyle(.white).opacity(word).offset(y:18*(1-word))
                    Text("BEYOND THE SCREEN").font(.caption.weight(.semibold)).tracking(3).foregroundStyle(glacial).opacity(word)
                    Text("OPTICAL RESEARCH").font(.caption2).tracking(2).foregroundStyle(.white.opacity(0.8)).opacity(word)
                }.padding()
            }
            VStack { Spacer();Button("Skip",action:onFinish).font(.body.weight(.medium)).foregroundStyle(.white).padding(18) }.padding(.bottom,12)
        }.task {
            guard fixedFrame == nil else {return}
            try? await Task.sleep(for:.milliseconds(2600))
            if !Task.isCancelled {onFinish()}
        }
    }
}
struct InstrumentHero:View {
    var frozen:Bool
    @State private var tilt:CGSize = .zero
    var body:some View {
        VStack(alignment:.leading,spacing:8) {
            ViewThatFits(in:.horizontal) {
                HStack { Text("SKIME / R&D").font(.caption2.weight(.semibold)).tracking(2).fixedSize(); Spacer(minLength:8); Text("RESEARCH").font(.caption2.weight(.bold)).fixedSize().padding(7).background(.white.opacity(0.10),in:Capsule()) }
                VStack(alignment:.leading,spacing:8) { Text("SKIME / R&D").font(.caption2.weight(.semibold)).tracking(1).fixedSize(horizontal:false,vertical:true); Text("RESEARCH").font(.caption2.weight(.bold)).padding(7).background(.white.opacity(0.10),in:RoundedRectangle(cornerRadius:10)).fixedSize(horizontal:false,vertical:true) }
            }.foregroundStyle(glacial)
            ZStack {
                ForEach(0..<3) { j in
                    Circle().strokeBorder(LinearGradient(colors:[glacial.opacity(0.65),.white.opacity(0.08),ember.opacity(0.45)],startPoint:.topLeading,endPoint:.bottomTrailing),lineWidth:1.2).frame(width:CGFloat(145+j*20),height:CGFloat(145+j*20)).rotation3DEffect(.degrees(Double(28+j*10)),axis:(x:1,y:0,z:0)).offset(y:CGFloat(j*7-7))
                }
                PrismGpu(tiltX:Double(tilt.height),tiltY:Double(tilt.width),enabled:!frozen).frame(width:145,height:145)
            }.frame(maxWidth:.infinity).frame(height:190)
                .rotation3DEffect(.degrees(frozen ? 0 : Double(tilt.height)),axis:(x:1,y:0,z:0),perspective:0.6)
                .rotation3DEffect(.degrees(frozen ? 0 : Double(tilt.width)),axis:(x:0,y:1,z:0),perspective:0.6)
                .gesture(DragGesture().onChanged {v in if !frozen {tilt=CGSize(width:max(-14,min(14,v.translation.width/5)),height:max(-14,min(14,-v.translation.height/5)))}}.onEnded {_ in withAnimation(frozen ? nil : .spring(response:0.45,dampingFraction:0.65)){tilt = .zero}})
                .accessibilityHidden(true)
            Text("Optical laboratory").font(.title.bold()).foregroundStyle(.white)
            Text("Characterise light. Measure the evidence.").font(.subheadline).foregroundStyle(Color(red:0.75,green:0.83,blue:0.92))
        }.padding(22).background { ZStack {midnight; OpticalDepth(frozen:frozen)} }.clipShape(RoundedRectangle(cornerRadius:26))
            .overlay(RoundedRectangle(cornerRadius:26).strokeBorder(LinearGradient(colors:[glacial.opacity(0.65),.clear,ember.opacity(0.4)],startPoint:.topLeading,endPoint:.bottomTrailing),lineWidth:1))
    }
}
struct PrismPanel<Content:View>:View {
    @Environment(\.colorScheme) var scheme
    var title:String
    var subtitle:String
    @ViewBuilder var content:Content
    var body:some View {
        VStack(alignment:.leading,spacing:14) {
            Text(title).font(.caption.weight(.bold)).tracking(1.4).foregroundStyle(scheme == .dark ? glacial:Color(red:0,green:0.39,blue:0.54))
            Text(subtitle).font(.title3.weight(.semibold))
            content
        }.padding(20).frame(maxWidth:.infinity,alignment:.leading).background(scheme == .dark ? Color(red:20.0/255,green:33.0/255,blue:53.0/255):Color.white,in:RoundedRectangle(cornerRadius:24))
        .overlay(RoundedRectangle(cornerRadius:24).strokeBorder(LinearGradient(colors:[glacial.opacity(scheme == .dark ? 0.32:0.13),.primary.opacity(0.08),ember.opacity(scheme == .dark ? 0.22:0.08)],startPoint:.topLeading,endPoint:.bottomTrailing),lineWidth:1))
        .shadow(color:.black.opacity(scheme == .dark ? 0.15:0.05),radius:10,x:0,y:4)
    }
}
