import SwiftUI
import AVFoundation
import AVKit
import ImageIO
import UIKit

struct PlaybackTransport:View{
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    var toggle=true
    var ready=true
    var body:some View{
        HStack(spacing:24){
            Button{library.advance(-1)}label:{Image(systemName:"backward.end.fill").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Previous file")
            if toggle{Button{library.playing.toggle()}label:{Image(systemName:library.playing ? "pause.fill":"play.fill").font(.title2).frame(width:56,height:56).background(.primary.opacity(0.1),in:Circle())}.accessibilityLabel(library.playing ? "Pause":"Play").disabled(library.automaticPreparing || library.pendingNext != nil || !ready)}
            Button{library.advance(1)}label:{Image(systemName:"forward.end.fill").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Next file")
        }.buttonStyle(.plain).frame(maxWidth:.infinity)
    }
}
struct PlaybackPreferencesSheet:View{
    @ObservedObject var library:StudioLibrary
    let kind:MediaKind
    var item:StudioItem?
    var equalizerOnly:Bool
    @State var value:PlaybackPreferences
    @Environment(\.dismiss) private var dismiss
    init(library:StudioLibrary,kind:MediaKind,item:StudioItem?=nil,equalizerOnly:Bool=false){
        self.library=library;self.kind=kind;self.item=item;self.equalizerOnly=equalizerOnly
        _value=State(initialValue:item.map{library.preferences($0)} ?? library.global(kind))
    }
    var body:some View{
        NavigationStack{
            Form{
                if !equalizerOnly{Section("Advancement"){
                    Toggle("Automatic advancement",isOn:$value.automatic)
                    if value.automatic && (kind == .photo || kind == .document){
                        HStack{Text("Duration (seconds)");TextField("Seconds",value:$value.duration,format:.number).keyboardType(.decimalPad).multilineTextAlignment(.trailing)}
                        Stepper("Display duration: \(Int(PlaybackPolicy.duration(value.duration))) s",value:$value.duration,in:1...3600,step:1)
                    }
                    Picker("Repeat",selection:$value.repeatMode){ForEach(["Off","One","All"],id:\.self){Text($0)}}
                    Toggle("Shuffle",isOn:$value.shuffle)
                }
                if kind == .photo || kind == .document{
                    Section("Appearance"){Picker("Transition",selection:$value.transition){ForEach(["None","Crossfade","Slide","Dissolve","Zoom","3D"],id:\.self){Text($0)}}}
                }
                if kind == .video || kind == .audio{
                    Section("Playback"){Picker("Speed",selection:$value.speed){ForEach([0.5,0.75,1.0,1.25,1.5,2.0],id:\.self){Text("\($0.formatted())×").tag($0)}}}
                }
                }
                if kind == .audio{
                    Section("Equaliser"){
                        ForEach(0..<3,id:\.self){band in
                            VStack(alignment:.leading){
                                Text("\(AudioEqualizerPolicy.labels[band]) · \(Int(value.eqGains[band])) dB")
                                Slider(value:Binding(get:{value.eqGains[band]},set:{gain in var values=value.eqGains;values[band]=gain;value.equalizer=values}),in:-12...6,step:1){Text(AudioEqualizerPolicy.labels[band])}
                            }
                        }
                        Button("Flat"){value.equalizer=[0,0,0]}
                        Text("Applied to supported local audio files. Boosts reserve output headroom.").font(.caption).foregroundStyle(.secondary)
                    }
                    if !equalizerOnly{Section("Visuals"){
                        Picker("Environment",selection:$value.visual){ForEach(PlaybackPolicy.visualNames.indices,id:\.self){Text(PlaybackPolicy.visualNames[$0]).tag($0)}}
                        Toggle("Rotate visuals automatically",isOn:$value.rotateVisuals)
                        Slider(value:$value.visualIntensity,in:0...1){Text("Intensity")}
                        Picker("Palette",selection:$value.palette){Text("Original").tag(0);Text("Glacier").tag(1);Text("Ember").tag(2);Text("Violet").tag(3)}
                        Toggle("Auto-hide controls",isOn:$value.autoHide)
                    }}
                }
                if let item=item,!equalizerOnly{Button("Restore global defaults"){library.reset(item);value=library.global(kind);dismiss()}}
            }.navigationTitle(equalizerOnly ? "Equaliser":kind == .photo ? "Image playback":kind.rawValue.capitalized+" playback")
            .toolbar{ToolbarItem(placement:.confirmationAction){Button("Done"){value.duration=PlaybackPolicy.duration(value.duration);library.save(value,kind:kind,item:item);dismiss()}}}
        }
    }
}
struct GlobalPlaybackSettings:View{
    @ObservedObject var library:StudioLibrary
    @State private var category:MediaKind?
    var body:some View{
        VStack(alignment:.leading,spacing:12){
            ForEach([MediaKind.photo,.document,.video,.audio],id:\.self){kind in
                Button{category=kind}label:{
                    HStack{Label(kind == .photo ? "Images":kind == .audio ? "Audio":kind.rawValue.capitalized+"s",systemImage:kind == .photo ? "photo":kind == .document ? "doc":kind == .video ? "film":"waveform");Spacer();Image(systemName:"chevron.right").font(.caption)}
                }.frame(minHeight:44).buttonStyle(.plain)
                if kind != .audio{Divider()}
            }
        }.sheet(isPresented:Binding(get:{category != nil},set:{if !$0{category=nil}})){if let category=category{PlaybackPreferencesSheet(library:library,kind:category)}}
    }
}
struct NextPresentationChoice:View{
    @ObservedObject var library:StudioLibrary
    var body:some View{
        VStack(alignment:.leading,spacing:10){
            if let item=library.pendingNext{
                Text("Preview this content?").font(.headline)
                Text(item.name).font(.subheadline)
                HStack(spacing:12){
                    Button{library.previewOnly()}label:{Label("Preview",systemImage:"eye").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(StudioPrimaryButtonStyle())
                    Button("Cancel"){library.cancelSelection()}.frame(minWidth:44,minHeight:44).buttonStyle(.bordered)
                }
            }else if let item=library.selected,library.confirmedNext?.id != item.id{
                Button{library.confirmNext()}label:{Label("Present next",systemImage:"arrow.right.circle").frame(maxWidth:.infinity,minHeight:44)}
                    .buttonStyle(StudioPrimaryButtonStyle()).disabled(!library.isPreviewed(item))
                if !library.isPreviewed(item){Text("Preview must be available before presentation.").font(.caption).foregroundStyle(.secondary)}
            }
            if library.pendingNext==nil,let item=library.confirmedNext{
                HStack{
                    Label("Next: \(item.name)",systemImage:"checkmark.circle.fill").font(.subheadline).fixedSize(horizontal:false,vertical:true)
                    Spacer(minLength:4)
                    Button("Clear"){library.cancelNext()}.frame(minHeight:44).accessibilityLabel("Clear next presentation override")
                }
                Text("Your saved queue order is unchanged.").font(.caption).foregroundStyle(.secondary)
            }
        }
    }
}
struct QueueList:View{
    @ObservedObject var library:StudioLibrary
    var onOpen:(()->Void)?=nil
    @State private var removal:StudioItem?
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var editTick=0
    var body:some View{
        VStack(alignment:.leading,spacing:8){
            if !library.items.isEmpty{
                HStack{
                    Text("\(library.items.count) \(library.items.count == 1 ? "item":"items")").font(.caption).foregroundStyle(.secondary)
                    Spacer()
                    Text("Playback order").font(.caption).foregroundStyle(.secondary)
                }
            }
            ForEach(Array(library.items.enumerated()),id:\.element.id){index,item in
                VStack(alignment:.leading,spacing:4){
                    Button{
                        editTick+=1;library.select(item);onOpen?()
                    }label:{
                        HStack(spacing:10){
                            Text(String(format:"%02d",index+1)).font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                            Image(systemName:item.kind == .photo ? "photo":item.kind == .audio ? "waveform":item.kind == .document ? "doc.text":"play.rectangle").font(.title3).foregroundStyle(.tint).accessibilityHidden(true)
                            VStack(alignment:.leading,spacing:4){
                                Text(item.name).font(.subheadline.weight(.medium)).fixedSize(horizontal:false,vertical:true)
                                Text(library.confirmedNext?.id == item.id ? "Present next":library.selected?.id == item.id ? "Previewing":item.kind == .youtube ? "YouTube link":item.kind.rawValue.capitalized).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer(minLength:0)
                            Image(systemName:"chevron.right").font(.caption).foregroundStyle(.secondary).accessibilityHidden(true)
                        }.frame(minHeight:44)
                    }.buttonStyle(.plain)
                    .accessibilityLabel("\(item.name), position \(index+1) of \(library.items.count)")
                    .accessibilityAddTraits(library.selected?.id == item.id ? .isSelected:[])
                    Divider()
                    HStack(spacing:8){
                        Button{library.move(item,-1);editTick+=1}label:{Label("Up",systemImage:"arrow.up").frame(minWidth:44,minHeight:44)}
                            .disabled(index==0).accessibilityLabel("Move \(item.name) up")
                        Button{library.move(item,1);editTick+=1}label:{Label("Down",systemImage:"arrow.down").frame(minWidth:44,minHeight:44)}
                            .disabled(index+1==library.items.count).accessibilityLabel("Move \(item.name) down")
                        Spacer(minLength:0)
                        Button(role:.destructive){removal=item}label:{Image(systemName:"trash").frame(width:44,height:44)}
                            .accessibilityLabel("Remove \(item.name)")
                    }.font(.subheadline).buttonStyle(.plain)
                }.padding(.horizontal,12).padding(.vertical,4)
                    .background(.thinMaterial,in:RoundedRectangle(cornerRadius:SkimeTokens.radiusControl))
                    .overlay(RoundedRectangle(cornerRadius:SkimeTokens.radiusControl).strokeBorder(.primary.opacity(0.12)))
            }
        }.animation(reduced ? nil:.spring(response:0.32,dampingFraction:0.86),value:library.items.map(\.id))
        .sensoryFeedback(.selection,trigger:editTick)
        .confirmationDialog("Remove from Skime?",isPresented:Binding(get:{removal != nil},set:{if !$0{removal=nil}}),titleVisibility:.visible,presenting:removal){item in
            Button("Remove",role:.destructive){library.remove(item);removal=nil}
            Button("Cancel",role:.cancel){removal=nil}
        }message:{item in Text("Remove \(item.name) from the queue and library. Your original file is not deleted.")}
    }
}
enum StudioSnapshot{
    case image(UIImage),text(String)
}
struct StudioEntrance:ViewModifier{
    let style:String
    let identity:String
    var outgoing:StudioSnapshot?=nil
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var progress=0.0
    @ViewBuilder private var previous:some View{
        if let outgoing=outgoing{
            switch outgoing{
            case .image(let image):Image(uiImage:image).resizable().scaledToFit()
            case .text(let text):Text(text).font(.body.monospaced()).frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.topLeading).padding(10)
            }
        }
    }
    func body(content:Content)->some View{
        let frame=PresentationMotion.frame(style,progress,reduced:reduced)
        let oldOpacity=PresentationMotion.outgoingOpacity(style,progress,reduced:reduced)
        content.background((style=="Crossfade" || style=="Dissolve") ? Color(uiColor:.secondarySystemBackground):Color.clear).opacity(style=="Dissolve" ? 1:frame.opacity).offset(x:frame.offset).scaleEffect(frame.scale)
            .rotation3DEffect(.degrees(frame.rotation),axis:(x:0,y:1,z:0),perspective:0.45)
            .mask{
                if style=="Dissolve" && !reduced && progress<1{
                    Canvas{context,size in
                        for index in 0..<324 where PresentationMotion.dissolveThreshold(index)<progress{
                            let w=size.width/18,h=size.height/18
                            context.fill(Path(CGRect(x:Double(index%18)*w,y:Double(index/18)*h,width:w+0.5,height:h+0.5)),with:.color(.white))
                        }
                    }
                }else{Rectangle()}
            }
            .background{
                if outgoing != nil && oldOpacity>0{
                    GeometryReader{proxy in previous.frame(width:proxy.size.width,height:proxy.size.height).background(Color(uiColor:.secondarySystemBackground)).clipped().opacity(oldOpacity).accessibilityHidden(true).allowsHitTesting(false)}
                }
            }
            .clipped()
            .task(id:identity+"-"+String(reduced)){
                guard !reduced,style != "None" else{progress=1;return}
                #if targetEnvironment(simulator)
                if PreviewRoute.fixture?.hasPrefix("transition-")==true,outgoing != nil{progress=0.5;return}
                #endif
                progress=0
                for step in 1...20{
                    do{try await Task.sleep(for:.milliseconds(16))}catch{return}
                    progress=Double(step)/20
                }
            }
    }
}
// Applies the still-image sharpen to a UIImage through RGBA bytes; returns nil when it cannot.
func sharpenedImage(_ image:UIImage,amount:Int,warp:Int=0,evenness:Int=100)->UIImage?{
    guard let cg=image.cgImage else{return nil}
    let w=cg.width,h=cg.height
    var bytes=[UInt8](repeating:0,count:w*h*4)
    let space=CGColorSpaceCreateDeviceRGB()
    let info=CGImageAlphaInfo.premultipliedLast.rawValue
    guard let ctx=CGContext(data:&bytes,width:w,height:h,bitsPerComponent:8,bytesPerRow:w*4,space:space,bitmapInfo:info) else{return nil}
    ctx.draw(cg,in:CGRect(x:0,y:0,width:w,height:h))
    var result=Evenness.apply(LensWarp.apply(Sharpen.apply(bytes,width:w,height:h,amount:amount),width:w,height:h,k:warp),width:w,height:h,ratio:evenness)
    guard let out=CGContext(data:&result,width:w,height:h,bitsPerComponent:8,bytesPerRow:w*4,space:space,bitmapInfo:info),let made=out.makeImage() else{return nil}
    return UIImage(cgImage:made,scale:image.scale,orientation:image.imageOrientation)
}

struct ImagePresentation:View{
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    let url:URL
    var fullScreen=false
    var stage=false
    @Environment(\.scenePhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var preferences=false
    @State private var zoom=1.0
    @State private var rotation=0.0
    @State private var offset=CGSize.zero
    @State private var savedOffset=CGSize.zero
    @State private var image:UIImage?
    @State private var sharpened:UIImage?
    @State private var outgoing:StudioSnapshot?
    var body:some View{
        let p=library.preferences(item)
        VStack(spacing:12){
            if let image=image{
                GeometryReader{proxy in
                    Image(uiImage:sharpened ?? image).resizable().scaledToFit().frame(width:proxy.size.width,height:proxy.size.height)
                        .scaleEffect(zoom).rotationEffect(.degrees(rotation)).offset(offset)
                        .gesture(MagnifyGesture().onChanged{zoom=min(4,max(1,$0.magnification))})
                        .simultaneousGesture(DragGesture().onChanged{v in if zoom>1{offset=CGSize(width:savedOffset.width+v.translation.width,height:savedOffset.height+v.translation.height)}}.onEnded{_ in savedOffset=offset})
                        .accessibilityLabel(item.name)
                }.frame(minHeight:200,maxHeight:fullScreen ? .infinity:300).clipped().modifier(StudioEntrance(style:p.transition,identity:item.id.uuidString+"-"+String(library.restart),outgoing:outgoing))
            }else{Text("Image loading or unavailable").padding()}
            if !stage{
            HStack{
                Text(p.automatic ? "\(Int(p.duration)) s / image":"Manual playback").font(.caption).foregroundStyle(.secondary)
                Spacer()
                Button{preferences=true}label:{Image(systemName:"slider.horizontal.3").frame(width:44,height:44)}.accessibilityLabel("Image playback preferences")
            }
            PlaybackTransport(library:library,item:item,toggle:p.automatic,ready:image != nil)
            HStack{
                Button{zoom=min(4,zoom+0.25)}label:{Label("Zoom",systemImage:"plus.magnifyingglass")}
                Spacer()
                Button{rotation=(rotation+90).truncatingRemainder(dividingBy:360)}label:{Label("Rotate",systemImage:"rotate.right")}
                Spacer()
                Button{zoom=1;rotation=0;offset = .zero;savedOffset = .zero}label:{Text("Reset")}
            }.font(.caption).buttonStyle(.bordered)
            }
        }.task(id:url){
            if let source=CGImageSourceCreateWithURL(url as CFURL,nil),let img=CGImageSourceCreateThumbnailAtIndex(source,0,[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:2000] as CFDictionary){let decoded=UIImage(cgImage:img);outgoing=library.recordVisual(key:item.id.uuidString+"-image",snapshot:.image(decoded));image=decoded;library.markPreviewed(item)}else{library.previewFailed(item)}
        }
        .sheet(isPresented:$preferences){PlaybackPreferencesSheet(library:library,kind:item.kind,item:item).presentationDetents([.medium,.large])}
        .task(id:"\(library.playing)-\(p.automatic)-\(p.duration)-\(phase)-\(preferences)"){
            guard library.playing,p.automatic,phase == .active,!preferences else{return}
            do{try await Task.sleep(for:.seconds(PlaybackPolicy.duration(p.duration)))}catch{return}
            if !Task.isCancelled && library.selected?.id==item.id{library.advance(1,automatic:true)}
        }
        .onChange(of:phase){_,new in if new != .active{library.playing=false}}
    }
}
// Display-only surface. All playback commands pass through Skime's transport.
private final class StudioPlayerSurface:UIView{
    override class var layerClass:AnyClass{AVPlayerLayer.self}
    var playerLayer:AVPlayerLayer{layer as! AVPlayerLayer}
}
private struct StudioVideoSurface:UIViewRepresentable{
    let player:AVPlayer
    func makeUIView(context:Context)->StudioPlayerSurface{
        let view=StudioPlayerSurface()
        view.backgroundColor = .black
        view.playerLayer.videoGravity = .resizeAspect
        view.playerLayer.player=player
        return view
    }
    func updateUIView(_ view:StudioPlayerSurface,context:Context){if view.playerLayer.player !== player{view.playerLayer.player=player}}
    static func dismantleUIView(_ view:StudioPlayerSurface,coordinator:()){view.playerLayer.player=nil}
}
// One local audio signal path: player node -> EQ -> time pitch -> mixer.
@MainActor private final class StudioEqualizedAudio{
    let engine=AVAudioEngine()
    let node=AVAudioPlayerNode()
    let equalizer=AVAudioUnitEQ(numberOfBands:3)
    let pitch=AVAudioUnitTimePitch()
    let file:AVAudioFile
    let sampleRate:Double
    let length:Double
    private var generation=0
    private var scheduled=false
    private var anchor=0.0
    private var saved=0.0
    var onEnd:(()->Void)?
    init(url:URL)throws{
        file=try AVAudioFile(forReading:url)
        let format=file.processingFormat
        sampleRate=format.sampleRate
        guard sampleRate>=8000,sampleRate<=192000,format.channelCount>=1,format.channelCount<=2,file.length>0,file.length<=Int64(UInt32.max) else{throw StudioError.unsupported}
        length=Double(file.length)/sampleRate
        engine.attach(node);engine.attach(equalizer);engine.attach(pitch)
        engine.connect(node,to:equalizer,format:format)
        engine.connect(equalizer,to:pitch,format:format)
        engine.connect(pitch,to:engine.mainMixerNode,format:format)
        let frequencies:[Float]=[125,1000,6000]
        let types:[AVAudioUnitEQFilterType]=[.lowShelf,.parametric,.highShelf]
        for index in 0..<3{
            let band=equalizer.bands[index]
            band.filterType=types[index];band.frequency=min(frequencies[index],Float(sampleRate*0.42));band.bandwidth=1;band.gain=0;band.bypass=false
        }
    }
    func configure(gains:[Double],speed:Double,volume:Double,muted:Bool){
        let values=AudioEqualizerPolicy.gains(gains)
        equalizer.globalGain=Float(AudioEqualizerPolicy.headroom(values))
        for index in 0..<3{equalizer.bands[index].gain=Float(values[index])}
        pitch.rate=Float(min(2,max(0.5,speed)))
        node.volume=muted ? 0:Float(min(1,max(0,volume)))
    }
    var position:Double{
        if node.isPlaying,let time=node.lastRenderTime,let pt=node.playerTime(forNodeTime:time),pt.sampleRate>0{
            return min(length,max(0,anchor+Double(pt.sampleTime)/pt.sampleRate))
        }
        return saved
    }
    private func schedule(_ seconds:Double){
        generation+=1
        let token=generation
        node.stop();scheduled=false
        let start=AVAudioFramePosition(min(Double(file.length-1),max(0,seconds*sampleRate)))
        anchor=Double(start)/sampleRate;saved=anchor
        let count=AVAudioFrameCount(file.length-start)
        node.scheduleSegment(file,startingFrame:start,frameCount:count,at:nil,completionCallbackType:.dataPlayedBack){[weak self] _ in
            Task{@MainActor [weak self] in
                guard let self=self,self.generation==token,self.scheduled else{return}
                self.generation+=1;self.scheduled=false;self.node.stop();self.saved=0
                self.onEnd?()
            }
        }
        scheduled=true
    }
    func play()throws{
        if !engine.isRunning{
            let session=AVAudioSession.sharedInstance()
            try session.setCategory(.playback,mode:.default)
            try session.setActive(true)
            engine.prepare()
            try engine.start()
        }
        if !scheduled{schedule(saved)}
        if !node.isPlaying{node.play()}
    }
    func pause(){if node.isPlaying{saved=position;node.pause()}}
    func seek(_ seconds:Double,playing:Bool)throws{
        schedule(seconds)
        if playing{try play()}
    }
    func dispose(){
        generation+=1;scheduled=false;onEnd=nil;node.stop();engine.stop()
    }
}
struct NativeMediaPresentation:View{
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    let url:URL
    var fullScreen=false
    var stage=false
    @State private var player:AVPlayer
    @State private var position=0.0
    @State private var length=0.0
    @State private var volume=1.0
    @State private var muted=false
    @State private var ready=false
    @State private var preferences=false
    @State private var equalizerOnly=false
    @State private var controls=true
    @State private var playbackFailed=false
    @State private var levels=AudioSpectrum.silent
    @State private var mediaTitle=""
    @State private var artist=""
    @State private var artwork:UIImage?
    @State private var eqAudio:StudioEqualizedAudio?
    @State private var audioSetup=false
    @Environment(\.scenePhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduced
    init(library:StudioLibrary,item:StudioItem,url:URL,fullScreen:Bool=false,stage:Bool=false){
        self.library=library;self.item=item;self.url=url;self.fullScreen=fullScreen;self.stage=stage
        // Keep a single empty player; attach a source only for video or an explicit audio fallback.
        _player=State(initialValue:AVPlayer())
        #if targetEnvironment(simulator)
        _preferences=State(initialValue:PreviewRoute.fixture=="audio-eq")
        _equalizerOnly=State(initialValue:PreviewRoute.fixture=="audio-eq")
        #endif
    }
    private func seek(_ value:Double){
        position=min(length,max(0,value))
        if let audio=eqAudio{do{try audio.seek(position,playing:library.playing && phase == .active)}catch{playbackFailed=true;library.playing=false;library.previewFailed(item)}}
        else{player.seek(to:CMTime(seconds:position,preferredTimescale:600))}
    }
    private var prefs:PlaybackPreferences{library.preferences(item)}
    private var isAudio:Bool{item.kind == .audio}
    private func time(_ value:Double)->String {let s=Int(max(0,value.isFinite ? min(value,999999):0));return String(format:"%02d:%02d",s/60,s%60)}
    private struct PlaybackTaskKey:Equatable{
        let playing:Bool
        let ready:Bool
        let audioSetup:Bool
        let preparing:Bool
        let phase:ScenePhase
        let gains:[Double]
        let speed:Double
        let volume:Double
        let muted:Bool
    }
    private var playbackTaskKey:PlaybackTaskKey{
        PlaybackTaskKey(playing:library.playing,ready:ready,audioSetup:audioSetup,preparing:library.automaticPreparing,phase:phase,gains:prefs.eqGains,speed:prefs.speed,volume:volume,muted:muted)
    }
    private var transport:some View{
        VStack(spacing:8){
            HStack{
                if let artwork=artwork,isAudio{Image(uiImage:artwork).resizable().scaledToFill().frame(width:40,height:40).clipShape(RoundedRectangle(cornerRadius:7)).accessibilityHidden(true)}
                VStack(alignment:.leading){Text(mediaTitle.isEmpty ? item.name:mediaTitle).font(.headline).lineLimit(2);if !artist.isEmpty{Text(artist).font(.caption).lineLimit(1)}}
                Spacer();Button{equalizerOnly=false;preferences=true}label:{Image(systemName:isAudio ? "sparkles":"slider.horizontal.3").frame(width:44,height:44)}.accessibilityLabel(isAudio ? "Audio and visual preferences":"Video playback preferences")}
            Slider(value:Binding(get:{position},set:{seek($0)}),in:0...max(1,length)).disabled(length<=0).accessibilityLabel("Playback position")
            HStack{Text(time(position));Spacer();Text(time(length))}.font(.caption.monospacedDigit())
            PlaybackTransport(library:library,item:item,ready:ready)
            HStack{
                Button{seek(position-10)}label:{Image(systemName:"gobackward.10").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Back ten seconds")
                Button{muted.toggle()}label:{Image(systemName:muted ? "speaker.slash.fill":"speaker.wave.2.fill").frame(minWidth:44,minHeight:44)}.accessibilityLabel(muted ? "Unmute":"Mute")
                Slider(value:$volume,in:0...1){Text("Volume")}.accessibilityLabel("Volume")
                Button{seek(position+10)}label:{Image(systemName:"goforward.10").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Forward ten seconds")
            }
            if isAudio{
                ViewThatFits(in:.horizontal){
                    HStack(spacing:12){equalizerAction;sleepAction}
                    VStack(spacing:4){equalizerAction;sleepAction}
                }
            }
            if playbackFailed{Text("This file cannot be played by the device decoder.").font(.caption)}
        }.padding(14)
    }
    private var equalizerAction:some View{
        Button{equalizerOnly=true;preferences=true}label:{Label(audioSetup && eqAudio == nil ? "EQ unavailable":"Equaliser",systemImage:"slider.vertical.3").frame(minHeight:44)}
            .buttonStyle(.plain).foregroundStyle(.white).disabled(audioSetup && eqAudio == nil)
    }
    private var sleepAction:some View{
        Menu{
            ForEach([0,15,30,60,90,120,180],id:\.self){minutes in
                Button(minutes==0 ? "Off":"\(minutes) min"){library.setSleepTimer(minutes)}
            }
        }label:{Label(library.sleepMinutes>0 ? "Timer · \(library.sleepMinutes) min":"Sleep timer",systemImage:"moon.zzz").frame(minHeight:44)}
    }
    private var showControlsButton:some View{
        VStack{
            HStack{
                Spacer()
                Button{controls=true}label:{
                    Image(systemName:"ellipsis.circle.fill").font(.title2).foregroundStyle(.white).padding(12)
                }.accessibilityLabel("Show playback controls")
            }
            Spacer()
        }
    }
    private var audioSurface:some View{
        VStack(spacing:0){
            AudioVisualCanvas(prefs:prefs,levels:levels,playing:library.playing && position>0.25 && levels.amplitude>0.005,reduced:reduced)
                .frame(maxHeight:stage ? .infinity:nil).frame(height:stage ? nil:(fullScreen ? 340:216)).accessibilityHidden(true)
            if !stage && (controls || !fullScreen || !prefs.autoHide){
                transport
                    .background(LinearGradient(colors:[Color.black.opacity(0.72),Color.black.opacity(0.94),Color.black],startPoint:.top,endPoint:.bottom))
                    .foregroundStyle(.white)
                    .tint(.cyan)
            }
        }
        .overlay(alignment:.topTrailing){
            if !stage && !controls && fullScreen{showControlsButton}
        }
        .background(Color.black)
        .clipShape(RoundedRectangle(cornerRadius:18))
        .onTapGesture{controls=true}
    }
    private var videoSurface:some View{
        VStack(spacing:6){
            StudioVideoSurface(player:player).frame(minHeight:200,maxHeight:fullScreen ? .infinity:300)
            if !stage{transport}
        }
    }
    @ViewBuilder private var mediaSurface:some View{
        if isAudio{audioSurface}else{videoSurface}
    }
    @MainActor private func startAudioFallback(_ reason:String){
        guard isAudio else{return}
        PreviewRoute.auditDiagnostic("Audio EQ unavailable: "+reason)
        let resumePosition=position
        eqAudio?.dispose();eqAudio=nil
        ready=false
        let fallback=AVPlayerItem(url:url)
        player.replaceCurrentItem(with:fallback)
        player.volume=Float(volume);player.isMuted=muted
        if resumePosition>0{player.seek(to:CMTime(seconds:resumePosition,preferredTimescale:600))}
        audioSetup=true
    }
    @MainActor private func prepareMedia() async{
        if isAudio{
            do{
                let audio=try StudioEqualizedAudio(url:url)
                eqAudio=audio;length=audio.length;ready=true
                audio.onEnd={[weak library] in
                    guard let library=library,library.selected?.id==item.id else{return}
                    library.advance(1,automatic:true)
                }
                library.markPreviewed(item)
                PreviewRoute.auditDiagnostic("Equalised audio prepared")
            }catch{startAudioFallback(error.localizedDescription)}
            audioSetup=true
        }else{
            player.replaceCurrentItem(with:AVPlayerItem(url:url))
        }
        let asset=AVURLAsset(url:url)
        if eqAudio==nil,let d=try? await asset.load(.duration),d.seconds.isFinite{length=max(0,d.seconds)}
        guard isAudio,let metadata=try? await asset.load(.commonMetadata) else{return}
        for entry in metadata{
            if Task.isCancelled{return}
            if entry.commonKey == .commonKeyTitle,let value=try? await entry.load(.stringValue){
                mediaTitle=String(value.prefix(120))
            }
            if entry.commonKey == .commonKeyArtist,let value=try? await entry.load(.stringValue){
                artist=String(value.prefix(120))
            }
            if entry.commonKey == .commonKeyArtwork,
               let data=try? await entry.load(.dataValue),data.count<=4_000_000,
               let source=CGImageSourceCreateWithData(data as CFData,nil){
                let options=[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceThumbnailMaxPixelSize:160] as CFDictionary
                if let image=CGImageSourceCreateThumbnailAtIndex(source,0,options){artwork=UIImage(cgImage:image)}
            }
        }
    }
    @MainActor private func updateSpectrum() async{
        guard library.playing,isAudio,!reduced else{return}
        while !Task.isCancelled{
            levels=await AudioSpectrum.analyse(url,position:position)
            #if targetEnvironment(simulator)
            if PreviewRoute.fixture != nil,levels.amplitude>0.005,!library.auditAudioSignal{
                library.auditAudioSignal=true
                PreviewRoute.auditDiagnostic("Non-silent decoded audio samples verified")
            }
            #endif
            do{try await Task.sleep(for:.milliseconds(250))}catch{return}
        }
    }
    @MainActor private func updatePlayback() async{
        let shouldPlay=library.playing && ready && !library.automaticPreparing && phase == .active
        if let audio=eqAudio{
            player.pause()
            audio.configure(gains:prefs.eqGains,speed:prefs.speed,volume:volume,muted:muted)
            do{if shouldPlay{try audio.play()}else{audio.pause()}}
            catch{startAudioFallback(error.localizedDescription);return}
        }else if shouldPlay && (!isAudio || audioSetup){
            player.playImmediately(atRate:Float(prefs.speed))
            PreviewRoute.auditDiagnostic("Native player start")
        }else{player.pause()}
        let started=ProcessInfo.processInfo.systemUptime
        let initialPosition=position
        while !Task.isCancelled{
            do{try await Task.sleep(for:.milliseconds(150))}catch{return}
            if let audio=eqAudio{
                position=audio.position
                #if targetEnvironment(simulator)
                if PreviewRoute.fixture != nil,position>0.25,library.selected?.id==item.id,!library.auditPlaybackAdvanced{
                    library.auditPlaybackAdvanced=true
                    PreviewRoute.auditDiagnostic("Equalised audio clock advanced")
                }
                #endif
                // A started engine with no progressing render clock is not successful playback.
                if shouldPlay,ProcessInfo.processInfo.systemUptime-started>5,position<=initialPosition+0.1{
                    startAudioFallback("render clock did not advance")
                    return
                }
                continue
            }
            if isAudio && !audioSetup{continue}
            let seconds=player.currentTime().seconds
            if seconds.isFinite{position=max(0,seconds)}
            #if targetEnvironment(simulator)
            if PreviewRoute.fixture != nil,position>0.25,library.selected?.id==item.id,!library.auditPlaybackAdvanced{
                library.auditPlaybackAdvanced=true
                PreviewRoute.auditDiagnostic("Native player clock advanced")
            }
            #endif
            if player.currentItem?.status == .readyToPlay{ready=true;library.markPreviewed(item)}
            if player.currentItem?.status == .failed{ready=false;playbackFailed=true;library.playing=false;library.previewFailed(item);return}
        }
    }
    var body:some View{
        mediaSurface
        .task(id:url){await prepareMedia()}
        .task(id:library.playing && isAudio && !reduced){await updateSpectrum()}
        .task(id:playbackTaskKey){await updatePlayback()}
        .task(id:"\(controls)-\(library.playing)-\(fullScreen)-\(prefs.autoHide)-\(preferences)"){
            guard fullScreen,isAudio,controls,library.playing,prefs.autoHide,!preferences else{return}
            do{try await Task.sleep(for:.seconds(5))}catch{return}
            controls=false
        }
        .onChange(of:volume){_,v in player.volume=Float(v)}
        .onChange(of:muted){_,v in player.isMuted=v}
        .onChange(of:prefs.speed){_,v in if library.playing && eqAudio==nil{player.rate=Float(v)}}
        .onChange(of:phase){_,v in if v != .active{eqAudio?.pause();player.pause();library.playing=false}}
        .onReceive(NotificationCenter.default.publisher(for:AVAudioSession.interruptionNotification)){note in
            guard let raw=note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                  AVAudioSession.InterruptionType(rawValue:raw) == .began else{return}
            PreviewRoute.auditDiagnostic("Audio session interruption began")
            eqAudio?.pause();player.pause();library.playing=false
        }
        .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemDidPlayToEndTime)){note in
            if eqAudio==nil,let ended=note.object as? AVPlayerItem,ended === player.currentItem,library.selected?.id==item.id{library.advance(1,automatic:true);if !library.playing{seek(0)}}
        }
        .onDisappear{eqAudio?.dispose();player.pause()}
        .sheet(isPresented:$preferences){PlaybackPreferencesSheet(library:library,kind:item.kind,item:item,equalizerOnly:equalizerOnly).presentationDetents(equalizerOnly ? [.large]:[.medium,.large])}
    }
}
