import SwiftUI
import AVFoundation
import AVKit
import ImageIO
import UIKit

struct PlaybackTransport:View{
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    var toggle=true
    var body:some View{
        HStack(spacing:24){
            Button{library.advance(-1)}label:{Image(systemName:"backward.end.fill").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Previous file")
            if toggle{Button{library.playing.toggle()}label:{Image(systemName:library.playing ? "pause.fill":"play.fill").font(.title2).frame(width:56,height:56).background(.primary.opacity(0.1),in:Circle())}.accessibilityLabel(library.playing ? "Pause":"Play")}
            Button{library.advance(1)}label:{Image(systemName:"forward.end.fill").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Next file")
        }.buttonStyle(.plain).frame(maxWidth:.infinity)
    }
}
struct PlaybackPreferencesSheet:View{
    @ObservedObject var library:StudioLibrary
    let kind:MediaKind
    var item:StudioItem?
    @State var value:PlaybackPreferences
    @Environment(\.dismiss) private var dismiss
    init(library:StudioLibrary,kind:MediaKind,item:StudioItem?=nil){
        self.library=library;self.kind=kind;self.item=item
        _value=State(initialValue:item.map{library.preferences($0)} ?? library.global(kind))
    }
    var body:some View{
        NavigationStack{
            Form{
                Section("Advancement"){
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
                if kind == .audio{
                    Section("Visuals"){
                        Picker("Environment",selection:$value.visual){ForEach(PlaybackPolicy.visualNames.indices,id:\.self){Text(PlaybackPolicy.visualNames[$0]).tag($0)}}
                        Toggle("Rotate visuals automatically",isOn:$value.rotateVisuals)
                        Slider(value:$value.visualIntensity,in:0...1){Text("Intensity")}
                        Picker("Palette",selection:$value.palette){Text("Original").tag(0);Text("Glacier").tag(1);Text("Ember").tag(2);Text("Violet").tag(3)}
                        Toggle("Auto-hide controls",isOn:$value.autoHide)
                    }
                }
                if let item=item{Button("Restore global defaults"){library.reset(item);value=library.global(kind);dismiss()}}
            }.navigationTitle(kind == .photo ? "Image playback":kind.rawValue.capitalized+" playback")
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
                    HStack{Label(kind == .photo ? "Images":kind.rawValue.capitalized+"s",systemImage:kind == .photo ? "photo":kind == .document ? "doc":kind == .video ? "film":"waveform");Spacer();Image(systemName:"chevron.right").font(.caption)}
                }.frame(minHeight:44).buttonStyle(.plain)
                if kind != .audio{Divider()}
            }
        }.sheet(isPresented:Binding(get:{category != nil},set:{if !$0{category=nil}})){if let category=category{PlaybackPreferencesSheet(library:library,kind:category)}}
    }
}
struct QueueList:View{
    @ObservedObject var library:StudioLibrary
    var body:some View{
        VStack(spacing:8){
            ForEach(Array(library.items.enumerated()),id:\.element.id){index,item in
                HStack(spacing:10){
                    Button{library.select(item)}label:{
                        HStack{
                            Text(String(format:"%02d",index+1)).font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                            VStack(alignment:.leading,spacing:4){Text(item.name).font(.subheadline.weight(.medium)).lineLimit(2);Text(library.selected?.id == item.id ? "Selected":item.kind.rawValue.capitalized).font(.caption).foregroundStyle(.secondary)}
                            Spacer(minLength:0)
                        }.frame(minHeight:44)
                    }.buttonStyle(.plain)
                    Menu{
                        Button("Move earlier",systemImage:"arrow.up"){library.move(item,-1)}.disabled(index==0)
                        Button("Move later",systemImage:"arrow.down"){library.move(item,1)}.disabled(index+1==library.items.count)
                        Button("Remove",systemImage:"trash",role:.destructive){library.remove(item)}
                    }label:{Image(systemName:"ellipsis").frame(width:44,height:44)}.accessibilityLabel("Queue options for \(item.name)")
                }.padding(.horizontal,10).background(.thinMaterial,in:RoundedRectangle(cornerRadius:12))
            }
        }
    }
}
struct ImagePresentation:View{
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    let url:URL
    var fullScreen=false
    @Environment(\.scenePhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduced
    @State private var preferences=false
    @State private var zoom=1.0
    @State private var rotation=0.0
    @State private var offset=CGSize.zero
    @State private var savedOffset=CGSize.zero
    @State private var image:UIImage?
    var body:some View{
        let p=library.preferences(item)
        VStack(spacing:12){
            if let image=image{
                GeometryReader{proxy in
                    Image(uiImage:image).resizable().scaledToFit().frame(width:proxy.size.width,height:proxy.size.height)
                        .scaleEffect(zoom).rotationEffect(.degrees(rotation)).offset(offset)
                        .gesture(MagnifyGesture().onChanged{zoom=min(4,max(1,$0.magnification))})
                        .simultaneousGesture(DragGesture().onChanged{v in if zoom>1{offset=CGSize(width:savedOffset.width+v.translation.width,height:savedOffset.height+v.translation.height)}}.onEnded{_ in savedOffset=offset})
                        .accessibilityLabel(item.name)
                }.frame(minHeight:200,maxHeight:fullScreen ? .infinity:300).clipped()
            }else{Text("Image loading or unavailable").padding()}
            HStack{
                Text(p.automatic ? "\(Int(p.duration)) s / image":"Manual playback").font(.caption).foregroundStyle(.secondary)
                Spacer()
                Button{preferences=true}label:{Image(systemName:"slider.horizontal.3").frame(width:44,height:44)}.accessibilityLabel("Image playback preferences")
            }
            PlaybackTransport(library:library,item:item)
            HStack{
                Button{zoom=min(4,zoom+0.25)}label:{Label("Zoom",systemImage:"plus.magnifyingglass")}
                Spacer()
                Button{rotation=(rotation+90).truncatingRemainder(dividingBy:360)}label:{Label("Rotate",systemImage:"rotate.right")}
                Spacer()
                Button{zoom=1;rotation=0;offset=.zero;savedOffset=.zero}label:{Text("Reset")}
            }.font(.caption).buttonStyle(.bordered)
        }.task(id:url){
            if let source=CGImageSourceCreateWithURL(url as CFURL,nil),let img=CGImageSourceCreateThumbnailAtIndex(source,0,[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:2000] as CFDictionary){image=UIImage(cgImage:img)}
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
struct NativeMediaPresentation:View{
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    let url:URL
    var fullScreen=false
    @State private var player:AVPlayer
    @State private var position=0.0
    @State private var length=0.0
    @State private var volume=1.0
    @State private var preferences=false
    @State private var controls=true
    @State private var error=false
    @State private var levels=AudioSpectrum.silent
    @Environment(\.scenePhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduced
    init(library:StudioLibrary,item:StudioItem,url:URL,fullScreen:Bool=false){
        self.library=library;self.item=item;self.url=url;self.fullScreen=fullScreen
        _player=State(initialValue:AVPlayer(url:url))
    }
    private func seek(_ value:Double){position=min(length,max(0,value));player.seek(to:CMTime(seconds:position,preferredTimescale:600))}
    private var prefs:PlaybackPreferences{library.preferences(item)}
    private var isAudio:Bool{item.kind == .audio}
    private func time(_ value:Double)->String {let s=Int(max(0,value.isFinite ? min(value,999999):0));return String(format:"%02d:%02d",s/60,s%60)}
    var transport:some View{
        VStack(spacing:8){
            HStack{Text(item.name).font(.headline).lineLimit(2);Spacer();Button{preferences=true}label:{Image(systemName:isAudio ? "sparkles":"slider.horizontal.3").frame(width:44,height:44)}.accessibilityLabel(isAudio ? "Audio and visual preferences":"Video playback preferences")}
            Slider(value:Binding(get:{position},set:{seek($0)}),in:0...max(1,length)).disabled(length<=0).accessibilityLabel("Playback position")
            HStack{Text(time(position));Spacer();Text(time(length))}.font(.caption.monospacedDigit())
            PlaybackTransport(library:library,item:item)
            HStack{
                Button{seek(position-10)}label:{Image(systemName:"gobackward.10").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Back ten seconds")
                Slider(value:$volume,in:0...1){Text("Volume")}.accessibilityLabel("Volume")
                Button{seek(position+10)}label:{Image(systemName:"goforward.10").frame(minWidth:44,minHeight:44)}.accessibilityLabel("Forward ten seconds")
            }
            if error{Text("This file cannot be played by the device decoder.").font(.caption)}
        }.padding(14)
    }
    var body:some View{
        Group{
            if isAudio{
                ZStack(alignment:.bottom){
                    AudioVisualCanvas(prefs:prefs,levels:levels,playing:library.playing,reduced:reduced)
                        .frame(minHeight:fullScreen ? 420:360).accessibilityHidden(true)
                    if controls || !fullScreen || !prefs.autoHide{
                        transport.background(LinearGradient(colors:[.clear,.black.opacity(0.88),.black],startPoint:.top,endPoint:.bottom)).foregroundStyle(.white).tint(.cyan)
                    }
                    if !controls && fullScreen{VStack{HStack{Spacer();Button{controls=true}label:{Image(systemName:"ellipsis.circle.fill").font(.title2).foregroundStyle(.white).padding(12)}.accessibilityLabel("Show playback controls")};Spacer()}}
                }.background(.black).clipShape(RoundedRectangle(cornerRadius:18)).onTapGesture{controls=true}
            }else{
                VStack(spacing:6){VideoPlayer(player:player).frame(minHeight:200,maxHeight:fullScreen ? .infinity:300);transport}
            }
        }
        .task(id:url){
            
            if let d=try? await player.currentItem?.asset.load(.duration),d.seconds.isFinite{length=max(0,d.seconds)}
        }
        .task(id:library.playing && isAudio && !reduced){
            guard library.playing,isAudio,!reduced else{return}
            while !Task.isCancelled{levels=await AudioSpectrum.analyse(url,position:position);do{try await Task.sleep(for:.milliseconds(500))}catch{return}}
        }
        .task(id:library.playing){
            if library.playing && phase == .active{player.playImmediately(atRate:Float(prefs.speed))}else{player.pause()}
            while !Task.isCancelled{
                do{try await Task.sleep(for:.milliseconds(150))}catch{return}
                let seconds=player.currentTime().seconds
                if seconds.isFinite{position=max(0,seconds)}
                if player.currentItem?.status == .failed{error=true;library.playing=false;return}
            }
        }
        .task(id:"\(controls)-\(library.playing)-\(fullScreen)-\(prefs.autoHide)-\(preferences)"){
            guard fullScreen,isAudio,controls,library.playing,prefs.autoHide,!preferences else{return}
            do{try await Task.sleep(for:.seconds(5))}catch{return}
            controls=false
        }
        .onChange(of:volume){_,v in player.volume=Float(v)}
        .onChange(of:prefs.speed){_,v in if library.playing{player.rate=Float(v)}}
        .onChange(of:phase){_,v in if v != .active{player.pause();library.playing=false}}
        .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemDidPlayToEndTime)){note in
            if let ended=note.object as? AVPlayerItem,ended === player.currentItem{library.advance(1,automatic:true);if !library.playing{seek(0)}}
        }
        .onDisappear{player.pause()}
        .sheet(isPresented:$preferences){PlaybackPreferencesSheet(library:library,kind:item.kind,item:item).presentationDetents([.medium,.large])}
    }
}
