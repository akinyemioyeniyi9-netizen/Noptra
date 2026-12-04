import SwiftUI
import AVFoundation
import Accelerate

struct AudioSpectrum:Sendable{
    let bass:Double;let mid:Double;let high:Double;let amplitude:Double
    static let silent=AudioSpectrum(bass:0,mid:0,high:0,amplitude:0)
    // Bounded sampling of decoded PCM near playback position; no microphone.
    static func analyse(_ url:URL,position:Double) async -> AudioSpectrum{
        await Task.detached(priority:.utility){
            guard let file=try? AVAudioFile(forReading:url),let buffer=AVAudioPCMBuffer(pcmFormat:file.processingFormat,frameCapacity:4096) else{return silent}
            file.framePosition=min(max(0,file.length-1),AVAudioFramePosition(max(0,position)*file.processingFormat.sampleRate))
            guard (try? file.read(into:buffer)) != nil,let channels=buffer.floatChannelData,buffer.frameLength>0 else{return silent}
            let n=Int(buffer.frameLength),samples=channels[0]
            var energy=0.0,low=0.0,mid=0.0,high=0.0,slow=0.0,fast=0.0
            for i in 0..<n{
                let x=Double(samples[i]);slow+=0.035*(x-slow);fast+=0.25*(x-fast)
                energy+=x*x;low+=slow*slow;mid+=(fast-slow)*(fast-slow);high+=(x-fast)*(x-fast)
            }
            func rms(_ e:Double)->Double{min(1,sqrt(e/Double(n))*4)}
            return AudioSpectrum(bass:rms(low),mid:rms(mid),high:rms(high),amplitude:rms(energy))
        }.value
    }
}
struct AudioVisualCanvas:View{
    let prefs:PlaybackPreferences
    let levels:AudioSpectrum
    let playing:Bool
    let reduced:Bool
    @State private var elapsed=0.0
    @State private var visual=0
    var body:some View{
        ZStack{
        Canvas{ctx,size in
            let w=size.width,h=size.height,c=CGPoint(x:w*0.5,y:h*0.37),r=min(w,h)*0.35
            let k=prefs.visualIntensity,scene=visual%12,t=elapsed
            let hues:[Double]=[0.55,0.42,0.74,0.59,0.12,0.52,0.48,0.07,0.82,0.62,0.15,0.68]
            let hue=prefs.palette==0 ? hues[scene]:prefs.palette==1 ? 0.53:prefs.palette==2 ? 0.08:0.76
            ctx.fill(Path(CGRect(origin:.zero,size:size)),with:.radialGradient(Gradient(colors:[Color(hue:hue,saturation:0.7,brightness:0.16),.black]),center:c,startRadius:0,endRadius:max(w,h)*0.7))
            let count=scene==4 || scene==2 || scene==9 ? 80:24
            for j in 0..<count{
                let f=Double(j)/Double(count),a=t*0.18+f*6.283
                let color=Color(hue:(hue+f*0.22).truncatingRemainder(dividingBy:1),saturation:0.62,brightness:0.9)
                if [2,4,9].contains(scene){
                    let px=c.x+cos(a*3+f*27)*r*(0.2+f),py=c.y+sin(a*2+f*11)*r*(0.2+f)
                    let d=2+6*k*(levels.high+0.1)*f
                    ctx.fill(Path(ellipseIn:CGRect(x:px,y:py,width:d,height:d)),with:.color(color.opacity(0.3+0.5*f)))
                }else{
                    var path=Path()
                    for i in 0...120{
                        let theta=Double(i)/120*Double.pi*2
                        let harmonic=Double(2+scene%6)
                        let wave=sin(theta*harmonic+t*0.8+f*5)*0.12*k*(0.3+levels.bass)
                        let rr=r*(0.28+f*0.78+wave)
                        let x:Double,y:Double
                        if scene==1 || scene==6 || scene==10{
                            x=c.x+(Double(i)/120-0.5)*w*0.92
                            y=c.y+sin(theta*1.5+t*0.4+f*4)*r*0.28+f*r*0.7-r*0.3
                        }else{
                            x=c.x+cos(theta+a*0.04)*rr
                            y=c.y+sin(theta+a*0.04)*rr*(scene==11 ? 0.54:0.68+0.2*cos(f*6+t*0.2))
                        }
                        if i==0{path.move(to:CGPoint(x:x,y:y))}else{path.addLine(to:CGPoint(x:x,y:y))}
                    }
                    ctx.stroke(path,with:.color(color.opacity(0.16+k*0.28)),lineWidth:scene==5 ? 1.6:1)
                }
            }
        }
        if playing && !reduced && !ProcessInfo.processInfo.isLowPowerModeEnabled && ProcessInfo.processInfo.thermalState.rawValue < ProcessInfo.ThermalState.serious.rawValue{
            AudioGpuScene(scene:visual,angle:elapsed*0.22,energy:min(1,levels.amplitude*prefs.visualIntensity)).frame(maxHeight:300).frame(maxHeight:.infinity,alignment:.top)
        }
        }.task(id:"\(playing)-\(reduced)-\(prefs.visual)-\(prefs.rotateVisuals)"){
            visual=min(11,max(0,prefs.visual))
            guard playing,!reduced,!ProcessInfo.processInfo.isLowPowerModeEnabled else{return}
            while !Task.isCancelled{
                do{try await Task.sleep(for:.milliseconds(67))}catch{return}
                elapsed+=0.067
                if prefs.rotateVisuals{visual=(prefs.visual+Int(elapsed/30))%12}
            }
        }
    }
}
