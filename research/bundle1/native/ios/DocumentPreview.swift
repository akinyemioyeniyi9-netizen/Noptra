import SwiftUI
import Combine
import PDFKit
import QuickLook
import UIKit

struct PDFPageSurface: UIViewRepresentable {
    let document:PDFDocument
    let page:Int
    func makeUIView(context:Context)->PDFView {
        let view=PDFView()
        view.document=document;view.autoScales=true
        view.displayMode = .singlePage
        view.displayDirection = .horizontal
        view.backgroundColor = .secondarySystemBackground
        return view
    }
    func updateUIView(_ view:PDFView,context:Context) {
        if view.document !== document {view.document=document}
        if let target=document.page(at:page), view.currentPage !== target {view.go(to:target)}
    }
}
struct PDFPresentation:View {
    let url:URL
    var stage=false
    @State private var document:PDFDocument?
    @State private var page=0
    @State private var rotate=0
    @State private var pagePicker=false
    @State private var pageEntry=""
    @State private var outgoing:StudioSnapshot?
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    @State private var settings=false
    @Environment(\.scenePhase) private var phase
    var body:some View {
        VStack(spacing:10){
            if let document=document,document.pageCount>0,!document.isLocked {
                PDFPageSurface(document:document,page:page).rotationEffect(.degrees(Double(rotate))).frame(minHeight:240,maxHeight:stage ? .infinity:nil).clipped().modifier(StudioEntrance(style:library.preferences(item).transition,identity:item.id.uuidString+"-page-"+String(page),outgoing:outgoing))
                if !stage{
                HStack {
                    Button {page=max(0,page-1)} label:{Image(systemName:"chevron.left").frame(width:44,height:44)}.disabled(page==0).accessibilityLabel("Previous page")
                    Spacer()
                    Button("Page \(page+1) of \(document.pageCount)"){pageEntry=String(page+1);pagePicker=true}.font(.subheadline.monospacedDigit()).frame(minHeight:44).accessibilityLabel("Choose page, current page \(page+1) of \(document.pageCount)")
                    Spacer()
                    Button {page=min(document.pageCount-1,page+1)} label:{Image(systemName:"chevron.right").frame(width:44,height:44)}.disabled(page>=document.pageCount-1).accessibilityLabel("Next page")
                }
                HStack {
                    Button {rotate=(rotate+90)%360} label:{Label("Rotate",systemImage:"rotate.right")}
                    Spacer()
                    Button{settings=true}label:{Label("Preferences",systemImage:"slider.horizontal.3")}
                }.font(.callout)
                PlaybackTransport(library:library,item:item,toggle:library.preferences(item).automatic)
                }
            } else {ContentUnavailableView("PDF unavailable",systemImage:"doc.badge.ellipsis",description:Text("The file may be damaged, empty or password protected."))}
        }
        .task(id:url){document=PDFDocument(url:url);page=0;if let doc=document,!doc.isLocked,doc.pageCount>0,doc.page(at:0) != nil{library.markPreviewed(item)}else{library.previewFailed(item)}}
        .task(id:"\(document != nil)-\(page)"){
            if let doc=document,!doc.isLocked,let current=doc.page(at:page){
                let thumbnail=current.thumbnail(of:CGSize(width:960,height:960),for:.mediaBox)
                outgoing=library.recordVisual(key:item.id.uuidString+"-page-"+String(page),snapshot:.image(thumbnail))
            }
        }
        .sheet(isPresented:$settings){PlaybackPreferencesSheet(library:library,kind:.document,item:item)}
        .alert("Go to page",isPresented:$pagePicker){
            TextField("Page number",text:$pageEntry).keyboardType(.numberPad)
            Button("Go"){if let value=Int(pageEntry),let doc=document,(1...doc.pageCount).contains(value){page=value-1}}
            Button("Cancel",role:.cancel){}
        }message:{Text("Enter a page between 1 and \(document?.pageCount ?? 1).")}
        .task(id:"\(library.playing)-\(library.preferences(item).automatic)-\(library.preferences(item).duration)-\(phase)-\(settings)-\(pagePicker)"){
            guard library.playing,library.preferences(item).automatic,phase == .active,!settings,!pagePicker else{return}
            while !Task.isCancelled {
                do {try await Task.sleep(for:.seconds(PlaybackPolicy.duration(library.preferences(item).duration)))}catch{return}
                guard library.selected?.id==item.id,let doc=document,!doc.isLocked,doc.pageCount>0 else{return}
                guard page+1<doc.pageCount else{library.advance(1,automatic:true);return}
                page+=1
            }
        }
        .onChange(of:phase){_,v in if v != .active{library.playing=false}}
        // Page steps from the phone console when this page shows on an external screen.
        .onReceive(StageLink.shared.$pageRequest.dropFirst()){_ in
            guard stage,let doc=document else{return}
            page=StagePolicy.page(page,step:StageLink.shared.pageStep,count:doc.pageCount)
        }
    }
}
private struct QuickLookSurface:UIViewControllerRepresentable {
    let url:URL
    final class Coordinator:NSObject,QLPreviewControllerDataSource {
        let url:URL
        init(_ url:URL){self.url=url}
        func numberOfPreviewItems(in controller:QLPreviewController)->Int{1}
        func previewController(_ controller:QLPreviewController,previewItemAt index:Int)->any QLPreviewItem{url as NSURL}
    }
    func makeCoordinator()->Coordinator{Coordinator(url)}
    func makeUIViewController(context:Context)->QLPreviewController {
        let controller=QLPreviewController()
        controller.dataSource=context.coordinator
        return controller
    }
    func updateUIViewController(_ controller:QLPreviewController,context:Context){}
}
struct DocumentPresentation:View {
    let url:URL
    @ObservedObject var library:StudioLibrary
    let item:StudioItem
    var stage=false
    @State private var settings=false
    @State private var text:String?
    @State private var outgoing:StudioSnapshot?
    @State private var failed=false
    var body:some View {
        let ext=url.pathExtension.lowercased()
        if ext=="pdf"{PDFPresentation(url:url,stage:stage,library:library,item:item)}
        else { VStack(spacing:10){
        if DocumentPolicy.textExtensions.contains(ext) {
            ScrollView([.vertical,.horizontal]){
                if let text=text{Text(text).font(.body.monospaced()).textSelection(.enabled).frame(maxWidth:.infinity,alignment:.leading).padding(10).modifier(StudioEntrance(style:library.preferences(item).transition,identity:item.id.uuidString,outgoing:outgoing))}
                else if failed{Text("Text preview unavailable or exceeds 2 MB.")}
                else{ProgressView()}
            }.frame(minHeight:200)
            .task(id:url){
                do {
                    let size=try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0
                    guard size>0,size<=2_000_000 else {failed=true;library.previewFailed(item);return}
                    let content=try String(contentsOf:url,encoding:.utf8)
                    outgoing=library.recordVisual(key:item.id.uuidString+"-text",snapshot:.text(String(content.prefix(65536))))
                    text=content;library.markPreviewed(item)
                }catch{failed=true;library.previewFailed(item)}
            }
        } else if QLPreviewController.canPreview(url as NSURL) {
            VStack(alignment:.leading,spacing:8){
                Text("System document preview · layout and animation support vary").font(.caption).foregroundStyle(.secondary)
                QuickLookSurface(url:url).id(url).frame(minHeight:280).modifier(StudioEntrance(style:library.preferences(item).transition,identity:item.id.uuidString))
                if library.automaticPreparing{Color.clear.frame(height:0).task{library.previewFailed(item)}}else if !library.isPreviewed(item){Button("I have reviewed this preview"){library.markPreviewed(item)}.buttonStyle(.bordered)}
            }
        }else{
            VStack(spacing:12){
                ContentUnavailableView("Preview unavailable",systemImage:"doc",description:Text("This file is saved. Open it in a compatible application."))
                ShareLink(item:url){Label("Open or share file",systemImage:"square.and.arrow.up")}.task{library.previewFailed(item)}
            }
        }
        if !stage{
        PlaybackTransport(library:library,item:item,toggle:false)
        Button{settings=true}label:{Label("Document preferences",systemImage:"slider.horizontal.3")}.buttonStyle(.bordered)
        Text("Manual advancement for this preview").font(.caption).foregroundStyle(.secondary)
        }
        }.sheet(isPresented:$settings){PlaybackPreferencesSheet(library:library,kind:.document,item:item)}
        }
    }
}
