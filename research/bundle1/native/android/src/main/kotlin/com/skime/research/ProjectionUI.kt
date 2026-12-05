package com.skime.research

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import android.content.Intent
import android.hardware.display.DisplayManager
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// Applies contrast and brightness to presented content through a colour-matrix layer. SurfaceView video may bypass it.
internal fun Modifier.projectionPicture(settings:ProjectionSettings):Modifier=
    if(settings.contrast==0&&settings.brightness==0)this else this.drawWithContent{
        val paint=androidx.compose.ui.graphics.Paint().apply{colorFilter=androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(PictureMatrix.values(settings.contrast,settings.brightness)))}
        drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f,0f,size.width,size.height),paint)
        drawContent()
        drawContext.canvas.restore()
    }

// Applies mirror, flip and keystone to presented content. SurfaceView video may ignore keystone on older Android versions.
internal fun Modifier.projectionTransform(settings:ProjectionSettings,density:Float):Modifier=
    this.projectionPicture(settings).graphicsLayer{
        scaleX=settings.scaleX;scaleY=settings.scaleY
        rotationY=settings.keystoneH.toFloat();rotationX=settings.keystoneV.toFloat()
        cameraDistance=14*density
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ProjectionCard(library:StudioLibrary){
    var adjust by remember{mutableStateOf(false)}
    var pattern by remember{mutableStateOf(false)}
    val settings=library.projection
    val screens=rememberExternalDisplayCount()
    val context=LocalContext.current
    Surface(shape=RoundedCornerShape(SkimeTokens.radiusCard),tonalElevation=2.dp,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Projection",style=MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                ProjectionMode.values().forEach{mode->
                    FilterChip(selected=settings.mode==mode,onClick={library.updateProjection(settings.withMode(mode))},label={Text(mode.label)},modifier=Modifier.heightIn(min=48.dp).semantics{contentDescription=mode.label+" projection mode"})
                }
            }
            Text(settings.mode.summary,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Column(Modifier.weight(1f)){
                    Text(if(screens>0)"External screen connected" else "No external screen",style=MaterialTheme.typography.titleMedium)
                    Text(if(screens>0)"Full screen plays on the connected screen. Your phone becomes the remote." else "Connect over USB-C or HDMI, or cast this screen.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick={runCatching{context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}.onFailure{library.message="Casting is not available on this device. Use a USB-C or HDMI display."}},modifier=Modifier.heightIn(min=48.dp)){Text("Cast")}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={adjust=true},modifier=Modifier.heightIn(min=48.dp)){Text("Adjust")}
                OutlinedButton(onClick={pattern=true},modifier=Modifier.heightIn(min=48.dp)){Text("Test pattern")}
            }
            Text("Skime prepares and corrects the image your screen shows. It does not make the phone's torch or camera project.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if(adjust)ModalBottomSheet(onDismissRequest={adjust=false}){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Adjust projection",style=MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment=Alignment.CenterVertically){Text("Mirror horizontally",Modifier.weight(1f));Switch(checked=settings.mirror,onCheckedChange={library.updateProjection(settings.copy(mirror=it))})}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Flip vertically",Modifier.weight(1f));Switch(checked=settings.flip,onCheckedChange={library.updateProjection(settings.copy(flip=it))})}
            Text("Horizontal keystone: ${settings.keystoneH}")
            Slider(value=settings.keystoneH.toFloat(),onValueChange={library.updateProjection(settings.copy(keystoneH=it.toInt()))},valueRange=-30f..30f,modifier=Modifier.semantics{contentDescription="Horizontal keystone"})
            Text("Vertical keystone: ${settings.keystoneV}")
            Slider(value=settings.keystoneV.toFloat(),onValueChange={library.updateProjection(settings.copy(keystoneV=it.toInt()))},valueRange=-30f..30f,modifier=Modifier.semantics{contentDescription="Vertical keystone"})
            Text("Margin: ${settings.margin} dp")
            Slider(value=settings.margin.toFloat(),onValueChange={library.updateProjection(settings.copy(margin=it.toInt()))},valueRange=0f..48f,modifier=Modifier.semantics{contentDescription="Margin"})
            Text("Contrast: ${settings.contrast}")
            Slider(value=settings.contrast.toFloat(),onValueChange={library.updateProjection(settings.copy(contrast=it.toInt()))},valueRange=-20f..40f,modifier=Modifier.semantics{contentDescription="Contrast"})
            Text("Brightness: ${settings.brightness}")
            Slider(value=settings.brightness.toFloat(),onValueChange={library.updateProjection(settings.copy(brightness=it.toInt()))},valueRange=-20f..20f,modifier=Modifier.semantics{contentDescription="Brightness"})
            Text("Detail sharpening (stills): ${settings.sharpen}")
            Slider(value=settings.sharpen.toFloat(),onValueChange={library.updateProjection(settings.copy(sharpen=it.toInt()))},valueRange=0f..100f,modifier=Modifier.semantics{contentDescription="Detail sharpening"})
            Text("Lens distortion (stills): ${settings.lensWarp}")
            Slider(value=settings.lensWarp.toFloat(),onValueChange={library.updateProjection(settings.copy(lensWarp=it.toInt()))},valueRange=-30f..30f,modifier=Modifier.semantics{contentDescription="Lens distortion correction"})
            Text("Set it until the test pattern grid looks straight through your lens.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Edge evenness (stills): ${settings.evenness}%")
            Slider(value=settings.evenness.toFloat(),onValueChange={library.updateProjection(settings.copy(evenness=it.toInt()))},valueRange=20f..100f,modifier=Modifier.semantics{contentDescription="Edge evenness"})
            Text("100 leaves the picture as is. Lower it to the edge brightness the Projection Lab measured, to even out dim lens edges. It costs some light.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Lens and plain wall start with a lift because phone screens are dim at a distance.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick={library.updateProjection(settings.withMode(settings.mode))}){Text("Reset to ${settings.mode.label} defaults")}
            Button(onClick={adjust=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Done")}
            Spacer(Modifier.height(24.dp))
        }
    }
    if(pattern)TestPattern(settings,close={pattern=false})
}

// A full-screen alignment pattern: use it to set distance, focus and keystone before presenting.
@Composable internal fun TestPattern(settings:ProjectionSettings,close:()->Unit){
    val density=LocalDensity.current.density
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        ProjectorModeEffect(true)
        Box(Modifier.fillMaxSize().background(Color.Black)){
            Canvas(Modifier.fillMaxSize().padding(settings.margin.dp).projectionTransform(settings,density)){
                val white=Color.White
                val w=size.width;val h=size.height
                val steps=8
                // Grid lines go through the same lens correction as stills, so they look straight through the lens.
                fun at(fx:Float,fy:Float):Offset{val d=LensWarp.displayed(fx*2f-1f,fy*2f-1f,settings.lensWarp);return Offset((d.first+1f)/2f*w,(d.second+1f)/2f*h)}
                for(i in 0..steps){
                    val t=i.toFloat()/steps
                    val line=white.copy(alpha=if(i==steps/2)0.9f else 0.35f);val width=if(i==steps/2)3f else 1.5f
                    for(j in 0 until 24){
                        val a=j/24f;val b=(j+1)/24f
                        drawLine(line,at(t,a),at(t,b),strokeWidth=width)
                        drawLine(line,at(a,t),at(b,t),strokeWidth=width)
                    }
                }
                drawRect(white,Offset.Zero,size,style=Stroke(6f))
                // Corner markers show the usable edge and keystone error; an off-centre arrow marks "up".
                val m=48f
                listOf(Offset(0f,0f),Offset(w-m,0f),Offset(0f,h-m),Offset(w-m,h-m)).forEachIndexed{index,o->drawRect(listOf(Color(0xFF75DFFF),Color(0xFFFFC57D),Color(0xFFFFC57D),Color(0xFF75DFFF))[index],o,androidx.compose.ui.geometry.Size(m,m))}
                drawCircle(white,radius=minOf(w,h)*0.18f,center=Offset(w/2,h/2),style=Stroke(4f))
                val arrow=androidx.compose.ui.graphics.Path().apply{moveTo(w/2,h*0.12f);lineTo(w/2-24f,h*0.12f+44f);lineTo(w/2+24f,h*0.12f+44f);close()}
                drawPath(arrow,white)
            }
            Column(Modifier.align(Alignment.Center).projectionTransform(settings,density),horizontalAlignment=Alignment.CenterHorizontally){
                Text("SKIME TEST PATTERN",color=Color.White,style=MaterialTheme.typography.titleMedium)
                Text("Corners sharp and square: aligned",color=Color.White,style=MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick=close,modifier=Modifier.align(Alignment.TopEnd).systemBarsPadding().heightIn(min=48.dp)){Text("Done",color=Color.White)}
        }
    }
}

// Counts connected presentation displays (HDMI, USB-C, Cast or wireless display) and updates when they change.
@Composable internal fun rememberExternalDisplayCount():Int{
    val context=LocalContext.current
    var count by remember{mutableIntStateOf(0)}
    DisposableEffect(context){
        val manager=context.getSystemService(DisplayManager::class.java)
        fun refresh(){count=manager?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.size ?: 0}
        refresh()
        val listener=object:DisplayManager.DisplayListener{
            override fun onDisplayAdded(displayId:Int){refresh()}
            override fun onDisplayRemoved(displayId:Int){refresh()}
            override fun onDisplayChanged(displayId:Int){refresh()}
        }
        manager?.registerDisplayListener(listener,null)
        onDispose{manager?.unregisterDisplayListener(listener)}
    }
    return count
}
