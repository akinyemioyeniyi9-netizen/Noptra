import Foundation
struct ProjectorGeometry {
    static let diagonalCM = 14.0 * 2.54
    static let widthCM = diagonalCM * 16 / sqrt(337)
    static let heightCM = diagonalCM * 9 / sqrt(337)
    static func horizontalFOV(_ distance: Double) -> Double {
        2 * atan(widthCM / (2 * max(5, min(50, distance)))) * 180 / .pi
    }
}
// How presented content is prepared for an external screen, a lens or a plain wall. Pure data, no hardware access.
enum ProjectionMode:String,CaseIterable {
    case screen,lens,wall
    var label:String{switch self{case .screen:return "Screen";case .lens:return "Lens";case .wall:return "Plain wall"}}
    var summary:String{switch self{
        case .screen:return "This phone or a connected screen"
        case .lens:return "Phone screen behind a magnifier lens, held 10 to 50 cm from a wall"
        case .wall:return "Bright content on a black surround for a wall or pico projector"}}
}
struct ProjectionSettings:Equatable {
    var mode:ProjectionMode = .screen
    var mirror = false
    var flip = false
    var keystoneH = 0
    var keystoneV = 0
    var margin = 0
    var contrast = 0
    var brightness = 0
    var sharpen = 0
    var lensWarp = 0
    var evenness = 100
    var dark:Bool{mode != .screen}
    var scaleX:CGFloat{mirror ? -1:1}
    var scaleY:CGFloat{flip ? -1:1}
    func normalized()->ProjectionSettings{
        var copy=self
        copy.keystoneH=min(30,max(-30,keystoneH));copy.keystoneV=min(30,max(-30,keystoneV));copy.margin=min(48,max(0,margin));copy.contrast=min(40,max(-20,contrast));copy.brightness=min(20,max(-20,brightness));copy.sharpen=min(100,max(0,sharpen));copy.lensWarp=min(30,max(-30,lensWarp));copy.evenness=min(100,max(20,evenness))
        return copy
    }
    // A single convex lens inverts the image, so the lens preset pre-rotates content by 180 degrees (mirror + flip).
    func withMode(_ next:ProjectionMode)->ProjectionSettings{
        switch next{
        case .screen:return ProjectionSettings()
        case .lens:return ProjectionSettings(mode:.lens,mirror:true,flip:true,margin:16,contrast:25,brightness:10,sharpen:40)
        case .wall:return ProjectionSettings(mode:.wall,margin:8,contrast:15,brightness:5,sharpen:30)
        }
    }
    func encoded()->String{[mode.rawValue,"\(mirror)","\(flip)","\(keystoneH)","\(keystoneV)","\(margin)","\(contrast)","\(brightness)","\(sharpen)","\(lensWarp)","\(evenness)"].joined(separator:"|")}
    static func decode(_ text:String?)->ProjectionSettings{
        guard let parts=text?.split(separator:"|",omittingEmptySubsequences:false).map(String.init),(parts.count==6||parts.count==8||parts.count==9||parts.count==10||parts.count==11),let mode=ProjectionMode(rawValue:parts[0]) else{return ProjectionSettings()}
        return ProjectionSettings(mode:mode,mirror:parts[1]=="true",flip:parts[2]=="true",keystoneH:Int(parts[3]) ?? 0,keystoneV:Int(parts[4]) ?? 0,margin:Int(parts[5]) ?? 0,contrast:parts.count>6 ? (Int(parts[6]) ?? 0):0,brightness:parts.count>7 ? (Int(parts[7]) ?? 0):0,sharpen:parts.count>8 ? (Int(parts[8]) ?? 0):0,lensWarp:parts.count>9 ? (Int(parts[9]) ?? 0):0,evenness:parts.count>10 ? (Int(parts[10]) ?? 100):100).normalized()
    }
}
// Light unsharp mask for still images (RGBA bytes). Lens and wall output loses fine detail, so detail is lifted.
// Not used for video: per-frame work would need a GPU shader to hold 60 fps.
enum Sharpen {
    static func apply(_ pixels:[UInt8],width:Int,height:Int,amount:Int)->[UInt8]{
        guard amount>0,width>=3,height>=3,pixels.count>=width*height*4 else{return pixels}
        let a=Float(min(100,amount))/100
        var out=pixels
        for y in 1..<(height-1){
            for x in 1..<(width-1){
                let i=(y*width+x)*4
                for c in 0..<3{
                    let centre=Float(pixels[i+c])
                    let avg=(Float(pixels[i-width*4+c])+Float(pixels[i+width*4+c])+Float(pixels[i-4+c])+Float(pixels[i+4+c]))/4
                    out[i+c]=UInt8(min(255,max(0,centre+a*(centre-avg))))
                }
            }
        }
        return out
    }
}
// Pre-distorts still images to cancel a simple magnifier lens (pincushion or barrel). Positive values bow edges outward.
// Radial model on normalised coordinates (-1...1); calibrated by eye against the test pattern grid.
enum LensWarp {
    private static func strength(_ k:Int)->Float{Float(min(30,max(-30,k)))/100*0.3}
    // Where the output pixel at (nx,ny) reads from in the source image.
    static func source(_ nx:Float,_ ny:Float,_ k:Int)->(Float,Float){
        let f=1+strength(k)*(nx*nx+ny*ny)
        return (nx*f,ny*f)
    }
    // Where a straight source point appears after the warp (first-order inverse), for drawing the test pattern.
    static func displayed(_ nx:Float,_ ny:Float,_ k:Int)->(Float,Float){
        let f=1+strength(k)*(nx*nx+ny*ny)
        return (nx/f,ny/f)
    }
    // RGBA bytes, nearest sampling; outside the source reads black.
    static func apply(_ pixels:[UInt8],width:Int,height:Int,k:Int)->[UInt8]{
        guard k != 0,width>=2,height>=2,pixels.count>=width*height*4 else{return pixels}
        var out=[UInt8](repeating:0,count:width*height*4)
        for y in 0..<height{
            for x in 0..<width{
                let nx=(Float(x)+0.5)/Float(width)*2-1,ny=(Float(y)+0.5)/Float(height)*2-1
                let s=source(nx,ny,k)
                let ix=Int((s.0+1)/2*Float(width)),iy=Int((s.1+1)/2*Float(height))
                let o=(y*width+x)*4
                if ix>=0 && ix<width && iy>=0 && iy<height{
                    let i=(iy*width+ix)*4
                    out[o]=pixels[i];out[o+1]=pixels[i+1];out[o+2]=pixels[i+2];out[o+3]=pixels[i+3]
                }else{out[o+3]=255}
            }
        }
        return out
    }
}
// Edge evenness: a magnifier lens leaves the picture edges dimmer than the centre. Dimming the centre toward the edges
// evens it out at the cost of some light. `ratio` is the measured edge-to-centre brightness in percent (100 = already even).
enum Evenness {
    // Multiplier 0...1 at normalised radius rho (0 centre, 1 edge). Same model as the Projection Lab's evenness correction.
    static func gain(_ rho:Float,_ ratio:Int)->Float{
        let r=Float(min(100,max(20,ratio)))/100,d=min(1,max(0,rho))
        return min(1,r/(1-(1-r)*d*d))
    }
    static func apply(_ pixels:[UInt8],width:Int,height:Int,ratio:Int)->[UInt8]{
        guard ratio<100,width>=2,height>=2,pixels.count>=width*height*4 else{return pixels}
        var out=pixels
        for y in 0..<height{
            for x in 0..<width{
                let nx=abs((Float(x)+0.5)/Float(width)*2-1),ny=abs((Float(y)+0.5)/Float(height)*2-1)
                let g=gain(max(nx,ny),ratio)
                let i=(y*width+x)*4
                for c in 0..<3{out[i+c]=UInt8(min(255,max(0,Float(pixels[i+c])*g)))}
            }
        }
        return out
    }
}
// Closed-loop wall calibration: nudges contrast and brightness toward a comfortable measured wall brightness.
// The camera's brightness is uncalibrated, so this is a feedback step, not a measurement.
enum WallCalibration {
    static let low=40.0, high=65.0, step=5
    static func next(_ settings:ProjectionSettings,measured:Double?)->ProjectionSettings{
        guard let measured,measured.isFinite else{return settings}
        var copy=settings
        if measured<low{copy.contrast+=step;copy.brightness+=step}
        else if measured>high{copy.contrast-=step;copy.brightness-=step}
        else{return settings}
        return copy.normalized()
    }
    static func status(_ measured:Double?)->String{
        guard let measured,measured.isFinite else{return "Start the camera and point it at the wall first."}
        if measured<low{return "The wall looks dim, so Skime will lift the picture."}
        if measured>high{return "The wall looks bright, so Skime will ease the picture."}
        return "The wall looks comfortable. No change needed."
    }
}
// External screen stage: pure rules shared by the phone console and the stage. No display access.
enum StagePolicy {
    // Maps a touch on the phone's pointer pad to a 0...1 position on the external screen.
    static func normalize(x:Double,y:Double,width:Double,height:Double)->CGPoint?{
        guard width>0,height>0,x.isFinite,y.isFinite,width.isFinite,height.isFinite else{return nil}
        return CGPoint(x:min(1,max(0,x/width)),y:min(1,max(0,y/height)))
    }
    // The stage shows content only while a presentation runs and a screen is connected.
    static func showsContent(connected:Bool,presenting:Bool)->Bool{connected && presenting}
    // Clamps a page step from the phone console to the document's page range.
    static func page(_ current:Int,step:Int,count:Int)->Int{count>0 ? min(count-1,max(0,current+step)):0}
}
// Projection Lab: pure measurement rules. The back camera only senses light; it never projects.
enum ProjectionLabPolicy {
    static let burstSeconds=2.0
    static let rates:[Double]=[2,5,10,20]
    static func rateAllowed(_ rate:Double)->Bool{rates.contains(rate)}
    // Throw ratio a lens or projector needs for the 14-inch target image at this distance.
    static func throwRatio(distanceCM:Double)->Double?{distanceCM.isFinite && distanceCM>0 ? distanceCM/ProjectorGeometry.widthCM:nil}
    // Camera focus distance in dioptres to centimetres.
    static func distanceCM(diopters:Double)->Double?{diopters.isFinite && diopters>0 ? 100/diopters:nil}
    // Angle between the camera axis and the wall's normal: 0 means square-on.
    static func angleDegrees(normalDot:Double)->Double?{normalDot.isFinite ? acos(min(1,abs(normalDot)))*180 / .pi:nil}
    // Camera-axis elevation from a gravity vector that points up (Android TYPE_GRAVITY): 0 is level, negative points down.
    static func elevationDegrees(gravityZ:Double,magnitude:Double)->Double?{magnitude.isFinite && magnitude>0 && gravityZ.isFinite ? asin(min(1,max(-1,-gravityZ/magnitude)))*180 / .pi:nil}
    // Mean luma, 0 to 100.
    static func brightness(_ luma:[UInt8])->Double?{luma.isEmpty ? nil:Double(luma.reduce(0){$0+Int($1)})/Double(luma.count)/255*100}
    // Mean absolute neighbour difference on a small luma grid, 0 to 100: higher means sharper.
    static func sharpness(_ luma:[UInt8],width:Int,height:Int)->Double?{
        guard width>1,height>1,luma.count>=width*height else{return nil}
        var total=0,count=0
        for y in 0..<height-1{for x in 0..<width-1{
            let v=Int(luma[y*width+x])
            total+=abs(v-Int(luma[y*width+x+1]))+abs(v-Int(luma[(y+1)*width+x]));count+=2
        }}
        return min(100,Double(total)/Double(count)/255*400)
    }
    // Counts flashes in a brightness trace with hysteresis between 40% and 60% of its range.
    static func flashes(_ samples:[Double])->Int{
        let values=samples.filter{$0.isFinite}
        guard let low=values.min(),let high=values.max(),high-low>=2 else{return 0}
        let up=low+(high-low)*0.6,down=low+(high-low)*0.4
        var on=false,count=0
        for v in values{if !on && v>=up{on=true;count+=1}else if on && v<=down{on=false}}
        return count
    }
    static func observedRate(flashes:Int,seconds:Double)->Double{seconds>0 && seconds.isFinite ? Double(flashes)/seconds:0}
}
// Close-range glow: a screen held a few centimetres from a wall lights it with no lens, so every lit pixel
// spreads into a soft patch. These rules size the coarse picture the wall can show and read the camera's
// measurements. Light is linear, so lit zones add up and the matrix H below is the camera's response to each zone.
enum GlowPolicy {
    static let screenWidthCM=14.0,screenHeightCM=6.5
    static let spreadFactor=1.29            // half-intensity width of a lit pixel as a multiple of the screen-to-wall gap (Lambertian estimate)
    static let gaps:[Double]=[1,2,3,5,10]
    static let countdown=6.0,settle=2.0,baseline=1.5,zoneSeconds=1.5,settleBeforeMeasure=0.5,pictureSeconds=10.0
    static let minSignal=8.0                // smallest total camera response, in 0-255 grey levels, that counts as a measurement
    static func spreadCM(_ gapCM:Double)->Double{gapCM.isFinite && gapCM>0 ? spreadFactor*gapCM:spreadFactor}
    // Coarse zones the wall can show at this gap: the screen's size divided by one patch width.
    static func zones(gapCM:Double)->(cols:Int,rows:Int){
        let spread=spreadCM(gapCM)
        return (max(1,Int((screenWidthCM/spread).rounded())),max(1,Int((screenHeightCM/spread).rounded())))
    }
    static let pictures:[(name:String,rows:[String])]=[
        ("Arrow",["....#.....","....##....","##########","....##....","....#....."]),
        ("Plus",["....##....","....##....","##########","....##....","....##...."]),
        ("Left half",["#####.....","#####.....","#####.....","#####.....","#####....."])
    ]
    // Brightness 0 to 1 for each coarse zone (row by row) of a picture drawn on a finer grid.
    static func cells(_ picture:[String],cols:Int,rows:Int)->[Double]{
        guard cols>0,rows>0,let width=picture.first?.count,width>0,!picture.isEmpty,picture.allSatisfy({$0.count==width}) else{return []}
        let grid=picture.map{Array($0)}
        var out=[Double]()
        for cy in 0..<rows{for cx in 0..<cols{
            var lit=0
            for j in 0..<5{for i in 0..<5{
                let x=min(width-1,Int((Double(cx)+(Double(i)+0.5)/5)/Double(cols)*Double(width)))
                let y=min(grid.count-1,Int((Double(cy)+(Double(j)+0.5)/5)/Double(rows)*Double(grid.count)))
                if grid[y][x]=="#"{lit+=1}
            }}
            out.append(Double(lit)/25)
        }}
        return out
    }
    // Mean of a grid's four quarters in the order top-left, top-right, bottom-left, bottom-right.
    static func regionMeans(_ grid:[Double],width:Int,height:Int)->[Double]?{
        guard width>=2,height>=2,grid.count>=width*height else{return nil}
        var sums=[Double](repeating:0,count:4),counts=[Double](repeating:0,count:4)
        for y in 0..<height{for x in 0..<width{
            let region=(y<height/2 ? 0:2)+(x<width/2 ? 0:1)
            sums[region]+=grid[y*width+x];counts[region]+=1
        }}
        return (0..<4).map{sums[$0]/counts[$0]}
    }
    // How well two lit zones can be told apart in the camera's view, 0 to 1. h[r][c] is camera quarter r's response to
    // screen quarter c with the dark baseline removed. The camera's axes may be turned against the screen's, so the
    // best of the four pairings counts. Nil when too little light reached the camera.
    static func separation(_ h:[[Double]])->Double?{
        guard h.count==4,h.allSatisfy({$0.count==4}) else{return nil}
        let signal=h.reduce(0){$0+$1.reduce(0){$0+abs($1)}}
        guard signal>=minSignal else{return nil}
        func split(_ camA:[Int],_ zoneA:[Int],_ zoneB:[Int],_ camB:[Int])->Double{
            func sum(_ rows:[Int],_ cols:[Int])->Double{rows.reduce(0){a,r in a+cols.reduce(0){$0+h[r][$1]}}}
            return abs((sum(camA,zoneA)-sum(camA,zoneB))-(sum(camB,zoneA)-sum(camB,zoneB)))/signal
        }
        let left=[0,2],right=[1,3],top=[0,1],bottom=[2,3]
        return [split(left,left,right,right),split(top,left,right,bottom),split(left,top,bottom,right),split(top,top,bottom,bottom)].max()
    }
    static func verdict(separation:Double?)->String{
        guard let s=separation else{return "Not enough light reached the camera"}
        return s>=0.6 ? "Zones resolved":s>=0.25 ? "Blurry but distinguishable":"One blob"
    }
    // Singular values of a small matrix (rows of equal length), largest first, from the eigenvalues of HᵀH.
    static func singularValues(_ h:[[Double]])->[Double]{
        guard let n=h.first?.count,n>0,h.allSatisfy({$0.count==n}) else{return []}
        var a=[[Double]](repeating:[Double](repeating:0,count:n),count:n)
        for i in 0..<n{for j in 0..<n{a[i][j]=h.reduce(0){$0+$1[i]*$1[j]}}}
        for _ in 0..<60{
            var off=0.0
            for i in 0..<n{for j in 0..<n where i != j{off+=a[i][j]*a[i][j]}}
            if off<1e-18{break}
            for p in 0..<max(0,n-1){for q in (p+1)..<n where abs(a[p][q])>1e-15{
                let theta=(a[q][q]-a[p][p])/(2*a[p][q])
                let t=(theta>=0 ? 1.0:-1.0)/(abs(theta)+(theta*theta+1).squareRoot())
                let c=1/(t*t+1).squareRoot(),s=t*c
                for k in 0..<n{let x=a[k][p],y=a[k][q];a[k][p]=c*x-s*y;a[k][q]=s*x+c*y}
                for k in 0..<n{let x=a[p][k],y=a[q][k];a[p][k]=c*x-s*y;a[q][k]=s*x+c*y}
            }}
        }
        return (0..<n).map{max(0,a[$0][$0]).squareRoot()}.sorted(by:>)
    }
    // Singular values above 10% of the largest, when the largest is a real signal.
    static func effectiveRank(_ h:[[Double]])->Int{
        let values=singularValues(h)
        guard let top=values.first,top>=minSignal else{return 0}
        return values.filter{$0>=top*0.1}.count
    }
    // Magnifier evenness. Edge-to-centre brightness of the bright patch in the camera's view, with the dark baseline removed.
    static func edgeRatio(_ grid:[Double],baseline base:[Double],width:Int,height:Int)->Double?{
        guard width>=4,height>=4,grid.count>=width*height,base.count>=width*height else{return nil}
        let diff=(0..<width*height).map{max(0,grid[$0]-base[$0])}
        guard let peak=diff.max(),peak>=8 else{return nil}
        var minX = width, maxX = -1, minY = height, maxY = -1
        for y in 0..<height{for x in 0..<width where diff[y*width+x]>=peak*0.25{minX=min(minX,x);maxX=max(maxX,x);minY=min(minY,y);maxY=max(maxY,y)}}
        guard maxX-minX>=3,maxY-minY>=3 else{return nil}
        let cx=Double(minX+maxX)/2,cy=Double(minY+maxY)/2,hw=Double(maxX-minX)/2,hh=Double(maxY-minY)/2
        var centre=0.0,centreN=0.0,edge=0.0,edgeN=0.0
        for y in minY...maxY{for x in minX...maxX{
            let rho=max(abs(Double(x)-cx)/hw,abs(Double(y)-cy)/hh)
            if rho<=0.3{centre+=diff[y*width+x];centreN+=1}else if rho>=0.8{edge+=diff[y*width+x];edgeN+=1}
        }}
        guard centreN>0,edgeN>0,centre>0 else{return nil}
        return (edge/edgeN)/(centre/centreN)
    }
    // Multiplier 0 to 1 applied to the picture so the dim edges match the centre. rho is 0 at the centre and 1 at the edge.
    static func evenGain(rho:Double,edgeRatio:Double)->Double{
        let r=min(1,max(0.2,edgeRatio.isFinite ? edgeRatio:1)),d=min(1,max(0,rho.isFinite ? rho:0))
        return min(1,r/(1-(1-r)*d*d))
    }
    // Share of the light kept after evening out the picture.
    static func lightKept(edgeRatio:Double)->Double{
        var total=0.0
        for i in 0..<21{for j in 0..<21{total+=evenGain(rho:max(abs(Double(i)-10),abs(Double(j)-10))/10,edgeRatio:edgeRatio)}}
        return total/441
    }
}
func formatElapsed(_ interval:TimeInterval)->String{
    let seconds=Int(max(0,interval))
    return seconds>=3600 ? String(format:"%d:%02d:%02d",seconds/3600,seconds%3600/60,seconds%60):String(format:"%02d:%02d",seconds/60,seconds%60)
}
enum VideoLinks {
    static func youtubeURL(_ text:String) -> URL? {
        guard let c=URLComponents(string:text.trimmingCharacters(in:.whitespacesAndNewlines)),
              c.scheme?.lowercased()=="https",c.user==nil,c.password==nil,c.port==nil,
              let host=c.host?.lowercased() else { return nil }
        let parts=c.path.split(separator:"/").map(String.init)
        let id:String?
        if host=="youtu.be",parts.count==1 { id=parts[0] }
        else if ["youtube.com","www.youtube.com","m.youtube.com"].contains(host) {
            if c.path=="/watch" { id=c.queryItems?.first(where:{$0.name=="v"})?.value }
            else if parts.count==2 && ["shorts","live"].contains(parts[0]) { id=parts[1] }
            else { id=nil }
        } else { id=nil }
        guard let id=id,id.utf8.count==11,id.utf8.allSatisfy({ (65...90).contains($0) || (97...122).contains($0) || (48...57).contains($0) || $0==45 || $0==95 }) else { return nil }
        return URL(string:"https://www.youtube.com/watch?v="+id)
    }
}
