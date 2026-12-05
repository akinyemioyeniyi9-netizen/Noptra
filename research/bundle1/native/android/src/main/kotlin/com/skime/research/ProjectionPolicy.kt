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
// Close-range glow: a screen held a few centimetres from a wall lights it with no lens, so every lit pixel
// spreads into a soft patch. These rules size the coarse picture the wall can show and read the camera's
// measurements. Light is linear, so lit zones add up and the matrix h is the camera's response to each zone.
internal object GlowPolicy {
    const val SCREEN_WIDTH_CM=14.0
    const val SCREEN_HEIGHT_CM=6.5
    const val SPREAD_FACTOR=1.29           // half-intensity width of a lit pixel as a multiple of the screen-to-wall gap (Lambertian estimate)
    val gaps=listOf(1,2,3,5,10)
    const val COUNTDOWN_MS=6000L
    const val SETTLE_MS=2000L
    const val BASELINE_MS=1500L
    const val ZONE_MS=1500L
    const val SETTLE_BEFORE_MEASURE_MS=500L
    const val PICTURE_MS=10000L
    const val MIN_SIGNAL=8.0               // smallest total camera response, in 0-255 grey levels, that counts as a measurement
    class Picture(val name:String,val rows:List<String>)
    val pictures=listOf(
        Picture("Arrow",listOf("....#.....","....##....","##########","....##....","....#.....")),
        Picture("Plus",listOf("....##....","....##....","##########","....##....","....##....")),
        Picture("Left half",listOf("#####.....","#####.....","#####.....","#####.....","#####....."))
    )
    fun spreadCM(gapCM:Double)=if(gapCM.isFinite()&&gapCM>0)SPREAD_FACTOR*gapCM else SPREAD_FACTOR
    // Coarse zones the wall can show at this gap: the screen's size divided by one patch width.
    fun zones(gapCM:Double):Pair<Int,Int>{
        val spread=spreadCM(gapCM)
        return Pair(Math.round(SCREEN_WIDTH_CM/spread).toInt().coerceAtLeast(1),Math.round(SCREEN_HEIGHT_CM/spread).toInt().coerceAtLeast(1))
    }
    // Brightness 0 to 1 for each coarse zone (row by row) of a picture drawn on a finer grid.
    fun cells(picture:List<String>,cols:Int,rows:Int):List<Double>{
        val width=picture.firstOrNull()?.length ?: 0
        if(cols<=0||rows<=0||width==0||picture.any{it.length!=width})return emptyList()
        val out=ArrayList<Double>()
        for(cy in 0 until rows)for(cx in 0 until cols){
            var lit=0
            for(j in 0 until 5)for(i in 0 until 5){
                val x=((cx+(i+0.5)/5)/cols*width).toInt().coerceAtMost(width-1)
                val y=((cy+(j+0.5)/5)/rows*picture.size).toInt().coerceAtMost(picture.size-1)
                if(picture[y][x]=='#')lit++
            }
            out.add(lit/25.0)
        }
        return out
    }
    // Mean of a grid's four quarters in the order top-left, top-right, bottom-left, bottom-right.
    fun regionMeans(grid:DoubleArray,width:Int,height:Int):DoubleArray?{
        if(width<2||height<2||grid.size<width*height)return null
        val sums=DoubleArray(4);val counts=DoubleArray(4)
        for(y in 0 until height)for(x in 0 until width){
            val region=(if(y<height/2)0 else 2)+(if(x<width/2)0 else 1)
            sums[region]+=grid[y*width+x];counts[region]+=1.0
        }
        return DoubleArray(4){sums[it]/counts[it]}
    }
    // How well two lit zones can be told apart in the camera's view, 0 to 1. h[r][c] is camera quarter r's response to
    // screen quarter c with the dark baseline removed. The camera's axes may be turned against the screen's, so the
    // best of the four pairings counts. Null when too little light reached the camera.
    fun separation(h:List<DoubleArray>):Double?{
        if(h.size!=4||h.any{it.size!=4})return null
        val signal=h.sumOf{row->row.sumOf{kotlin.math.abs(it)}}
        if(signal<MIN_SIGNAL)return null
        fun sum(rows:List<Int>,cols:List<Int>)=rows.sumOf{r->cols.sumOf{c->h[r][c]}}
        fun split(camA:List<Int>,zoneA:List<Int>,zoneB:List<Int>,camB:List<Int>)=
            kotlin.math.abs((sum(camA,zoneA)-sum(camA,zoneB))-(sum(camB,zoneA)-sum(camB,zoneB)))/signal
        val left=listOf(0,2);val right=listOf(1,3);val top=listOf(0,1);val bottom=listOf(2,3)
        return listOf(split(left,left,right,right),split(top,left,right,bottom),split(left,top,bottom,right),split(top,top,bottom,bottom)).max()
    }
    fun verdict(separation:Double?)=when{
        separation==null->"Not enough light reached the camera"
        separation>=0.6->"Zones resolved"
        separation>=0.25->"Blurry but distinguishable"
        else->"One blob"
    }
    // Singular values of a small matrix (rows of equal length), largest first, from the eigenvalues of HᵀH.
    fun singularValues(h:List<DoubleArray>):List<Double>{
        val n=h.firstOrNull()?.size ?: return emptyList()
        if(n==0||h.any{it.size!=n})return emptyList()
        val a=Array(n){i->DoubleArray(n){j->h.sumOf{it[i]*it[j]}}}
        repeat(60){
            var off=0.0
            for(i in 0 until n)for(j in 0 until n)if(i!=j)off+=a[i][j]*a[i][j]
            if(off<1e-18)return@repeat
            for(p in 0 until n-1)for(q in p+1 until n){
                if(kotlin.math.abs(a[p][q])<=1e-15)continue
                val theta=(a[q][q]-a[p][p])/(2*a[p][q])
                val t=(if(theta>=0)1.0 else -1.0)/(kotlin.math.abs(theta)+kotlin.math.sqrt(theta*theta+1))
                val c=1/kotlin.math.sqrt(t*t+1);val s=t*c
                for(k in 0 until n){val x=a[k][p];val y=a[k][q];a[k][p]=c*x-s*y;a[k][q]=s*x+c*y}
                for(k in 0 until n){val x=a[p][k];val y=a[q][k];a[p][k]=c*x-s*y;a[q][k]=s*x+c*y}
            }
        }
        return (0 until n).map{kotlin.math.sqrt(a[it][it].coerceAtLeast(0.0))}.sortedDescending()
    }
    // Singular values above 10% of the largest, when the largest is a real signal.
    fun effectiveRank(h:List<DoubleArray>):Int{
        val values=singularValues(h)
        val top=values.firstOrNull() ?: return 0
        return if(top<MIN_SIGNAL)0 else values.count{it>=top*0.1}
    }
    // Magnifier evenness. Edge-to-centre brightness of the bright patch in the camera's view, with the dark baseline removed.
    fun edgeRatio(grid:DoubleArray,baseline:DoubleArray,width:Int,height:Int):Double?{
        if(width<4||height<4||grid.size<width*height||baseline.size<width*height)return null
        val diff=DoubleArray(width*height){kotlin.math.max(0.0,grid[it]-baseline[it])}
        val peak=diff.max()
        if(peak<8)return null
        var minX=width;var maxX=-1;var minY=height;var maxY=-1
        for(y in 0 until height)for(x in 0 until width)if(diff[y*width+x]>=peak*0.25){minX=minOf(minX,x);maxX=maxOf(maxX,x);minY=minOf(minY,y);maxY=maxOf(maxY,y)}
        if(maxX-minX<3||maxY-minY<3)return null
        val cx=(minX+maxX)/2.0;val cy=(minY+maxY)/2.0;val hw=(maxX-minX)/2.0;val hh=(maxY-minY)/2.0
        var centre=0.0;var centreN=0.0;var edge=0.0;var edgeN=0.0
        for(y in minY..maxY)for(x in minX..maxX){
            val rho=kotlin.math.max(kotlin.math.abs(x-cx)/hw,kotlin.math.abs(y-cy)/hh)
            if(rho<=0.3){centre+=diff[y*width+x];centreN+=1}else if(rho>=0.8){edge+=diff[y*width+x];edgeN+=1}
        }
        if(centreN==0.0||edgeN==0.0||centre<=0)return null
        return (edge/edgeN)/(centre/centreN)
    }
    // Multiplier 0 to 1 applied to the picture so the dim edges match the centre. rho is 0 at the centre and 1 at the edge.
    fun evenGain(rho:Double,edgeRatio:Double):Double{
        val r=(if(edgeRatio.isFinite())edgeRatio else 1.0).coerceIn(0.2,1.0);val d=(if(rho.isFinite())rho else 0.0).coerceIn(0.0,1.0)
        return kotlin.math.min(1.0,r/(1-(1-r)*d*d))
    }
    // Share of the light kept after evening out the picture.
    fun lightKept(edgeRatio:Double):Double{
        var total=0.0
        for(i in 0 until 21)for(j in 0 until 21)total+=evenGain(kotlin.math.max(kotlin.math.abs(i-10),kotlin.math.abs(j-10))/10.0,edgeRatio)
        return total/441
    }
}
