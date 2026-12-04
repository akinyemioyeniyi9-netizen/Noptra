package com.skime.research

import java.net.URI
import kotlin.math.atan
import kotlin.math.sqrt

internal object ProjectorGeometry {
    val widthCM=14.0*2.54*16/sqrt(337.0)
    val heightCM=14.0*2.54*9/sqrt(337.0)
    fun horizontalFov(distance:Double)=2*atan(widthCM/(2*distance.coerceIn(5.0,50.0)))*180/Math.PI
}
// How presented content is prepared for an external screen, a lens or a plain wall. Pure data, no hardware access.
internal enum class ProjectionMode(val label:String,val summary:String){
    SCREEN("Screen","This phone or a connected screen"),
    LENS("Lens","Phone screen behind a magnifier lens, held 10 to 50 cm from a wall"),
    WALL("Plain wall","Bright content on a black surround for a wall or pico projector")
}
internal data class ProjectionSettings(
    val mode:ProjectionMode=ProjectionMode.SCREEN,
    val mirror:Boolean=false,
    val flip:Boolean=false,
    val keystoneH:Int=0,
    val keystoneV:Int=0,
    val margin:Int=0
){
    val dark get()=mode!=ProjectionMode.SCREEN
    val scaleX get()=if(mirror)-1f else 1f
    val scaleY get()=if(flip)-1f else 1f
    fun normalized()=copy(keystoneH=keystoneH.coerceIn(-30,30),keystoneV=keystoneV.coerceIn(-30,30),margin=margin.coerceIn(0,48))
    // A single convex lens inverts the image, so the lens preset pre-rotates content by 180 degrees (mirror + flip).
    fun withMode(next:ProjectionMode)=when(next){
        ProjectionMode.SCREEN->ProjectionSettings()
        ProjectionMode.LENS->ProjectionSettings(next,mirror=true,flip=true,margin=16)
        ProjectionMode.WALL->ProjectionSettings(next,margin=8)
    }
    fun encode()=listOf(mode.name,mirror,flip,keystoneH,keystoneV,margin).joinToString("|")
    companion object{
        fun decode(text:String?):ProjectionSettings{
            val p=text?.split("|") ?: return ProjectionSettings()
            if(p.size!=6)return ProjectionSettings()
            val mode=ProjectionMode.values().firstOrNull{it.name==p[0]} ?: return ProjectionSettings()
            return ProjectionSettings(mode,p[1]=="true",p[2]=="true",p[3].toIntOrNull() ?: 0,p[4].toIntOrNull() ?: 0,p[5].toIntOrNull() ?: 0).normalized()
        }
    }
}
// External screen stage: pure rules shared by the phone console and the stage. No display access.
internal object StagePolicy {
    // Maps a touch on the phone's pointer pad to a 0..1 position on the external screen.
    fun normalize(x:Float,y:Float,width:Float,height:Float):Pair<Float,Float>?{
        if(!(width>0f&&height>0f)||!x.isFinite()||!y.isFinite()||!width.isFinite()||!height.isFinite())return null
        return Pair((x/width).coerceIn(0f,1f),(y/height).coerceIn(0f,1f))
    }
    // The stage shows content only while a presentation runs and a screen is connected.
    fun showsContent(connected:Boolean,presenting:Boolean)=connected&&presenting
    // Clamps a page step from the phone console to the document's page range.
    fun page(current:Int,step:Int,count:Int)=if(count>0)(current+step).coerceIn(0,count-1) else 0
}
internal object VideoLinks {
    fun canonical(input:String):String? = runCatching {
        val u=URI(input.trim())
        if(!u.scheme.equals("https",true)||u.userInfo!=null||u.port!=-1)return null
        val host=u.host?.lowercase() ?: return null
        val parts=u.path.orEmpty().split('/').filter{it.isNotEmpty()}
        val id=when {
            host=="youtu.be" && parts.size==1 -> parts[0]
            host in setOf("youtube.com","www.youtube.com","m.youtube.com") && u.path=="/watch" -> u.rawQuery.orEmpty().split('&').firstOrNull{it.startsWith("v=")}?.substring(2)
            host in setOf("youtube.com","www.youtube.com","m.youtube.com") && parts.size==2 && parts[0] in setOf("shorts","live") -> parts[1]
            else -> null
        }
        if(id==null || !Regex("[A-Za-z0-9_-]{11}").matches(id))null else "https://www.youtube.com/watch?v="+id
    }.getOrNull()
}
