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
        print("Swift safety, brand, document, playback and queue policy assertions passed")
    }
}
