package com.skime.research

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.Choreographer
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.Engine
import com.google.android.filament.Renderer
import com.google.android.filament.android.UiHelper
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.sin

/** Decorative only. No camera/torch calls. Owns exactly one ModelViewer per attached texture. */
private class PrismTexture(context:Context,private val assetName:String="prism.glb",private val ready:(Boolean)->Unit):TextureView(context) {
    private var viewer:ModelViewer?=null
    private var scheduled=false
    private var last=0L
    private var drawn=false
    private val audioScene=assetName.startsWith("audio_scene_")
    private var compositeVerified=false
    private var compositePending=false
    private var lastCompositeCheck=0L
    private var keyLightUpdate:((Float)->Unit)?=null
    var elapsed=2600f
    var tiltX=0f
    var tiltY=0f
    var audioAngle=0f
    var audioEnergy=0f
    var audioLift=0f
    var audioSpark=0f
    private val callback=object:Choreographer.FrameCallback {
        override fun doFrame(time:Long) {
            scheduled=false
            val m=viewer ?: return
            if(!isAttachedToWindow || windowVisibility!=View.VISIBLE)return
            if(time-last>=30_000_000L){
                last=time
                val p=(elapsed/2600f).coerceIn(0f,1f)
                val yaw=(1-p)*.8f+tiltY*.0174533f
                val pitch=(1-p)*.25f+tiltX*.0174533f
                try {
                    if(audioScene){
                        val angle=audioAngle.toDouble();val d=4.35-.52*audioEnergy.coerceIn(0f,1f)
                        if(width>0&&height>0)m.camera.setLensProjection(40.0,width.toDouble()/height,.05,100.0)
                        m.camera.lookAt(sin(angle)*d,sin(angle*.5)*.65+.48*audioLift.coerceIn(0f,1f),kotlin.math.cos(angle)*d,0.0,0.0,0.0,0.0,1.0,0.0)
                        keyLightUpdate?.invoke(108000f+26000f*audioSpark.coerceIn(0f,1f))
                    }else m.camera.lookAt((sin(yaw.toDouble())*3.1),sin(pitch.toDouble())*3.1,3.1,0.0,0.0,0.0,0.0,1.0,0.0)
                    m.animator?.let { a -> if(a.animationCount>0){a.applyAnimation(0,elapsed.coerceIn(0f,2600f)/1000f);a.updateBoneMatrices()} }
                    if(m.render(time) && m.progress>=1f && !drawn){drawn=true;alpha=1f;ready(true)}
                    if(drawn&&audioScene&&BuildConfig.DEBUG&&time-lastCompositeCheck>500_000_000L){
                        lastCompositeCheck=time;verifyComposedFrame()
                    }
                } catch(e:Exception) {alpha=0f;ready(false);android.util.Log.e("SkimeAudit","Filament frame failed",e);return}
            }
            schedule()
        }
    }
    init { alpha=if(audioScene)1f else 0f;isOpaque=audioScene;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    // Debug acceptance checks the actual composed app window against the TextureView,
    // not the renderer's submission flag. The isolated opaque stage has no controls on top.
    private fun verifyComposedFrame(){
        if(compositeVerified||compositePending||!isAvailable||width<48||height<48||alpha<.99f)return
        val activity=generateSequence(context){(it as? android.content.ContextWrapper)?.baseContext?.takeIf{base->base!==it}}
            .filterIsInstance<android.app.Activity>().firstOrNull() ?: return
        if(!activity.intent.getBooleanExtra("skimeGPU",false))return
        val visible=android.graphics.Rect()
        if(!getLocalVisibleRect(visible)||visible.width()<width||visible.height()<height)return
        val texture=getBitmap(48,48) ?: return
        val windowFrame=android.graphics.Bitmap.createBitmap(48,48,android.graphics.Bitmap.Config.ARGB_8888)
        val location=IntArray(2);getLocationInWindow(location)
        val rect=android.graphics.Rect(location[0],location[1],location[0]+width,location[1]+height)
        compositePending=true
        try{
            android.view.PixelCopy.request(activity.window,rect,windowFrame,{result->
                try{
                    if(result==android.view.PixelCopy.SUCCESS&&isAttachedToWindow){
                        val a=IntArray(48*48);val b=IntArray(48*48)
                        texture.getPixels(a,0,48,0,0,48,48);windowFrame.getPixels(b,0,48,0,0,48,48)
                        fun lit(c:Int):Boolean{
                            val r=(c shr 16) and 255;val g=(c shr 8) and 255;val bl=c and 255
                            return maxOf(r,g,bl)>45&&maxOf(r,g,bl)-minOf(r,g,bl)>12
                        }
                        var source=0;var overlap=0;var window=0;var error=0L
                        for(i in a.indices){
                            if(lit(a[i]))source++
                            if(lit(b[i]))window++
                            if(lit(a[i])&&lit(b[i]))overlap++
                            if(lit(a[i])||lit(b[i]))for(shift in listOf(0,8,16))error+=kotlin.math.abs(((a[i] shr shift) and 255)-((b[i] shr shift) and 255))
                        }
                        val union=source+window-overlap
                        if(source>=24&&window>=24&&overlap*100>=source*55&&union>0&&error.toDouble()/(union*3)<55){
                            compositeVerified=true
                            val scene=assetName.removePrefix("audio_scene_").removeSuffix(".glb")
                            android.util.Log.i("SkimeAudit","SKIME_GPU_COMPOSITED scene="+scene+" source="+source+" window="+window+" overlap="+overlap)
                        }
                    }
                }finally{texture.recycle();windowFrame.recycle();compositePending=false}
            },android.os.Handler(android.os.Looper.getMainLooper()))
        }catch(e:Exception){texture.recycle();windowFrame.recycle();compositePending=false;android.util.Log.w("SkimeAudit","Composited frame inspection unavailable",e)}
    }
    private fun schedule(){if(!scheduled && viewer!=null && isAttachedToWindow && windowVisibility==View.VISIBLE){scheduled=true;Choreographer.getInstance().postFrameCallback(callback)}}
    private fun cancel(){Choreographer.getInstance().removeFrameCallback(callback);scheduled=false}
    override fun onAttachedToWindow(){
        super.onAttachedToWindow()
        try {
            Utils.init()
            val gl=Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk",ignoreCase=true) || Build.HARDWARE.contains("ranchu")
            val vulkan=!gl && context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
            val engine=if(vulkan) runCatching{Engine.create(Engine.Backend.VULKAN)}.getOrElse{Engine.create(Engine.Backend.OPENGL)} else Engine.create(Engine.Backend.OPENGL)
            val helper=UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply { isOpaque=audioScene }
            val m=ModelViewer(this,engine,uiHelper=helper,manipulator=null)
            m.view.blendMode=if(audioScene)com.google.android.filament.View.BlendMode.OPAQUE else com.google.android.filament.View.BlendMode.TRANSLUCENT
            viewer=m
            m.autoPlayAnimations=false
            m.renderer.clearOptions=Renderer.ClearOptions(0.0,0.0,0.0,if(audioScene)1.0 else 0.0,0,true,true)
            val lm=engine.lightManager
            val li=lm.getInstance(m.light)
            lm.setDirection(li,-.36f,-.48f,-.8f)
            lm.setIntensity(li,110000f)
            keyLightUpdate={intensity->lm.setIntensity(li,intensity)}
            val bytes=context.assets.open(assetName).use{it.readBytes()}
            val buffer=ByteBuffer.allocateDirect(bytes.size).apply{put(bytes);rewind()}
            m.loadModelGlb(buffer)
            if(m.asset==null)throw IllegalStateException("GLB not loaded")
            schedule()
        } catch(e:Exception){alpha=0f;ready(false)}
        catch(e:LinkageError){alpha=0f;ready(false)}
    }
    override fun onWindowVisibilityChanged(visibility:Int){super.onWindowVisibilityChanged(visibility);if(visibility==View.VISIBLE)schedule() else cancel()}
    override fun onDetachedFromWindow(){cancel();keyLightUpdate=null;viewer=null;drawn=false;compositeVerified=false;super.onDetachedFromWindow()}
}
@Composable internal fun PrismGpu(modifier:Modifier=Modifier,elapsed:Float=2600f,tiltX:Float=0f,tiltY:Float=0f,enabled:Boolean=true) {
    val context=androidx.compose.ui.platform.LocalContext.current
    val simulated=Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk",ignoreCase=true) || Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")
    val gpuAvailable=!simulated || ((context as? android.app.Activity)?.intent?.getBooleanExtra("skimeGPU",false)==true)
    Box(modifier){
        var ready by remember(enabled){mutableStateOf(false)}
        if(!ready || !enabled || !gpuAvailable)PrismMark(Modifier.fillMaxSize(),elapsed,tiltX,tiltY)
        if(enabled && gpuAvailable) AndroidView(factory={ctx->PrismTexture(ctx){ready=it}},modifier=Modifier.fillMaxSize(),update={it.elapsed=elapsed;it.tiltX=tiltX;it.tiltY=tiltY})
    }
}

@Composable internal fun AudioGpuScene(scene:Int,angle:Float,energy:Float,lift:Float,spark:Float,modifier:Modifier=Modifier){
    val context=androidx.compose.ui.platform.LocalContext.current
    val simulated=Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk",ignoreCase=true) || Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")
    val available=!simulated || ((context as? android.app.Activity)?.intent?.getBooleanExtra("skimeGPU",false)==true)
    if(available)key(scene){
        AndroidView(factory={ctx->PrismTexture(ctx,"audio_scene_"+scene+".glb"){ready->if(BuildConfig.DEBUG&&ready)android.util.Log.i("SkimeAudit","SKIME_GPU_FRAME scene="+scene)}},modifier=modifier,update={it.audioAngle=angle;it.audioEnergy=energy;it.audioLift=lift;it.audioSpark=spark})
    }
}
