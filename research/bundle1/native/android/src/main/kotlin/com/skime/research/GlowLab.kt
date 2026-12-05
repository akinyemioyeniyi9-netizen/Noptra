package com.skime.research

import android.content.Context
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume

// Close-range glow experiments for the Projection Lab. The screen faces a wall a few centimetres away, so every lit
// pixel spreads into a soft patch and the wall shows a coarse picture. The front camera, which faces the same wall,
// measures how much of that survives. The camera only measures: nothing here is a sharp projected image.
@OptIn(ExperimentalCamera2Interop::class)
internal class GlowSampler {
    companion object{const val W=16;const val H=12}
    private val executor=Executors.newSingleThreadExecutor()
    private var provider:ProcessCameraProvider?=null
    private var camera:Camera?=null
    private val gate=Any()
    private val sums=DoubleArray(W*H)
    private var frames=0
    @Volatile private var collecting=false

    fun start(context:Context,owner:LifecycleOwner,done:(Boolean)->Unit){
        val future=ProcessCameraProvider.getInstance(context)
        future.addListener({
            val ok=runCatching{
                val p=future.get();provider=p
                val analysis=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor){image->
                    runCatching{
                        val plane=image.planes[0];val buffer=plane.buffer;val row=plane.rowStride;val pixel=plane.pixelStride
                        val width=image.width;val height=image.height
                        val grid=DoubleArray(W*H)
                        for(gy in 0 until H)for(gx in 0 until W){
                            val x0=gx*width/W;val x1=(gx+1)*width/W;val y0=gy*height/H;val y1=(gy+1)*height/H
                            val stepX=maxOf(1,(x1-x0)/4);val stepY=maxOf(1,(y1-y0)/4)
                            var total=0;var count=0
                            var y=y0
                            while(y<y1){var x=x0;while(x<x1){total+=buffer.get(y*row+x*pixel).toInt() and 0xFF;count++;x+=stepX};y+=stepY}
                            grid[gy*W+gx]=if(count>0)total.toDouble()/count else 0.0
                        }
                        synchronized(gate){if(collecting){for(i in grid.indices)sums[i]+=grid[i];frames++}}
                    }
                    image.close()
                }
                p.unbindAll()
                camera=p.bindToLifecycle(owner,CameraSelector.DEFAULT_FRONT_CAMERA,analysis)
                true
            }.getOrDefault(false)
            done(ok)
        },ContextCompat.getMainExecutor(context))
    }
    // Fixes the camera's exposure so that dim and bright patterns are compared on the same scale.
    fun lockExposure(){
        val c=camera ?: return
        runCatching{Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(CaptureRequestOptions.Builder().setCaptureRequestOption(android.hardware.camera2.CaptureRequest.CONTROL_AE_LOCK,true).build())}
    }
    fun begin(){synchronized(gate){sums.fill(0.0);frames=0;collecting=true}}
    fun end():DoubleArray?=synchronized(gate){collecting=false;if(frames>0)DoubleArray(W*H){sums[it]/frames} else null}
    fun stop(){runCatching{provider?.unbindAll()};camera=null;executor.shutdown()}
}

internal class GlowFrame(val kind:Kind,val index:Int=0,val value:Double=0.0,val text:String=""){
    enum class Kind{BLACK,WHITE,ZONE,PICTURE,CORRECTED,HINT}
}

internal class GlowRunner {
    var frame by mutableStateOf(GlowFrame(GlowFrame.Kind.BLACK))
    var running by mutableStateOf(false)
    val results=mutableStateListOf<String>()
    private var job:Job?=null
    private var sampler:GlowSampler?=null
    fun cancel(){job?.cancel()}

    private fun session(scope:CoroutineScope,block:suspend()->String?){
        if(running)return
        running=true;frame=GlowFrame(GlowFrame.Kind.BLACK)
        job=scope.launch{
            val message=try{block()}catch(e:CancellationException){"Stopped before finishing."}catch(e:Exception){"The test could not finish: "+(e.message ?: "unknown error")}
            sampler?.stop();sampler=null
            frame=GlowFrame(GlowFrame.Kind.BLACK);running=false
            if(message!=null)results.add(0,message)
        }
    }
    // Shows a hint while the user positions the phone, then lets the camera settle on a bright screen and fixes its exposure.
    private suspend fun prepare(context:Context,owner:LifecycleOwner,hint:String):GlowSampler?{
        val camera=GlowSampler();sampler=camera
        val ok=suspendCancellableCoroutine<Boolean>{c->camera.start(context,owner){if(c.isActive)c.resume(it)}}
        if(!ok)return null
        frame=GlowFrame(GlowFrame.Kind.HINT,text=hint);delay(GlowPolicy.COUNTDOWN_MS)
        frame=GlowFrame(GlowFrame.Kind.WHITE);delay(GlowPolicy.SETTLE_MS)
        camera.lockExposure();delay(300)
        return camera
    }
    private suspend fun capture(camera:GlowSampler,shown:GlowFrame,ms:Long):DoubleArray?{
        frame=shown;delay(GlowPolicy.SETTLE_BEFORE_MEASURE_MS)
        camera.begin();delay(maxOf(300L,ms-GlowPolicy.SETTLE_BEFORE_MEASURE_MS))
        return camera.end()
    }
    private val noCamera="The front camera is not available or was declined, so nothing was measured."
    private val unfinished="The measurement did not finish."

    fun startGlow(scope:CoroutineScope,context:Context,owner:LifecycleOwner,gap:Int)=session(scope){
        val zones=GlowPolicy.zones(gap.toDouble())
        val camera=prepare(context,owner,"Hold the screen facing a plain wall, $gap cm away, in a dim room.") ?: return@session noCamera
        val base=capture(camera,GlowFrame(GlowFrame.Kind.BLACK),GlowPolicy.BASELINE_MS) ?: return@session unfinished
        val baseRegions=GlowPolicy.regionMeans(base,GlowSampler.W,GlowSampler.H) ?: return@session unfinished
        val h=List(4){DoubleArray(4)}
        for(zone in 0 until 4){
            val grid=capture(camera,GlowFrame(GlowFrame.Kind.ZONE,index=zone),GlowPolicy.ZONE_MS) ?: return@session unfinished
            val regions=GlowPolicy.regionMeans(grid,GlowSampler.W,GlowSampler.H) ?: return@session unfinished
            for(row in 0 until 4)h[row][zone]=regions[row]-baseRegions[row]
        }
        val separation=GlowPolicy.separation(h)
        val percent=separation?.let{String.format(java.util.Locale.ROOT,"%.0f%%",it*100)} ?: "—"
        "Glow at $gap cm: ${GlowPolicy.verdict(separation)}. Separation $percent, ${GlowPolicy.effectiveRank(h)} of 4 screen zones told apart. Expect about ${zones.first} × ${zones.second} coarse zones."
    }
    fun startEvenness(scope:CoroutineScope,context:Context,owner:LifecycleOwner)=session(scope){
        val camera=prepare(context,owner,"Point the screen through the magnifier at the wall, as in Magnifier mode.") ?: return@session noCamera
        val base=capture(camera,GlowFrame(GlowFrame.Kind.BLACK),GlowPolicy.BASELINE_MS) ?: return@session unfinished
        val white=capture(camera,GlowFrame(GlowFrame.Kind.WHITE),2000) ?: return@session unfinished
        val ratio=GlowPolicy.edgeRatio(white,base,GlowSampler.W,GlowSampler.H) ?: return@session "The bright patch was not found. Try a darker room or move the wall closer to the lens focus."
        val fixed=capture(camera,GlowFrame(GlowFrame.Kind.CORRECTED,value=ratio),2000) ?: return@session unfinished
        val after=GlowPolicy.edgeRatio(fixed,base,GlowSampler.W,GlowSampler.H)
        val kept=GlowPolicy.lightKept(ratio)
        val afterText=after?.let{String.format(java.util.Locale.ROOT,"%.0f%%",minOf(1.0,it)*100)} ?: "not measured"
        String.format(java.util.Locale.ROOT,"Magnifier evenness: edges were %.0f%% as bright as the centre. After correction: %s. Costs about %.0f%% of the light.",minOf(1.0,ratio)*100,afterText,(1-kept)*100)
    }
    fun startPicture(scope:CoroutineScope,index:Int,gap:Int)=session(scope){
        val zones=GlowPolicy.zones(gap.toDouble())
        val picture=GlowPolicy.pictures[index.coerceIn(0,GlowPolicy.pictures.size-1)]
        frame=GlowFrame(GlowFrame.Kind.HINT,text="Hold the screen facing a plain wall, $gap cm away, in a dim room.");delay(GlowPolicy.COUNTDOWN_MS)
        frame=GlowFrame(GlowFrame.Kind.PICTURE,index=index,value=gap.toDouble());delay(GlowPolicy.PICTURE_MS)
        "Showed \"${picture.name}\" as ${zones.first} × ${zones.second} coarse zones at $gap cm. Not measured."
    }
}

// Screens treat grey values as gamma-encoded, so linear light is converted before drawing.
private fun drive(linear:Double):Color{val g=Math.pow(linear.coerceIn(0.0,1.0),1/2.2).toFloat();return Color(g,g,g)}

@Composable internal fun GlowRunDialog(runner:GlowRunner){
    if(!runner.running)return
    Dialog(onDismissRequest={runner.cancel()},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnClickOutside=false)){
        ProjectorModeEffect(true)
        val frame=runner.frame
        Box(Modifier.fillMaxSize().background(Color.Black).semantics{contentDescription="Close-range glow test is running"}){
            Canvas(Modifier.fillMaxSize()){
                when(frame.kind){
                    GlowFrame.Kind.WHITE->drawRect(Color.White,Offset.Zero,size)
                    GlowFrame.Kind.ZONE->{
                        val w=size.width/2;val h=size.height/2
                        drawRect(Color.White,Offset((frame.index%2)*w,(frame.index/2)*h),Size(w,h))
                    }
                    GlowFrame.Kind.PICTURE->{
                        val zones=GlowPolicy.zones(frame.value)
                        val levels=GlowPolicy.cells(GlowPolicy.pictures[frame.index.coerceIn(0,GlowPolicy.pictures.size-1)].rows,zones.first,zones.second)
                        val w=size.width/zones.first;val h=size.height/zones.second
                        levels.forEachIndexed{n,level->drawRect(drive(level),Offset((n%zones.first)*w,(n/zones.first)*h),Size(w+0.5f,h+0.5f))}
                    }
                    GlowFrame.Kind.CORRECTED->{
                        val cols=32;val rows=16;val w=size.width/cols;val h=size.height/rows
                        for(y in 0 until rows)for(x in 0 until cols){
                            val nx=kotlin.math.abs((x+0.5)/cols*2-1);val ny=kotlin.math.abs((y+0.5)/rows*2-1)
                            drawRect(drive(GlowPolicy.evenGain(kotlin.math.max(nx,ny),frame.value)),Offset(x*w,y*h),Size(w+0.5f,h+0.5f))
                        }
                    }
                    else->{}
                }
            }
            if(frame.kind==GlowFrame.Kind.HINT)Text(frame.text,Modifier.align(Alignment.Center).padding(40.dp),color=Color(0.55f,0.55f,0.55f),fontSize=20.sp,textAlign=TextAlign.Center)
        }
    }
}
