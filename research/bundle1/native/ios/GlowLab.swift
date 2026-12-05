import SwiftUI
import AVFoundation
import UIKit

// Close-range glow experiments for the Projection Lab. The screen faces a wall a few centimetres away, so every lit
// pixel spreads into a soft patch and the wall shows a coarse picture. The front camera, which faces the same wall,
// measures how much of that survives. The camera only measures: nothing here is a sharp projected image.
private let sampleW=16,sampleH=12

final class FrontLumaSampler:NSObject,AVCaptureVideoDataOutputSampleBufferDelegate {
    private let session=AVCaptureSession()
    private let queue=DispatchQueue(label:"skime.glow.sampler")
    private let gate=NSLock()
    private var sums=[Double](repeating:0,count:sampleW*sampleH)
    private var frames=0
    private var collecting=false
    private var device:AVCaptureDevice?

    func start() async->Bool{
        guard await AVCaptureDevice.requestAccess(for:.video),
              let camera=AVCaptureDevice.default(.builtInWideAngleCamera,for:.video,position:.front),
              let input=try? AVCaptureDeviceInput(device:camera) else{return false}
        return await withCheckedContinuation{continuation in
            queue.async{
                self.session.beginConfiguration()
                self.session.sessionPreset = .low
                if self.session.canAddInput(input){self.session.addInput(input)}
                let output=AVCaptureVideoDataOutput()
                output.alwaysDiscardsLateVideoFrames=true
                output.videoSettings=[kCVPixelBufferPixelFormatTypeKey as String:kCVPixelFormatType_420YpCbCr8BiPlanarFullRange]
                output.setSampleBufferDelegate(self,queue:self.queue)
                let ok=self.session.canAddOutput(output)
                if ok{self.session.addOutput(output)}
                self.session.commitConfiguration()
                self.device=camera
                if ok{self.session.startRunning()}
                continuation.resume(returning:ok)
            }
        }
    }
    func stop(){queue.async{self.session.stopRunning()}}
    // Fixes the camera's exposure so that dim and bright patterns are compared on the same scale.
    func lockExposure(){
        queue.async{
            guard let camera=self.device,(try? camera.lockForConfiguration()) != nil else{return}
            if camera.isExposureModeSupported(.locked){camera.exposureMode = .locked}
            camera.unlockForConfiguration()
        }
    }
    func beginWindow(){gate.lock();sums=[Double](repeating:0,count:sampleW*sampleH);frames=0;collecting=true;gate.unlock()}
    func endWindow()->[Double]?{
        gate.lock();defer{gate.unlock()}
        collecting=false
        guard frames>0 else{return nil}
        return sums.map{$0/Double(frames)}
    }
    func captureOutput(_ output:AVCaptureOutput,didOutput sampleBuffer:CMSampleBuffer,from connection:AVCaptureConnection){
        guard let buffer=CMSampleBufferGetImageBuffer(sampleBuffer) else{return}
        CVPixelBufferLockBaseAddress(buffer,.readOnly)
        defer{CVPixelBufferUnlockBaseAddress(buffer,.readOnly)}
        guard CVPixelBufferGetPlaneCount(buffer)>0,let base=CVPixelBufferGetBaseAddressOfPlane(buffer,0) else{return}
        let width=CVPixelBufferGetWidthOfPlane(buffer,0),height=CVPixelBufferGetHeightOfPlane(buffer,0),row=CVPixelBufferGetBytesPerRowOfPlane(buffer,0)
        guard width>=sampleW,height>=sampleH else{return}
        let bytes=base.assumingMemoryBound(to:UInt8.self)
        var grid=[Double](repeating:0,count:sampleW*sampleH)
        for gy in 0..<sampleH{for gx in 0..<sampleW{
            let x0=gx*width/sampleW,x1=(gx+1)*width/sampleW,y0=gy*height/sampleH,y1=(gy+1)*height/sampleH
            var total=0,count=0
            for y in stride(from:y0,to:y1,by:max(1,(y1-y0)/4)){for x in stride(from:x0,to:x1,by:max(1,(x1-x0)/4)){total+=Int(bytes[y*row+x]);count+=1}}
            grid[gy*sampleW+gx]=count>0 ? Double(total)/Double(count):0
        }}
        gate.lock()
        if collecting{for i in 0..<grid.count{sums[i]+=grid[i]};frames+=1}
        gate.unlock()
    }
}

enum GlowFrame:Equatable {
    case hint(String),black,white,zone(Int),picture(Int,Double),corrected(Double)
}

@MainActor final class GlowRunner:ObservableObject {
    @Published private(set) var frame:GlowFrame = .black
    @Published private(set) var running=false
    @Published private(set) var results:[String]=[]
    private var task:Task<Void,Never>?
    private var sampler:FrontLumaSampler?
    private var savedBrightness:CGFloat=0.5
    private var screen:UIScreen?{UIApplication.shared.connectedScenes.compactMap{$0 as? UIWindowScene}.first?.screen}

    func cancel(){task?.cancel()}
    func startGlow(gap:Double){guard !running else{return};task=Task{await self.glow(gap:gap)}}
    func startEvenness(){guard !running else{return};task=Task{await self.evenness()}}
    func startPicture(index:Int,gap:Double){guard !running else{return};task=Task{await self.picture(index:index,gap:gap)}}

    private func begin(){
        running=true;frame = .black
        savedBrightness=screen?.brightness ?? 0.5
        screen?.brightness=1
        UIApplication.shared.isIdleTimerDisabled=true
    }
    private func end(_ message:String?=nil){
        if let message=message{results.insert(message,at:0)}
        screen?.brightness=savedBrightness
        UIApplication.shared.isIdleTimerDisabled=false
        sampler?.stop();sampler=nil
        frame = .black;running=false
    }
    private func hold(_ seconds:Double) async->Bool{
        try? await Task.sleep(for:.seconds(seconds))
        return !Task.isCancelled
    }
    // Shows a hint while the user positions the phone, then lets the camera settle on a bright screen and fixes its exposure.
    private func prepare(_ hint:String) async->Bool{
        begin()
        let camera=FrontLumaSampler();sampler=camera
        guard await camera.start() else{end("The front camera is not available or was declined, so nothing was measured.");return false}
        frame = .hint(hint)
        guard await hold(GlowPolicy.countdown) else{end("Stopped before measuring.");return false}
        frame = .white
        guard await hold(GlowPolicy.settle) else{end("Stopped before measuring.");return false}
        camera.lockExposure()
        guard await hold(0.3) else{end("Stopped before measuring.");return false}
        return true
    }
    private func capture(_ shown:GlowFrame,_ seconds:Double) async->[Double]?{
        frame=shown
        guard await hold(GlowPolicy.settleBeforeMeasure) else{return nil}
        sampler?.beginWindow()
        guard await hold(max(0.3,seconds-GlowPolicy.settleBeforeMeasure)) else{return nil}
        return sampler?.endWindow()
    }

    private func glow(gap:Double) async{
        let zones=GlowPolicy.zones(gapCM:gap)
        guard await prepare("Hold the screen facing a plain wall, \(Int(gap)) cm away, in a dim room.") else{return}
        guard let base=await capture(.black,GlowPolicy.baseline),let baseRegions=GlowPolicy.regionMeans(base,width:sampleW,height:sampleH) else{end("The measurement did not finish.");return}
        var h=[[Double]](repeating:[0,0,0,0],count:4)
        for zone in 0..<4{
            guard let grid=await capture(.zone(zone),GlowPolicy.zoneSeconds),let regions=GlowPolicy.regionMeans(grid,width:sampleW,height:sampleH) else{end("The measurement did not finish.");return}
            for row in 0..<4{h[row][zone]=regions[row]-baseRegions[row]}
        }
        let separation=GlowPolicy.separation(h)
        let verdict=GlowPolicy.verdict(separation:separation)
        let percent=separation.map{String(format:"%.0f%%",$0*100)} ?? "—"
        end("Glow at \(Int(gap)) cm: \(verdict). Separation \(percent), \(GlowPolicy.effectiveRank(h)) of 4 screen zones told apart. Expect about \(zones.cols) × \(zones.rows) coarse zones.")
    }
    private func evenness() async{
        guard await prepare("Point the screen through the magnifier at the wall, as in Magnifier mode.") else{return}
        guard let base=await capture(.black,GlowPolicy.baseline),let white=await capture(.white,2),
              let ratio=GlowPolicy.edgeRatio(white,baseline:base,width:sampleW,height:sampleH) else{end("The bright patch was not found. Try a darker room or move the wall closer to the lens focus.");return}
        guard let fixed=await capture(.corrected(ratio),2) else{end("The measurement did not finish.");return}
        let after=GlowPolicy.edgeRatio(fixed,baseline:base,width:sampleW,height:sampleH)
        let kept=GlowPolicy.lightKept(edgeRatio:ratio)
        let afterText=after.map{String(format:"%.0f%%",min(1,$0)*100)} ?? "not measured"
        end(String(format:"Magnifier evenness: edges were %.0f%% as bright as the centre. After correction: %@. Costs about %.0f%% of the light.",min(1,ratio)*100,afterText,(1-kept)*100))
    }
    private func picture(index:Int,gap:Double) async{
        begin()
        let zones=GlowPolicy.zones(gapCM:gap)
        frame = .hint("Hold the screen facing a plain wall, \(Int(gap)) cm away, in a dim room.")
        guard await hold(GlowPolicy.countdown) else{end("Stopped before showing.");return}
        frame = .picture(index,gap)
        guard await hold(GlowPolicy.pictureSeconds) else{end("Stopped while showing.");return}
        end("Showed \"\(GlowPolicy.pictures[min(index,GlowPolicy.pictures.count-1)].name)\" as \(zones.cols) × \(zones.rows) coarse zones at \(Int(gap)) cm. Not measured.")
    }
}

// Screens treat grey values as gamma-encoded, so linear light is converted before drawing.
private func drive(_ linear:Double)->Double{pow(min(1,max(0,linear)),1/2.2)}

struct GlowCanvas:View {
    let frame:GlowFrame
    var body:some View {
        Canvas{context,size in
            context.fill(Path(CGRect(origin:.zero,size:size)),with:.color(.black))
            switch frame{
            case .white:
                context.fill(Path(CGRect(origin:.zero,size:size)),with:.color(.white))
            case .zone(let index):
                let w=size.width/2,h=size.height/2
                context.fill(Path(CGRect(x:CGFloat(index%2)*w,y:CGFloat(index/2)*h,width:w,height:h)),with:.color(.white))
            case .picture(let index,let gap):
                let zones=GlowPolicy.zones(gapCM:gap)
                let levels=GlowPolicy.cells(GlowPolicy.pictures[min(index,GlowPolicy.pictures.count-1)].rows,cols:zones.cols,rows:zones.rows)
                let w=size.width/CGFloat(zones.cols),h=size.height/CGFloat(zones.rows)
                for (n,level) in levels.enumerated(){
                    context.fill(Path(CGRect(x:CGFloat(n%zones.cols)*w,y:CGFloat(n/zones.cols)*h,width:w+0.5,height:h+0.5)),with:.color(Color(white:drive(level))))
                }
            case .corrected(let ratio):
                let cols=32,rows=16
                let w=size.width/CGFloat(cols),h=size.height/CGFloat(rows)
                for y in 0..<rows{for x in 0..<cols{
                    let nx=abs((Double(x)+0.5)/Double(cols)*2-1),ny=abs((Double(y)+0.5)/Double(rows)*2-1)
                    let gain=GlowPolicy.evenGain(rho:max(nx,ny),edgeRatio:ratio)
                    context.fill(Path(CGRect(x:CGFloat(x)*w,y:CGFloat(y)*h,width:w+0.5,height:h+0.5)),with:.color(Color(white:drive(gain))))
                }}
            default:break
            }
        }
    }
}

struct GlowRunView:View {
    @ObservedObject var runner:GlowRunner
    var body:some View {
        ZStack{
            Color.black.ignoresSafeArea()
            GlowCanvas(frame:runner.frame).ignoresSafeArea()
            if case .hint(let text)=runner.frame{
                Text(text).font(.title3).multilineTextAlignment(.center).foregroundStyle(Color(white:0.55)).padding(40)
            }
        }
        .statusBarHidden()
        .accessibilityLabel("Close-range glow test is running")
    }
}
