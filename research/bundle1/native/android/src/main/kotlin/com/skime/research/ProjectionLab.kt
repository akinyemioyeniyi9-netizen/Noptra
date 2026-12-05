package com.skime.research

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

// Readings shared between the camera threads and Compose.
private class LabReadings{
    var brightness by mutableStateOf<Double?>(null)
    var sharpness by mutableStateOf<Double?>(null)
    var distanceCM by mutableStateOf<Double?>(null)
    var elevation by mutableStateOf<Double?>(null)
    val trace=java.util.Collections.synchronizedList(mutableListOf<Double>())
    @Volatile var recording=false
}

// Projection Lab: the back camera senses the wall (distance, tilt, brightness, focus) and the torch
// can be tested. Neither can put a picture on the wall: the camera only takes light in.
@OptIn(ExperimentalCamera2Interop::class)
@Composable internal fun ProjectionLabScreen(lab:OpticalLab,library:StudioLibrary){
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val readings=remember{LabReadings()}
    var granted by remember{mutableStateOf(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)}
    var running by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf("Camera off")}
    var camera by remember{mutableStateOf<Camera?>(null)}
    var calibrated by remember{mutableStateOf(false)}
    var torchOn by remember{mutableStateOf(false)}
    var flashAck by remember{mutableStateOf(false)}
    var rate by remember{mutableIntStateOf(5)}
    var bursting by remember{mutableStateOf(false)}
    val results=remember{mutableStateListOf<String>()}
    var idea by remember{mutableStateOf("")}
    val glow=remember{GlowRunner()}
    var glowGap by remember{mutableIntStateOf(2)}
    var glowPicture by remember{mutableIntStateOf(0)}
    var glowPending by remember{mutableStateOf<(()->Unit)?>(null)}
    val glowPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        granted=ok
        if(ok)glowPending?.invoke() else glow.results.add(0,"Camera access was declined. Allow it in Settings to measure.")
        glowPending=null
    }
    // The measurements need the front camera, so ask for it first and start once it is allowed.
    fun measure(start:()->Unit){if(granted)start() else{glowPending=start;glowPermission.launch(Manifest.permission.CAMERA)}}
    DisposableEffect(Unit){onDispose{glow.cancel()}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        granted=ok;if(ok)running=true else note="Camera access was declined. Allow it in Settings to use the Lab."
    }
    fun torch(on:Boolean):Boolean{
        val c=camera
        if(c==null||!c.cameraInfo.hasFlashUnit()){if(on)note="This phone has no controllable torch.";torchOn=false;return false}
        c.cameraControl.enableTorch(on);torchOn=on;return true
    }
    // Tilt of the camera axis from the gravity sensor; a level phone faces a vertical wall square-on.
    DisposableEffect(running){
        val sensors=context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gravity=sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener=object:SensorEventListener{
            override fun onSensorChanged(event:SensorEvent){
                val (x,y,z)=Triple(event.values[0].toDouble(),event.values[1].toDouble(),event.values[2].toDouble())
                readings.elevation=ProjectionLabPolicy.elevationDegrees(z,kotlin.math.sqrt(x*x+y*y+z*z))
            }
            override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int){}
        }
        if(running&&gravity!=null)sensors?.registerListener(listener,gravity,SensorManager.SENSOR_DELAY_UI)
        onDispose{sensors?.unregisterListener(listener);readings.elevation=null}
    }
    DisposableEffect(Unit){onDispose{runCatching{camera?.cameraControl?.enableTorch(false)}}}
    GlowRunDialog(glow)
    PrismPanel("01 / BACK CAMERA","Live view"){
        Text("The back camera can only see. It measures your wall and tests the torch, but it can't put a picture on the wall.")
        if(running&&granted){
            AndroidView(factory={ctx->
                val view=PreviewView(ctx)
                val analysisThread=Executors.newSingleThreadExecutor()
                val future=ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    runCatching{
                        val provider=future.get()
                        val previewBuilder=Preview.Builder()
                        Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(object:CameraCaptureSession.CaptureCallback(){
                            override fun onCaptureCompleted(session:CameraCaptureSession,request:CaptureRequest,result:TotalCaptureResult){
                                val diopters=result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.toDouble() ?: return
                                readings.distanceCM=ProjectionLabPolicy.distanceCM(diopters)
                            }
                        })
                        val preview=previewBuilder.build().also{it.setSurfaceProvider(view.surfaceProvider)}
                        val analysis=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                        analysis.setAnalyzer(analysisThread){image->
                            runCatching{
                                val plane=image.planes[0];val buffer=plane.buffer;val row=plane.rowStride;val pixel=plane.pixelStride
                                val gw=64;val gh=48;val grid=IntArray(gw*gh)
                                // The grid covers the central half of the frame, where an image would land.
                                for(y in 0 until gh)for(x in 0 until gw){
                                    val px=image.width/4+x*(image.width/2)/gw;val py=image.height/4+y*(image.height/2)/gh
                                    grid[y*gw+x]=buffer.get(py*row+px*pixel).toInt() and 0xFF
                                }
                                if(readings.recording)ProjectionLabPolicy.brightness(grid.copyOfRange((gh/2-4)*gw,(gh/2+4)*gw))?.let{readings.trace.add(it)}
                                readings.brightness=ProjectionLabPolicy.brightness(grid)
                                readings.sharpness=ProjectionLabPolicy.sharpness(grid,gw,gh)
                            }
                            image.close()
                        }
                        provider.unbindAll()
                        val bound=provider.bindToLifecycle(owner,CameraSelector.DEFAULT_BACK_CAMERA,preview,analysis)
                        calibrated=Camera2CameraInfo.from(bound.cameraInfo).getCameraCharacteristic(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION)?.let{it!=CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED}==true
                        camera=bound;note="Point the back camera at the wall."
                    }.onFailure{note="The back camera could not start: "+(it.message ?: "unknown error");running=false}
                },ContextCompat.getMainExecutor(ctx))
                view
            },onRelease={runCatching{ProcessCameraProvider.getInstance(context).get().unbindAll()};camera=null;torchOn=false},
                modifier=Modifier.fillMaxWidth().aspectRatio(3f/4f).clip(RoundedCornerShape(SkimeTokens.radiusControl)).semantics{contentDescription="Live back camera view"})
        }
        Text(note,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick={
            if(running){torch(false);running=false;note="Camera off";readings.distanceCM=null}
            else if(granted){running=true}else permission.launch(Manifest.permission.CAMERA)
        },modifier=Modifier.heightIn(min=48.dp)){Text(if(running)"Stop camera" else "Start camera")}
    }
    PrismPanel("02 / WALL","Distance, tilt, light and focus"){
        fun show(value:Double?,unit:String,decimals:Int=0)=value?.let{String.format(java.util.Locale.ROOT,"%.${decimals}f",it)+unit} ?: "—"
        Text("Distance: "+show(readings.distanceCM," cm")+if(readings.distanceCM!=null&&!calibrated)" (lens estimate)" else "")
        Text("Camera tilt: "+show(readings.elevation,"°"))
        Text("Brightness: "+show(readings.brightness," / 100"))
        Text("Sharpness: "+show(readings.sharpness," / 100"))
        Text("Throw ratio for 14 in: "+show(readings.distanceCM?.let{ProjectionLabPolicy.throwRatio(it)},"",2))
        Text(WallCalibration.status(readings.brightness),style=MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick={library.updateProjection(WallCalibration.next(library.projection,readings.brightness))},enabled=readings.brightness!=null,modifier=Modifier.heightIn(min=48.dp)){Text("Nudge picture to this wall")}
        Text("Distance comes from the camera's focus and is approximate. Tilt 0° means level, which faces an upright wall square-on. Readings are not calibrated measurements.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    PrismPanel("03 / TORCH","Steady light and cues"){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton(onClick={
                if(torchOn)torch(false)
                else if(torch(true))scope.launch{delay(LabPolicy.DURATION_MS);torch(false)}
            },enabled=running&&!bursting,modifier=Modifier.heightIn(min=48.dp)){Text(if(torchOn)"Torch off" else "Torch on")}
            OutlinedButton(onClick={if(torch(true))scope.launch{delay(150);torch(false)}},enabled=running&&!torchOn&&!bursting,modifier=Modifier.heightIn(min=48.dp)){Text("Slide cue flash")}
        }
        Text("Never aim at eyes. Steady light turns off after 15 seconds. The camera controls the torch at the phone's default level.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    PrismPanel("04 / FLASH TEST","How fast can this torch blink?"){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            ProjectionLabPolicy.rates.forEach{r->FilterChip(selected=rate==r,onClick={rate=r},enabled=!bursting,label={Text("$r / s")},modifier=Modifier.heightIn(min=48.dp))}
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text("No one nearby is sensitive to flashing light, and the torch faces the wall",Modifier.weight(1f))
            Switch(checked=flashAck,onCheckedChange={flashAck=it},enabled=!bursting)
        }
        Button(onClick={
            if(!ProjectionLabPolicy.rateAllowed(rate))return@Button
            bursting=true;torch(false);readings.trace.clear();readings.recording=true
            scope.launch{
                val half=500L/rate
                val started=android.os.SystemClock.elapsedRealtime()
                var on=false
                while(android.os.SystemClock.elapsedRealtime()-started<ProjectionLabPolicy.BURST_MS){on=!on;if(!torch(on))break;delay(half)}
                torch(false);delay(200);readings.recording=false
                val seconds=(android.os.SystemClock.elapsedRealtime()-started)/1000.0
                val seen=ProjectionLabPolicy.flashes(synchronized(readings.trace){readings.trace.toList()})
                results.add(0,String.format(java.util.Locale.ROOT,"Asked %d flashes/s · camera saw %.1f/s (%d flashes in %.1f s)",rate,ProjectionLabPolicy.observedRate(seen,seconds),seen,seconds))
                bursting=false
            }
        },enabled=running&&flashAck&&!bursting,modifier=Modifier.heightIn(min=48.dp)){Text(if(bursting)"Flashing…" else "Run 2-second flash test")}
        Text("Point the camera at the torch spot on the wall. The camera counts up to about 15 flashes a second.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        results.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
    }
    PrismPanel("06 / CLOSE-RANGE GLOW","A real, very small projection"){
        val zones=GlowPolicy.zones(glowGap.toDouble())
        Text("Hold the screen facing a plain wall a few centimetres away, in a dim room. With no lens, each lit pixel spreads into a soft patch about ${GlowPolicy.SPREAD_FACTOR} times the distance wide. The wall shows a coarse, blurry picture of about ${zones.first} × ${zones.second} zones. It is a glow, not a sharp image.")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            GlowPolicy.gaps.forEach{g->FilterChip(selected=glowGap==g,onClick={glowGap=g},label={Text("$g cm")},modifier=Modifier.heightIn(min=48.dp))}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            GlowPolicy.pictures.forEachIndexed{i,picture->FilterChip(selected=glowPicture==i,onClick={glowPicture=i},label={Text(picture.name)},modifier=Modifier.heightIn(min=48.dp))}
        }
        Button(onClick={glow.startPicture(scope,glowPicture,glowGap)},enabled=!running&&!glow.running,modifier=Modifier.heightIn(min=48.dp)){Text("Show glow picture (10 s)")}
        OutlinedButton(onClick={measure{glow.startGlow(scope,context,owner,glowGap)}},enabled=!running&&!glow.running,modifier=Modifier.heightIn(min=48.dp)){Text("Measure the glow with the front camera")}
        Text("A 6-second countdown lets you place the phone. The test takes about 15 seconds at full screen brightness, with no flashing. The front camera faces the wall and counts how well four screen zones can be told apart. At very close range it sees little wall, so treat the number as a trend. Stop the back camera first.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        glow.results.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
    }
    PrismPanel("07 / MAGNIFIER EVENNESS","Even out a magnifier's dim edges"){
        Text("With a household magnifier in front of the screen, the picture is dimmer at the edges. The front camera sees the patch on the wall, measures the edge against the centre, then the screen dims its centre to match. This evens the picture and costs some light.")
        OutlinedButton(onClick={measure{glow.startEvenness(scope,context,owner)}},enabled=!running&&!glow.running,modifier=Modifier.heightIn(min=48.dp)){Text("Measure and correct (about 20 s)")}
        Text("Set up Magnifier mode first, in a dark room. The result appears under the close-range glow results.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    PrismPanel("05 / YOUR IDEA","Try it and record what happened"){
        OutlinedTextField(value=idea,onValueChange={idea=it.take(500)},label={Text("What did you try and what did you see?")},modifier=Modifier.fillMaxWidth(),minLines=3)
        Button(onClick={
            readings.distanceCM?.let{lab.distance=it.toInt().coerceIn(5,50)}
            fun show(value:Double?)=value?.let{String.format(java.util.Locale.ROOT,"%.0f",it)} ?: "—"
            lab.save(idea+"\nLab readings: distance "+show(readings.distanceCM)+" cm, tilt "+show(readings.elevation)+"°, brightness "+show(readings.brightness)+", sharpness "+show(readings.sharpness)+(results.firstOrNull()?.let{"\n"+it} ?: ""))
            idea=""
        },enabled=idea.isNotBlank(),modifier=Modifier.heightIn(min=48.dp)){Text("Save with current readings")}
        Text("Saved notes appear in Device observations.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
