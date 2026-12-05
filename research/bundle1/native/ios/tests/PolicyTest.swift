import Foundation
@main struct PolicyTest {
    static func main() {
        precondition(LabPolicy.levelAllowed(0.05) && LabPolicy.levelAllowed(0.30))
        for bad in [-1,0,0.301,Double.nan,Double.infinity] { precondition(!LabPolicy.levelAllowed(bad)) }
        precondition(!LabPolicy.expired(now:14.99,deadline:15))
        precondition(LabPolicy.expired(now:15,deadline:15))
        precondition(LabPolicy.expired(now:Double.nan,deadline:15))
        precondition(LabPolicy.duration==15 && LabPolicy.cooldown==30)
        precondition(PrismMotion.blade(0,0)==0)
        precondition(PrismMotion.blade(800,0)>PrismMotion.blade(800,5))
        precondition(PrismMotion.core(1000)==0 && PrismMotion.word(1500)==0)
        for j in 0..<6 { precondition(PrismMotion.blade(2600,j)==1) }
        precondition(PrismMotion.word(2600)==1 && PrismMotion.phase(.nan,0,1)==0)
        precondition(abs(ProjectorGeometry.widthCM-30.99)<0.05)
        precondition(abs(ProjectorGeometry.heightCM-17.43)<0.05)
        precondition(ProjectorGeometry.horizontalFOV(20)>ProjectorGeometry.horizontalFOV(50))
        precondition(formatElapsed(-5)=="00:00" && formatElapsed(65)=="01:05" && formatElapsed(3600)=="1:00:00")
        let lens=ProjectionSettings().withMode(.lens)
        precondition(lens.mirror && lens.flip && lens.dark && lens.scaleX == -1 && lens.scaleY == -1)
        precondition(!ProjectionSettings().withMode(.wall).mirror)
        precondition(lens.withMode(.screen)==ProjectionSettings())
        precondition(ProjectionSettings(keystoneH:99).normalized().keystoneH==30)
        precondition(ProjectionSettings(margin:-5).normalized().margin==0)
        precondition(ProjectionSettings.decode(lens.encoded())==lens)
        precondition(ProjectionSettings(sharpen:999).normalized().sharpen==100 && ProjectionSettings.decode(ProjectionSettings().withMode(.wall).encoded()).sharpen==30)
        let flat=[UInt8](repeating:128,count:25*4)
        precondition(Sharpen.apply(flat,width:5,height:5,amount:80)==flat)
        var edge=[UInt8](repeating:0,count:25*4)
        for i in 0..<25{let v:UInt8=i%5<2 ? 64:192;for c in 0..<4{edge[i*4+c]=v}}
        let sharp=Sharpen.apply(edge,width:5,height:5,amount:100)
        precondition(sharp[(2*5+2)*4]>edge[(2*5+2)*4] || sharp[(2*5+1)*4]<edge[(2*5+1)*4])
        precondition(Sharpen.apply(edge,width:5,height:5,amount:0)==edge)
        precondition(ProjectionSettings(lensWarp:99).normalized().lensWarp==30 && ProjectionSettings.decode(ProjectionSettings(lensWarp:-30).encoded()).lensWarp == -30)
        precondition(LensWarp.source(0.5,-0.25,0).0==0.5 && LensWarp.source(0.8,0,30).0>0.8 && LensWarp.source(0.8,0,-30).0<0.8 && LensWarp.displayed(0.8,0,30).0<0.8)
        let warpGrid=(1...16).map{UInt8($0)}
        let warpRGBA=warpGrid.flatMap{[$0,$0,$0,UInt8(255)]}
        precondition(LensWarp.apply(warpRGBA,width:4,height:4,k:0)==warpRGBA && LensWarp.apply(warpRGBA,width:4,height:4,k:20).count==64)
        precondition(ProjectionSettings().evenness==100 && ProjectionSettings(evenness:1).normalized().evenness==20 && ProjectionSettings.decode(ProjectionSettings(evenness:60).encoded()).evenness==60)
        precondition(abs(Evenness.gain(1,100)-1)<0.0001 && abs(Evenness.gain(0,60)-0.6)<0.0001 && Evenness.gain(0,60)<=Evenness.gain(1,60))
        let evenFlat=[UInt8](repeating:192,count:16*4)
        precondition(Evenness.apply(evenFlat,width:4,height:4,ratio:100)==evenFlat && Evenness.apply(evenFlat,width:4,height:4,ratio:50)[0]<=192)
        let wallCal=ProjectionSettings().withMode(.wall)
        precondition(WallCalibration.next(wallCal,measured:20).contrast>wallCal.contrast)
        precondition(WallCalibration.next(wallCal,measured:90).brightness<wallCal.brightness)
        precondition(WallCalibration.next(wallCal,measured:50)==wallCal && WallCalibration.next(wallCal,measured:nil)==wallCal && WallCalibration.next(wallCal,measured:.nan)==wallCal)
        precondition(ProjectionSettings.decode("wall|false|false|0|0|8")==ProjectionSettings(mode:.wall,margin:8))
        precondition(ProjectionSettings(contrast:99).normalized().contrast==40 && ProjectionSettings(brightness:-99).normalized().brightness == -20)
        precondition(lens.contrast>0 && lens.brightness>0 && ProjectionSettings().contrast==0)
        let centre=StagePolicy.normalize(x:50,y:25,width:100,height:50)!
        precondition(centre.x==0.5 && centre.y==0.5)
        let corner=StagePolicy.normalize(x:-10,y:900,width:100,height:50)!
        precondition(corner.x==0 && corner.y==1)
        precondition(StagePolicy.normalize(x:1,y:1,width:0,height:50)==nil && StagePolicy.normalize(x:.nan,y:1,width:10,height:10)==nil)
        precondition(StagePolicy.showsContent(connected:true,presenting:true) && !StagePolicy.showsContent(connected:false,presenting:true) && !StagePolicy.showsContent(connected:true,presenting:false))
        precondition(StagePolicy.page(0,step:-1,count:5)==0 && StagePolicy.page(4,step:1,count:5)==4 && StagePolicy.page(2,step:1,count:5)==3 && StagePolicy.page(3,step:1,count:0)==0)
        precondition(ProjectionLabPolicy.rateAllowed(10) && !ProjectionLabPolicy.rateAllowed(40))
        precondition(abs(ProjectionLabPolicy.throwRatio(distanceCM:31)!-1.0)<0.01 && ProjectionLabPolicy.throwRatio(distanceCM:0)==nil)
        precondition(ProjectionLabPolicy.distanceCM(diopters:2.5)==40 && ProjectionLabPolicy.distanceCM(diopters:0)==nil)
        precondition(abs(ProjectionLabPolicy.angleDegrees(normalDot:1)!)<0.001 && abs(ProjectionLabPolicy.angleDegrees(normalDot:0)!-90)<0.001)
        precondition(abs(ProjectionLabPolicy.elevationDegrees(gravityZ:0,magnitude:9.8)!)<0.001 && abs(ProjectionLabPolicy.elevationDegrees(gravityZ:9.8,magnitude:9.8)!+90)<0.001)
        precondition(ProjectionLabPolicy.brightness([255,255])==100 && ProjectionLabPolicy.brightness([])==nil)
        precondition(ProjectionLabPolicy.sharpness([0,0,0,0],width:2,height:2)==0 && ProjectionLabPolicy.sharpness([0,255,255,0],width:2,height:2)!>90)
        precondition(ProjectionLabPolicy.flashes([0,0,50,50,0,0,50,0,50,0])==3 && ProjectionLabPolicy.flashes([10,10.5,10])==0)
        precondition(ProjectionLabPolicy.observedRate(flashes:10,seconds:2)==5)
        precondition(ProjectionSettings.decode("garbage")==ProjectionSettings() && ProjectionSettings.decode(nil)==ProjectionSettings())
        let expected="https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        for input in [expected,"https://youtu.be/dQw4w9WgXcQ?si=abc","https://www.youtube.com/shorts/dQw4w9WgXcQ"] {
            precondition(VideoLinks.youtubeURL(input)?.absoluteString==expected)
        }
        for input in ["http://youtu.be/dQw4w9WgXcQ","https://youtube.com.evil.test/watch?v=dQw4w9WgXcQ","https://user@youtube.com/watch?v=dQw4w9WgXcQ","https://youtu.be/abc","https://www.youtube.com:444/watch?v=dQw4w9WgXcQ"] {
            precondition(VideoLinks.youtubeURL(input)==nil)
        }
        for ext in ["PDF","ppt","pptx","pps","ppsx","doc","docx","xls","xlsx","csv","odt","odp","ods","txt","rtf","md"] { precondition(DocumentPolicy.supports(ext)) }
        for ext in ["exe","html","zip","js",""] { precondition(!DocumentPolicy.supports(ext)) }
        precondition(DocumentPolicy.label("pptx")=="Presentation" && DocumentPolicy.label("XLSX")=="Spreadsheet")
        precondition(PlaybackPolicy.nextIndex(count:3,current:0,direction:1,repeatMode:"Off",automatic:false)==1)
        precondition(PlaybackPolicy.nextIndex(count:3,current:2,direction:1,repeatMode:"Off",automatic:true)==nil)
        precondition(PlaybackPolicy.nextIndex(count:3,current:2,direction:1,repeatMode:"All",automatic:true)==0)
        precondition(PlaybackPolicy.nextIndex(count:3,current:1,direction:1,repeatMode:"One",automatic:true)==1)
        precondition(PlaybackPolicy.nextIndex(count:3,current:1,direction:-1,repeatMode:"One",automatic:false)==0)
        precondition(PlaybackPolicy.duration(0)==1 && PlaybackPolicy.duration(4000)==3600)
        precondition(PlaybackPolicy.visualNames.count==12 && PlaybackPolicy.audioExtensions.contains("mp3"))
        precondition(!PlaybackPreferences().automatic)
        let group=PlaybackPolicy.queueGroup
        precondition(group("photo","jpg")==group("photo","png"))
        precondition(group("audio","mp3")==group("audio","wav"))
        precondition(group("video","mp4")==group("video","mov"))
        precondition(group("document","PDF")==group("document","pdf"))
        precondition(group("document","doc") != group("document","docx"))
        precondition(group("document","ppt") != group("document","pptx"))
        let imported=[("photo","jpg"),("audio","mp3"),("document","PDF"),("video","mp4"),("photo","png"),("document","docx"),("audio","wav"),("document","pdf"),("video","mov"),("document","pptx"),("document","DOCX"),("youtube",""),("document","pptx")]
        var groups:[String]=[]
        var ids:[Int]=[]
        for (id,entry) in imported.enumerated(){
            let key=group(entry.0,entry.1),index=PlaybackPolicy.insertionIndex(groups:groups,incoming:key)
            groups.insert(key,at:index);ids.insert(id,at:index)
        }
        precondition(ids == [0,4,1,6,2,7,3,8,5,10,9,12,11])
        precondition(PlaybackPolicy.insertionIndex(groups:[],incoming:"photo")==0)
        precondition(PlaybackPolicy.insertionIndex(groups:["photo","audio","photo","video"],incoming:"photo")==3)
        precondition(PlaybackPolicy.insertionIndex(groups:["photo","audio"],incoming:"document:pdf")==2)
        let ordered=["photo","audio","pdf","video"]
        precondition(PlaybackPolicy.presentationStart(ids:ordered,confirmed:"video",cursor:"photo")==3)
        precondition(PlaybackPolicy.presentationStart(ids:ordered,confirmed:nil,cursor:"photo")==0)
        precondition(PlaybackPolicy.presentationStart(ids:ordered,confirmed:"removed",cursor:"audio")==1)
        precondition(PlaybackPolicy.presentationStart(ids:ordered,confirmed:nil,cursor:nil)==0)
        precondition(PlaybackPolicy.presentationStart(ids:["audio","photo"],confirmed:nil,cursor:nil)==0)
        precondition(PlaybackPolicy.presentationStart(ids:[String](),confirmed:"removed",cursor:nil)==nil)
        precondition(!PlaybackPolicy.canPresent(id:"video",queued:ordered,previewed:Set(["photo"])))
        precondition(PlaybackPolicy.canPresent(id:"video",queued:ordered,previewed:Set(["photo","video"])))
        precondition(!PlaybackPolicy.canPresent(id:"removed",queued:ordered,previewed:Set(["removed"])))
        precondition(!PlaybackPolicy.canPresent(id:"video",queued:ordered,previewed:Set<String>()))
        let mixed=["photo","audio","photo","document:pdf","audio","document:docx","document:pdf","photo"]
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:0,repeatMode:"Off",shuffle:false)==2)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:2,repeatMode:"Off",shuffle:false)==7)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:7,repeatMode:"Off",shuffle:false)==nil)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:7,repeatMode:"All",shuffle:false)==0)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:3,repeatMode:"Off",shuffle:false)==6)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:5,repeatMode:"Off",shuffle:false)==nil)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:4,repeatMode:"One",shuffle:true)==4)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:0,repeatMode:"Off",shuffle:true,visited:Set([0,7]))==2)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:2,repeatMode:"Off",shuffle:true,visited:Set([0,2,7]))==nil)
        precondition(PlaybackPolicy.groupNext(groups:mixed,current:2,repeatMode:"All",shuffle:true,visited:Set([0,2,7])).map{[0,7].contains($0)}==true)
        for style in ["None","Crossfade","Slide","Dissolve","Zoom","3D","invalid"]{
            for progress in [0.0,0.25,0.5,1.0,-1,2,Double.nan]{
                let f=PresentationMotion.frame(style,progress,reduced:false)
                precondition((0...1).contains(f.opacity) && (0.9...1).contains(f.scale))
                let r=PresentationMotion.frame(style,progress,reduced:true)
                precondition(r.opacity==1 && r.offset==0 && r.rotation==0 && r.scale==1)
            }
        }
        precondition(PresentationMotion.sleepSeconds(-1)==0 && PresentationMotion.sleepSeconds(15)==900 && PresentationMotion.sleepSeconds(999)==10800)
        precondition(AudioEqualizerPolicy.gains([9,-18,Double.nan,1]) == [6,-12,0])
        precondition(AudioEqualizerPolicy.gains([]) == [0,0,0])
        precondition(AudioEqualizerPolicy.headroom([6,-4,3]) == -9)
        precondition(AudioEqualizerPolicy.headroom([-2,-4,-6]) == 0)
        var oldPreferences=PlaybackPreferences()
        oldPreferences.automatic=true;oldPreferences.duration=23
        let oldData=try! JSONEncoder().encode(oldPreferences)
        precondition((try! JSONDecoder().decode(PlaybackPreferences.self,from:oldData)).eqGains == [0,0,0])
        oldPreferences.equalizer=[6,-4,3]
        let encoded=try! JSONEncoder().encode(oldPreferences)
        let restored=try! JSONDecoder().decode(PlaybackPreferences.self,from:encoded)
        precondition(restored.eqGains == [6,-4,3] && restored.automatic && restored.duration==23)
        precondition(Set((0..<324).map{PresentationMotion.dissolveThreshold($0)}).count==324)
        precondition(PresentationMotion.outgoingOpacity("Crossfade",0.5,reduced:false)==1)
        precondition(PresentationMotion.outgoingOpacity("Dissolve",0.5,reduced:false)==1)
        precondition(PresentationMotion.outgoingOpacity("Crossfade",1,reduced:false)==0)
        precondition(PresentationMotion.outgoingOpacity("Crossfade",0.5,reduced:true)==0)
        precondition(PresentationMotion.outgoingOpacity("Slide",0.5,reduced:false)==0)
        var motion=ReactiveAudioMotion()
        motion.ingest(bass:1,mid:0.8,high:0.6,amplitude:0.7)
        for _ in 0..<8{motion.tick(0.067)}
        precondition(motion.energy>0 && motion.lift>0 && motion.spark>0 && motion.angle>0 && motion.pulse>0)
        motion.ingest(bass:Double.nan,mid:-4,high:Double.infinity,amplitude:0)
        for _ in 0..<100{motion.tick(0.067)}
        precondition(motion.energy<0.001 && motion.spark<0.001 && motion.pulse<0.001)
        precondition(ReactiveAudioMotion.bounded(10)==1 && ReactiveAudioMotion.bounded(Double.nan)==0)
        precondition(GlowPolicy.zones(gapCM:2).cols==5 && GlowPolicy.zones(gapCM:2).rows==3 && GlowPolicy.zones(gapCM:10).cols==1 && GlowPolicy.zones(gapCM:0).cols>=1)
        precondition(GlowPolicy.zones(gapCM:1).cols>GlowPolicy.zones(gapCM:3).cols)
        let arrow=GlowPolicy.cells(GlowPolicy.pictures[0].rows,cols:10,rows:5)
        precondition(arrow.count==50 && arrow[22]==1 && arrow[0]==0 && GlowPolicy.cells(["#."],cols:0,rows:1).isEmpty)
        precondition(GlowPolicy.cells(["##","##"],cols:1,rows:1)==[1])
        let sharp:[[Double]]=(0..<4).map{r in (0..<4).map{$0==r ? 40:0}}
        precondition(GlowPolicy.separation(sharp)! > 0.9)
        let blob:[[Double]]=[[10,10,10,10],[10,10,10,10],[10,10,10,10],[10,10,10,10]]
        precondition(GlowPolicy.separation(blob)! < 0.05 && GlowPolicy.separation([[0.1,0,0,0],[0,0,0,0],[0,0,0,0],[0,0,0,0]])==nil)
        precondition(GlowPolicy.verdict(separation:0.8)=="Zones resolved" && GlowPolicy.verdict(separation:0.4)=="Blurry but distinguishable" && GlowPolicy.verdict(separation:0.1)=="One blob")
        let identity:[[Double]]=(0..<4).map{r in (0..<4).map{$0==r ? 50:0}}
        precondition(GlowPolicy.effectiveRank(identity)==4 && GlowPolicy.effectiveRank(blob)==1 && GlowPolicy.effectiveRank([[0,0],[0,0]])==0)
        let sv=GlowPolicy.singularValues([[3,0],[0,1]])
        precondition(abs(sv[0]-3)<1e-9 && abs(sv[1]-1)<1e-9)
        precondition(GlowPolicy.regionMeans([1,1,3,3,1,1,3,3,5,5,7,7,5,5,7,7],width:4,height:4)! == [1,3,5,7])
        let flat=[Double](repeating:0,count:64)
        var lit=flat
        for y in 0..<8{for x in 0..<8{let rho=max(abs(Double(x)-3.5),abs(Double(y)-3.5))/3.5;lit[y*8+x]=200*(1-0.4*rho*rho)}}
        let ratio=GlowPolicy.edgeRatio(lit,baseline:flat,width:8,height:8)!
        precondition(ratio>0.55 && ratio<0.8 && GlowPolicy.edgeRatio(flat,baseline:flat,width:8,height:8)==nil)
        precondition(abs(GlowPolicy.evenGain(rho:1,edgeRatio:0.6)-1)<1e-9 && abs(GlowPolicy.evenGain(rho:0,edgeRatio:0.6)-0.6)<1e-9 && GlowPolicy.evenGain(rho:0.5,edgeRatio:Double.nan)==1)
        let kept=GlowPolicy.lightKept(edgeRatio:0.6)
        precondition(kept>0.6 && kept<1 && GlowPolicy.lightKept(edgeRatio:1)==1)
        print("Swift safety, brand, document, playback and queue policy assertions passed")
    }
}
