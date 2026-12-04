package com.skime.research
import android.media.MediaExtractor
import android.media.MediaCodec
import android.media.MediaFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import android.os.PowerManager
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.*

internal data class AudioLevels(val bass:Float=0f,val mid:Float=0f,val high:Float=0f,val amplitude:Float=0f)
// Bounded local PCM sample around the current playback position.
private fun sample(file:File,positionMs:Float):AudioLevels {
    val ex=MediaExtractor();var codec:MediaCodec?=null
    try {
        ex.setDataSource(file.path)
        val track=(0 until ex.trackCount).firstOrNull{ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true} ?: return AudioLevels()
        val format=ex.getTrackFormat(track);val mime=format.getString(MediaFormat.KEY_MIME) ?: return AudioLevels()
        ex.selectTrack(track);ex.seekTo((positionMs*1000).toLong(),MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val decoder=MediaCodec.createDecoderByType(mime);codec=decoder;decoder.configure(format,null,null,0);decoder.start()
        val info=MediaCodec.BufferInfo();var ended=false;var count=0;var low=0.0;var fast=0.0;var bass=0.0;var mid=0.0;var high=0.0;var energy=0.0
        repeat(32){
            if(!ended){
                val input=decoder.dequeueInputBuffer(2000)
                if(input>=0){
                    val buf=decoder.getInputBuffer(input) ?: return AudioLevels();buf.clear()
                    val bytes=ex.readSampleData(buf,0)
                    if(bytes<0){decoder.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);ended=true}
                    else{decoder.queueInputBuffer(input,0,bytes,ex.sampleTime,0);ex.advance()}
                }
            }
            val output=decoder.dequeueOutputBuffer(info,2000)
            if(output>=0){
                val buf=decoder.getOutputBuffer(output)
                if(buf!=null&&info.size>1){
                    buf.order(java.nio.ByteOrder.LITTLE_ENDIAN);buf.position(info.offset);buf.limit(info.offset+info.size)
                    while(buf.remaining()>=2&&count<4096){
                        val x=buf.short/32768.0;low+=.035*(x-low);fast+=.25*(x-fast)
                        bass+=low*low;mid+=(fast-low)*(fast-low);high+=(x-fast)*(x-fast);energy+=x*x;count++
                    }
                }
                decoder.releaseOutputBuffer(output,false)
                if(count>=2048){
                    fun rms(e:Double)=min(1.0,sqrt(e/count)*4).toFloat()
                    return AudioLevels(rms(bass),rms(mid),rms(high),rms(energy))
                }
            }
        }
    }catch(_:Exception){}finally{runCatching{codec?.release()};runCatching{ex.release()}}
    return AudioLevels()
}
@Composable internal fun AudioVisualCanvas(file:File,p:PlaybackPreferences,position:Float,playing:Boolean,reduced:Boolean,modifier:Modifier=Modifier){
    var elapsed by remember{mutableFloatStateOf(0f)}
    var levels by remember{mutableStateOf(AudioLevels())}
    val currentPosition by rememberUpdatedState(position)
    LaunchedEffect(file,playing,reduced){
        if(playing&&!reduced)while(true){
            levels=withContext(Dispatchers.IO){sample(file,currentPosition)}
            delay(750)
        }
    }
    LaunchedEffect(playing,reduced){if(playing&&!reduced)while(true){delay(50);elapsed+=.05f}}
    val scene=(p.visual+if(p.rotateVisuals)(elapsed/30).toInt() else 0)%12
    val power=LocalContext.current.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
    Box(modifier){
    Canvas(Modifier.fillMaxSize()){
        val hues=listOf(190f,150f,270f,210f,42f,180f,165f,25f,295f,225f,45f,245f)
        val hue=when(p.palette){1->190f;2->28f;3->275f;else->hues[scene]}
        val c=Offset(size.width*.5f,size.height*.35f);val r=min(size.width,size.height)*.36f
        drawRect(Brush.radialGradient(listOf(Color.hsv(hue,.7f,.20f),Color.Black),center=c,radius=max(size.width,size.height)*.7f))
        val t=elapsed;val k=p.visualIntensity
        if(scene in listOf(2,4,9)){
            for(j in 0 until 120){
                val f=j/120f;val angle=f*47+t*.12f
                val z=.25f+.75f*(.5f+.5f*sin(angle*.7f+t*.1f))
                val pt=Offset(c.x+cos(angle)*r*z,c.y+sin(angle*1.7f)*r*z)
                drawCircle(Color.hsv((hue+f*70)%360,.55f,.9f).copy(alpha=.25f+.5f*z),radius=1.5f+z*5*k*(.2f+levels.high),center=pt)
            }
        }else{
            for(j in 0 until 28){
                val f=j/28f;val path=Path()
                for(n in 0..120){
                    val angle=n/120f*2*PI.toFloat()
                    val wave=sin(angle*(2+scene%6)+t*.7f+f*5)*.12f*k*(.3f+levels.bass)
                    val radius=r*(.24f+f*.84f+wave)
                    val z=cos(angle+f*5+t*.14f)
                    val perspective=1f/(1.6f-z*.42f)
                    val x:Float;val y:Float
                    if(scene in listOf(1,6,10)){x=c.x+(n/120f-.5f)*size.width*.93f;y=c.y+sin(angle*1.5f+t*.4f+f*4)*r*.27f+f*r*.8f-r*.4f}
                    else{x=c.x+cos(angle+t*.12f)*radius*perspective;y=c.y+sin(angle+t*.12f)*radius*perspective*(if(scene==11).54f else .65f+.25f*cos(f*6+t*.2f))}
                    if(n==0)path.moveTo(x,y)else path.lineTo(x,y)
                }
                val color=Color.hsv((hue+f*80)%360,.65f,.92f).copy(alpha=.16f+k*.24f)
                drawPath(path,color,style=Stroke(width=if(scene==5)2f else 1.3f))
            }
        }
    }
    if(playing&&!reduced&&!power.isPowerSaveMode&&(android.os.Build.VERSION.SDK_INT<29||power.currentThermalStatus<PowerManager.THERMAL_STATUS_SERIOUS)){
        AudioGpuScene(scene,elapsed*.22f,levels.amplitude*p.visualIntensity,Modifier.align(Alignment.TopCenter).fillMaxWidth().height(300.dp))
    }
    }
}