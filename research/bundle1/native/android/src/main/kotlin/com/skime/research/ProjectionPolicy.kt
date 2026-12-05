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
    val margin:Int=0,
    val contrast:Int=0,
    val brightness:Int=0,
    val sharpen:Int=0,
    val lensWarp:Int=0,
    val evenness:Int=100
){
    val dark get()=mode!=ProjectionMode.SCREEN
    val scaleX get()=if(mirror)-1f else 1f
    val scaleY get()=if(flip)-1f else 1f
    fun normalized()=copy(keystoneH=keystoneH.coerceIn(-30,30),keystoneV=keystoneV.coerceIn(-30,30),margin=margin.coerceIn(0,48),contrast=contrast.coerceIn(-20,40),brightness=brightness.coerceIn(-20,20),sharpen=sharpen.coerceIn(0,100),lensWarp=lensWarp.coerceIn(-30,30),evenness=evenness.coerceIn(20,100))
    // A single convex lens inverts the image, so the lens preset pre-rotates content by 180 degrees (mirror + flip).
    fun withMode(next:ProjectionMode)=when(next){
        ProjectionMode.SCREEN->ProjectionSettings()
        ProjectionMode.LENS->ProjectionSettings(next,mirror=true,flip=true,margin=16,contrast=25,brightness=10,sharpen=40)
        ProjectionMode.WALL->ProjectionSettings(next,margin=8,contrast=15,brightness=5,sharpen=30)
    }
    fun encode()=listOf(mode.name,mirror,flip,keystoneH,keystoneV,margin,contrast,brightness,sharpen,lensWarp,evenness).joinToString("|")
    companion object{
        fun decode(text:String?):ProjectionSettings{
            val p=text?.split("|") ?: return ProjectionSettings()
            if(p.size!=6&&p.size!=8&&p.size!=9&&p.size!=10&&p.size!=11)return ProjectionSettings()
            val mode=ProjectionMode.values().firstOrNull{it.name==p[0]} ?: return ProjectionSettings()
            return ProjectionSettings(mode,p[1]=="true",p[2]=="true",p[3].toIntOrNull() ?: 0,p[4].toIntOrNull() ?: 0,p[5].toIntOrNull() ?: 0,p.getOrNull(6)?.toIntOrNull() ?: 0,p.getOrNull(7)?.toIntOrNull() ?: 0,p.getOrNull(8)?.toIntOrNull() ?: 0,p.getOrNull(9)?.toIntOrNull() ?: 0,p.getOrNull(10)?.toIntOrNull() ?: 100).normalized()
        }
    }
}
// Picture tuning: contrast and brightness as a 4x5 colour matrix (0..255 offsets). Dim lens and wall output gets a lift.
internal object PictureMatrix {
    fun values(contrast:Int,brightness:Int):FloatArray{
        val scale=1f+contrast.coerceIn(-20,40)/100f
        val offset=(0.5f*(1f-scale)+brightness.coerceIn(-20,20)/100f)*255f
        return floatArrayOf(scale,0f,0f,0f,offset, 0f,scale,0f,0f,offset, 0f,0f,scale,0f,offset, 0f,0f,0f,1f,0f)
    }
}
// Light unsharp mask for still images (ARGB ints). Lens and wall output loses fine detail, so detail is lifted.
// Not used for video: per-frame work would need a GPU shader to hold 60 fps.
internal object Sharpen {
    fun apply(pixels:IntArray,width:Int,height:Int,amount:Int):IntArray{
        if(amount<=0||width<3||height<3||pixels.size<width*height)return pixels
        val a=amount.coerceIn(0,100)/100f
        val out=pixels.copyOf()
        for(y in 1 until height-1)for(x in 1 until width-1){
            val i=y*width+x
            val c=pixels[i];val n=pixels[i-width];val s=pixels[i+width];val w=pixels[i-1];val e=pixels[i+1]
            fun channel(shift:Int):Int{
                val cv=(c shr shift) and 255
                val avg=(((n shr shift) and 255)+((s shr shift) and 255)+((w shr shift) and 255)+((e shr shift) and 255))/4f
                return (cv+a*(cv-avg)).toInt().coerceIn(0,255)
            }
            out[i]=(c and 0xFF000000.toInt()) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
        return out
    }
}
// Pre-distorts still images to cancel a simple magnifier lens (pincushion or barrel). Positive values bow edges outward.
// Radial model on normalised coordinates (-1..1); calibrated by eye against the test pattern grid.
internal object LensWarp {
    private fun strength(k:Int)=k.coerceIn(-30,30)/100f*0.3f
    // Where the output pixel at (nx,ny) reads from in the source image.
    fun source(nx:Float,ny:Float,k:Int):Pair<Float,Float>{
        val f=1f+strength(k)*(nx*nx+ny*ny)
        return Pair(nx*f,ny*f)
    }
    // Where a straight source point appears after the warp (first-order inverse), for drawing the test pattern.
    fun displayed(nx:Float,ny:Float,k:Int):Pair<Float,Float>{
        val f=1f+strength(k)*(nx*nx+ny*ny)
        return Pair(nx/f,ny/f)
    }
    fun apply(pixels:IntArray,width:Int,height:Int,k:Int):IntArray{
        if(k==0||width<2||height<2||pixels.size<width*height)return pixels
        val out=IntArray(width*height)
        for(y in 0 until height)for(x in 0 until width){
            val nx=(x+0.5f)/width*2f-1f;val ny=(y+0.5f)/height*2f-1f
            val (sx,sy)=source(nx,ny,k)
            val ix=((sx+1f)/2f*width).toInt();val iy=((sy+1f)/2f*height).toInt()
            out[y*width+x]=if(ix in 0 until width&&iy in 0 until height)pixels[iy*width+ix] else 0xFF000000.toInt()
        }
        return out
    }
}
// Edge evenness: a magnifier lens leaves the picture edges dimmer than the centre. Dimming the centre toward the edges
// evens it out at the cost of some light. `ratio` is the measured edge-to-centre brightness in percent (100 = already even).
internal object Evenness {
    // Multiplier 0..1 at normalised radius rho (0 centre, 1 edge): the centre is dimmed to match the edges. Same model as the Projection Lab's evenness correction.
    fun gain(rho:Float,ratio:Int):Float{
        val r=ratio.coerceIn(20,100)/100f;val d=rho.coerceIn(0f,1f)
        return minOf(1f,r/(1f-(1f-r)*d*d))
    }
    fun apply(pixels:IntArray,width:Int,height:Int,ratio:Int):IntArray{
        if(ratio>=100||width<2||height<2||pixels.size<width*height)return pixels
        val out=IntArray(width*height)
        for(y in 0 until height)for(x in 0 until width){
            val nx=kotlin.math.abs((x+0.5f)/width*2f-1f);val ny=kotlin.math.abs((y+0.5f)/height*2f-1f)
            val g=gain(maxOf(nx,ny),ratio)
            val c=pixels[y*width+x]
            fun ch(shift:Int)=(((c shr shift) and 255)*g).toInt().coerceIn(0,255)
            out[y*width+x]=(c and 0xFF000000.toInt()) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        return out
    }
}
// Closed-loop wall calibration: nudges contrast and brightness toward a comfortable measured wall brightness.
// The camera's brightness is uncalibrated, so this is a feedback step, not a measurement.
internal object WallCalibration {
    const val LOW=40.0
    const val HIGH=65.0
    const val STEP=5
    fun next(settings:ProjectionSettings,measured:Double?):ProjectionSettings{
        if(measured==null||!measured.isFinite())return settings
        return when{
            measured<LOW->settings.copy(contrast=settings.contrast+STEP,brightness=settings.brightness+STEP).normalized()
            measured>HIGH->settings.copy(contrast=settings.contrast-STEP,brightness=settings.brightness-STEP).normalized()
            else->settings
        }
    }
    fun status(measured:Double?):String=when{
        measured==null||!measured.isFinite()->"Start the camera and point it at the wall first."
        measured<LOW->"The wall looks dim, so Skime will lift the picture."
        measured>HIGH->"The wall looks bright, so Skime will ease the picture."
        else->"The wall looks comfortable. No change needed."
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
// Projection Lab: pure measurement rules. The back camera only senses light; it never projects.
internal object ProjectionLabPolicy {
    const val BURST_MS=2000L
    val rates=listOf(2,5,10,20)
    fun rateAllowed(rate:Int)=rate in rates
    // Throw ratio a lens or projector needs for the 14-inch target image at this distance.
    fun throwRatio(distanceCM:Double)=if(distanceCM.isFinite()&&distanceCM>0)distanceCM/ProjectorGeometry.widthCM else null
    // Camera2 LENS_FOCUS_DISTANCE is in dioptres.
    fun distanceCM(diopters:Double)=if(diopters.isFinite()&&diopters>0)100/diopters else null
    // Angle between the camera axis and the wall's normal: 0 means square-on.
    fun angleDegrees(normalDot:Double)=if(normalDot.isFinite())Math.toDegrees(kotlin.math.acos(kotlin.math.abs(normalDot).coerceAtMost(1.0))) else null
    // Camera-axis elevation from TYPE_GRAVITY (vector points up): 0 is level, negative points down.
    fun elevationDegrees(gravityZ:Double,magnitude:Double)=if(magnitude.isFinite()&&magnitude>0&&gravityZ.isFinite())Math.toDegrees(kotlin.math.asin((-gravityZ/magnitude).coerceIn(-1.0,1.0))) else null
    // Mean luma, 0 to 100.
    fun brightness(luma:IntArray)=if(luma.isEmpty())null else luma.sum().toDouble()/luma.size/255*100
    // Mean absolute neighbour difference on a small luma grid, 0 to 100: higher means sharper.
    fun sharpness(luma:IntArray,width:Int,height:Int):Double?{
        if(width<2||height<2||luma.size<width*height)return null
        var total=0L;var count=0
        for(y in 0 until height-1)for(x in 0 until width-1){
            val v=luma[y*width+x]
            total+=kotlin.math.abs(v-luma[y*width+x+1])+kotlin.math.abs(v-luma[(y+1)*width+x]);count+=2
        }
        return (total.toDouble()/count/255*400).coerceAtMost(100.0)
    }
    // Counts flashes in a brightness trace with hysteresis between 40% and 60% of its range.
    fun flashes(samples:List<Double>):Int{
        val values=samples.filter{it.isFinite()}
        val low=values.minOrNull() ?: return 0;val high=values.maxOrNull() ?: return 0
        if(high-low<2)return 0
        val up=low+(high-low)*0.6;val down=low+(high-low)*0.4
        var on=false;var count=0
        for(v in values){if(!on&&v>=up){on=true;count++}else if(on&&v<=down)on=false}
        return count
    }
    fun observedRate(flashes:Int,seconds:Double)=if(seconds>0&&seconds.isFinite())flashes/seconds else 0.0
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
