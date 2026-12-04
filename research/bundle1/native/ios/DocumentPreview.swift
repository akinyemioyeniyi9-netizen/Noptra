import SwiftUI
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
    @State private var document:PDFDocument?
    @State private var page=0
    @State private var rotate=0
    @State private var auto=false
    @State private var interval=5.0
    @Environment(\.scenePhase) private var phase
    var body:some View {
        VStack(spacing:10){
            if let document=document,document.pageCount>0,!document.isLocked {
                PDFPageSurface(document:document,page:page).rotationEffect(.degrees(Double(rotate))).frame(minHeight:240).clipped()
                HStack {
                    Button {page=max(0,page-1)} label:{Image(systemName:"chevron.left").frame(width:44,height:44)}.disabled(page==0).accessibilityLabel("Previous page")
                    Spacer()
                    Text("Page \(page+1) of \(document.pageCount)").font(.subheadline.monospacedDigit())
                    Spacer()
                    Button {page=min(document.pageCount-1,page+1)} label:{Image(systemName:"chevron.right").frame(width:44,height:44)}.disabled(page>=document.pageCount-1).accessibilityLabel("Next page")
                }
                HStack {
                    Button {rotate=(rotate+90)%360} label:{Label("Rotate",systemImage:"rotate.right")}
                    Spacer()
                    Toggle("Auto advance",isOn:$auto).fixedSize(horizontal:false,vertical:true)
                }.font(.callout)
                if auto {Stepper("Every \(Int(interval)) seconds",value:$interval,in:3...30,step:1)}
            } else {ContentUnavailableView("PDF unavailable",systemImage:"doc.badge.ellipsis",description:Text("The file may be damaged, empty or password protected."))}
        }
        .task(id:url){document=PDFDocument(url:url);page=0}
        .task(id:"\(auto)-\(interval)-\(phase)"){
            guard auto,phase == .active else{return}
            while !Task.isCancelled {
                do {try await Task.sleep(for:.seconds(interval))}catch{return}
                guard let doc=document,page+1<doc.pageCount else{auto=false;return}
                page+=1
            }
        }
        .onDisappear{auto=false}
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
    @State private var text:String?
    @State private var failed=false
    var body:some View {
        let ext=url.pathExtension.lowercased()
        if ext=="pdf"{PDFPresentation(url:url)}
        else if DocumentPolicy.textExtensions.contains(ext) {
            ScrollView([.vertical,.horizontal]){
                if let text=text{Text(text).font(.body.monospaced()).textSelection(.enabled).frame(maxWidth:.infinity,alignment:.leading).padding(10)}
                else if failed{Text("Text preview unavailable or exceeds 2 MB.")}
                else{ProgressView()}
            }.frame(minHeight:200)
            .task(id:url){
                do {
                    let size=try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0
                    guard size>0,size<=2_000_000 else {failed=true;return}
                    text=try String(contentsOf:url,encoding:.utf8)
                }catch{failed=true}
            }
        } else if QLPreviewController.canPreview(url as NSURL) {
            VStack(alignment:.leading,spacing:8){
                Text("System document preview · layout and animation support vary").font(.caption).foregroundStyle(.secondary)
                QuickLookSurface(url:url).id(url).frame(minHeight:280)
            }
        }else{
            VStack(spacing:12){
                ContentUnavailableView("Preview unavailable",systemImage:"doc",description:Text("This file is saved. Open it in a compatible application."))
                ShareLink(item:url){Label("Open or share file",systemImage:"square.and.arrow.up")}
            }
        }
    }
}
