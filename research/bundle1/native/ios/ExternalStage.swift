import SwiftUI
import UIKit

// Links the phone's presenter console with the external screen stage.
// While a screen is connected and a presentation runs, the content plays only on the stage
// and the phone becomes the remote: one player, no duplicate audio.
@MainActor final class StageLink:ObservableObject {
    static let shared=StageLink()
    @Published private(set) var connected=false
    @Published private(set) var library:StudioLibrary?
    @Published var presenting=false
    @Published var phase:ScenePhase = .active
    @Published private(set) var pageRequest=0
    @Published private(set) var pageStep=0
    let presenter=PresenterState()
    func attach(_ library:StudioLibrary){if self.library !== library{self.library=library}}
    func setConnected(_ value:Bool){connected=value;if !value{presenter.remotePointer=nil}}
    func stepPage(_ step:Int){pageStep=step;pageRequest+=1}
    var showsContent:Bool{StagePolicy.showsContent(connected:connected,presenting:presenting)}
}

// Gives the external screen its own scene; without it iOS only mirrors the phone, controls included.
final class SkimeAppDelegate:NSObject,UIApplicationDelegate {
    func application(_ application:UIApplication,configurationForConnecting session:UISceneSession,options:UIScene.ConnectionOptions)->UISceneConfiguration{
        let configuration=UISceneConfiguration(name:nil,sessionRole:session.role)
        if session.role == .windowExternalDisplayNonInteractive{configuration.delegateClass=ExternalStageSceneDelegate.self}
        return configuration
    }
}
final class ExternalStageSceneDelegate:UIResponder,UIWindowSceneDelegate {
    var window:UIWindow?
    func scene(_ scene:UIScene,willConnectTo session:UISceneSession,options connectionOptions:UIScene.ConnectionOptions){
        guard let windowScene=scene as? UIWindowScene else{return}
        let link=StageLink.shared
        let window=UIWindow(windowScene:windowScene)
        let host=UIHostingController(rootView:ExternalStageView(link:link,presenter:link.presenter))
        host.view.backgroundColor = .black
        window.rootViewController=host
        window.isHidden=false
        self.window=window
        link.setConnected(true)
    }
    func sceneDidDisconnect(_ scene:UIScene){
        window?.isHidden=true
        window=nil
        StageLink.shared.setConnected(false)
    }
}

// What the external screen shows: the presented content only, or a calm ready state.
struct ExternalStageView:View {
    @ObservedObject var link:StageLink
    @ObservedObject var presenter:PresenterState
    var body:some View {
        ZStack{
            Color.black.ignoresSafeArea()
            if link.presenting,let library=link.library{
                StageContent(library:library).environment(\.scenePhase,link.phase)
                if presenter.pointer,!presenter.blackout,let at=presenter.remotePointer{
                    GeometryReader{proxy in
                        Circle().fill(RadialGradient(colors:[.red.opacity(0.95),.red.opacity(0.35),.clear],center:.center,startRadius:0,endRadius:36)).frame(width:72,height:72)
                            .overlay(Circle().fill(.white).frame(width:12,height:12))
                            .position(x:at.x*proxy.size.width,y:at.y*proxy.size.height)
                    }.allowsHitTesting(false)
                }
                if presenter.blackout{Color.black.ignoresSafeArea()}
            }else{
                VStack(spacing:12){
                    Text("Skime").font(.system(size:56,weight:.semibold)).foregroundStyle(.white)
                    Text("Ready to present. Choose Full screen on your phone.").font(.title3).foregroundStyle(.white.opacity(0.7))
                }
            }
        }.environment(\.colorScheme,.dark).statusBarHidden(true)
    }
}
private struct StageContent:View {
    @ObservedObject var library:StudioLibrary
    var body:some View {
        if let item=library.selected,let url=library.url(item){
            StudioPreview(library:library,item:item,url:url,fullScreen:true,stage:true).id("\(item.id)-\(library.restart)")
                .frame(maxWidth:.infinity,maxHeight:.infinity)
                .padding(CGFloat(library.projection.margin)).projectionTransform(library.projection)
        }
    }
}

// The phone's remote while the content shows on the external screen.
struct StageConsole:View {
    @ObservedObject var library:StudioLibrary
    @ObservedObject var presenter:PresenterState
    let item:StudioItem
    var done:()->Void
    private var toggles:Bool{item.kind == .video || item.kind == .audio || library.preferences(item).automatic}
    var body:some View {
        ScrollView{
            VStack(alignment:.leading,spacing:16){
                PresenterBar(state:presenter)
                HStack{Text(item.name).font(.headline).lineLimit(2);Spacer();Button("Done",action:done).frame(minWidth:44,minHeight:44)}.padding(.horizontal)
                Label("Showing on the external screen",systemImage:"tv").font(.subheadline).foregroundStyle(.secondary).padding(.horizontal)
                if library.automaticPreparing{ProgressView("Preparing next preview…").padding(.horizontal)}
                if presenter.blackout{
                    Button{presenter.blackout=false}label:{Text("Show content").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(StudioPrimaryButtonStyle()).padding(.horizontal)
                }
                PointerPad(presenter:presenter).padding(.horizontal)
                if item.kind == .document && library.url(item)?.pathExtension.lowercased()=="pdf"{
                    HStack(spacing:8){
                        Button{StageLink.shared.stepPage(-1)}label:{Text("Previous page").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(.bordered)
                        Button{StageLink.shared.stepPage(1)}label:{Text("Next page").frame(maxWidth:.infinity,minHeight:44)}.buttonStyle(.bordered)
                    }.padding(.horizontal)
                }
                PlaybackTransport(library:library,item:item,toggle:toggles)
            }.padding(.vertical)
        }.background(midnight).environment(\.colorScheme,.dark)
    }
}
// Touch area on the phone that moves the pointer dot on the external screen.
private struct PointerPad:View {
    @ObservedObject var presenter:PresenterState
    var body:some View {
        GeometryReader{proxy in
            ZStack{
                RoundedRectangle(cornerRadius:SkimeTokens.radiusCard).fill(.white.opacity(0.06))
                RoundedRectangle(cornerRadius:SkimeTokens.radiusCard).strokeBorder(.white.opacity(0.2),lineWidth:1)
                Text(presenter.pointer ? "Drag here to point on the screen":"Turn on Pointer to point on the screen").font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center).padding()
                if presenter.pointer,let at=presenter.remotePointer{
                    Circle().fill(.red).frame(width:16,height:16).position(x:at.x*proxy.size.width,y:at.y*proxy.size.height)
                }
            }
            .contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance:0)
                .onChanged{value in
                    guard presenter.pointer else{return}
                    presenter.remotePointer=StagePolicy.normalize(x:value.location.x,y:value.location.y,width:proxy.size.width,height:proxy.size.height)
                }
                .onEnded{_ in presenter.remotePointer=nil})
        }
        .aspectRatio(16/9,contentMode:.fit)
        .accessibilityElement(children:.ignore)
        .accessibilityLabel(presenter.pointer ? "Pointer pad. Drag to point on the external screen.":"Pointer pad. Turn on Pointer first.")
    }
}
