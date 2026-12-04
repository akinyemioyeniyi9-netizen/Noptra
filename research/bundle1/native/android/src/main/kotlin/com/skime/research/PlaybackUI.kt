package com.skime.research
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable internal fun PlaybackTransport(library:StudioLibrary,toggle:Boolean=true,ready:Boolean=true){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
        OutlinedButton(onClick={library.advance(-1)}){Text("Previous")}
        if(toggle)Button(onClick={library.playing=!library.playing},enabled=!library.automaticPreparing&&ready){Text(if(library.playing)"Pause" else "Play")}
        OutlinedButton(onClick={library.advance(1)}){Text("Next")}
    }
}
@Composable private fun Choice(label:String,options:List<String>,selected:String,choose:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(1f))
        Box{OutlinedButton(onClick={open=true}){Text(selected+"  ▾")}
            DropdownMenu(expanded=open,onDismissRequest={open=false}){options.forEach{v->DropdownMenuItem(text={Text(v)},onClick={choose(v);open=false})}}}
    }
}
@Composable private fun PreferenceToggle(label:String,value:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(checked=value,onCheckedChange=change)}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PlaybackPreferencesSheet(library:StudioLibrary,kind:MediaKind,item:StudioItem?=null,close:()->Unit){
    var p by remember{mutableStateOf(if(item==null)library.global(kind)else library.preferences(item))}
    var duration by remember{mutableStateOf(p.duration.toString())}
    ModalBottomSheet(onDismissRequest=close){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(if(kind==MediaKind.PHOTO)"Image playback" else kind.name.lowercase().replaceFirstChar{it.uppercase()}+" playback",style=MaterialTheme.typography.headlineSmall)
            PreferenceToggle("Automatic advancement",p.automatic){p=p.copy(automatic=it)}
            if(p.automatic&&(kind==MediaKind.PHOTO||kind==MediaKind.DOCUMENT))OutlinedTextField(value=duration,onValueChange={duration=it.take(8)},label={Text("Duration (seconds, 1–3600)")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Choice("Repeat",listOf("Off","One","All"),p.repeatMode){p=p.copy(repeatMode=it)}
            PreferenceToggle("Shuffle",p.shuffle){p=p.copy(shuffle=it)}
            if(kind==MediaKind.PHOTO||kind==MediaKind.DOCUMENT)Choice("Transition",listOf("None","Crossfade","Slide","Dissolve","Zoom","3D"),p.transition){p=p.copy(transition=it)}
            if(kind==MediaKind.AUDIO||kind==MediaKind.VIDEO)Choice("Playback speed",listOf("0.5","0.75","1.0","1.25","1.5","2.0"),p.speed.toString()){p=p.copy(speed=it.toFloat())}
            if(kind==MediaKind.AUDIO){
                Choice("Visual environment",PlaybackPolicy.visualNames,PlaybackPolicy.visualNames[p.visual]){p=p.copy(visual=PlaybackPolicy.visualNames.indexOf(it))}
                PreferenceToggle("Rotate visuals automatically",p.rotateVisuals){p=p.copy(rotateVisuals=it)}
                Text("Visual intensity");Slider(value=p.visualIntensity,onValueChange={p=p.copy(visualIntensity=it)})
                val palettes=listOf("Original","Glacier","Ember","Violet")
                Choice("Palette",palettes,palettes[p.palette]){p=p.copy(palette=palettes.indexOf(it))}
                PreferenceToggle("Auto-hide controls",p.autoHide){p=p.copy(autoHide=it)}
            }
            if(item!=null)TextButton(onClick={library.reset(item);close()}){Text("Restore global defaults")}
            Button(onClick={library.save(p.copy(duration=PlaybackPolicy.duration(duration.toDoubleOrNull() ?: p.duration)),kind,item);close()},modifier=Modifier.fillMaxWidth()){Text("Done")}
            Spacer(Modifier.height(24.dp))
        }
    }
}
@Composable internal fun GlobalPlaybackSettings(library:StudioLibrary){
    var kind by remember{mutableStateOf<MediaKind?>(null)}
    listOf(MediaKind.PHOTO,MediaKind.DOCUMENT,MediaKind.VIDEO,MediaKind.AUDIO).forEach{v->
        TextButton(onClick={kind=v},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(if(v==MediaKind.PHOTO)"Images" else if(v==MediaKind.AUDIO)"Audio" else v.name.lowercase().replaceFirstChar{it.uppercase()}+"s");Spacer(Modifier.weight(1f));Text("›")}
    }
    kind?.let{PlaybackPreferencesSheet(library,it,close={kind=null})}
}
@Composable internal fun NextPresentationChoice(library:StudioLibrary){
    val pending=library.pendingNext
    if(pending!=null){
        Text("Preview this content?",style=MaterialTheme.typography.titleMedium)
        Text(pending.name)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Button(onClick={library.previewOnly()},modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Preview")}
            OutlinedButton(onClick={library.cancelSelection()},modifier=Modifier.heightIn(min=48.dp)){Text("Cancel")}
        }
    }else{
        library.selected?.let{item->
            if(library.confirmedNext?.id!=item.id){
                Button(onClick={library.confirmNext()},enabled=library.isPreviewed(item),modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Present next")}
                if(!library.isPreviewed(item))Text("Preview must be available before presentation.",style=MaterialTheme.typography.bodySmall)
            }
        }
    }
    library.confirmedNext?.let{item->
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Next: "+item.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            TextButton(onClick={library.cancelNext()},modifier=Modifier.heightIn(min=48.dp)){Text("Clear")}
        }
        Text("Your saved queue order is unchanged.",style=MaterialTheme.typography.bodySmall)
    }
}
@Composable internal fun QueueList(library:StudioLibrary,onOpen:(()->Unit)?=null){
    var removal by remember{mutableStateOf<StudioItem?>(null)}
    if(library.items.isNotEmpty())Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Text(library.items.size.toString()+if(library.items.size==1)" item" else " items",style=MaterialTheme.typography.bodySmall)
        Text("Playback order",style=MaterialTheme.typography.bodySmall)
    }
    library.items.forEachIndexed{i,item->
        key(item.id){
            Surface(shape=RoundedCornerShape(14.dp),tonalElevation=1.dp,modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(horizontal=12.dp,vertical=4.dp)){
                    TextButton(onClick={library.select(item);onOpen?.invoke()},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics{contentDescription=item.name+", position "+(i+1)+" of "+library.items.size;selected=library.selected?.id==item.id}){
                        Text(String.format(java.util.Locale.ROOT,"%02d",i+1));Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)){Text(item.name);Text(if(library.confirmedNext?.id==item.id)"Present next" else if(library.selected?.id==item.id)"Previewing" else item.kind.name.lowercase(),style=MaterialTheme.typography.bodySmall)}
                        Text("›")
                    }
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        TextButton(onClick={library.move(item,-1)},enabled=i>0,modifier=Modifier.heightIn(min=48.dp).semantics{contentDescription="Move "+item.name+" up"}){Text("↑ Up")}
                        TextButton(onClick={library.move(item,1)},enabled=i+1<library.items.size,modifier=Modifier.heightIn(min=48.dp).semantics{contentDescription="Move "+item.name+" down"}){Text("↓ Down")}
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick={removal=item},modifier=Modifier.heightIn(min=48.dp).semantics{contentDescription="Remove "+item.name}){Text("Remove",color=MaterialTheme.colorScheme.error)}
                    }
                }
            }
        }
    }
    removal?.let{item->
        AlertDialog(onDismissRequest={removal=null},title={Text("Remove from Skime?")},text={Text("Remove "+item.name+" from the queue and library. Your original file is not deleted.")},
            confirmButton={TextButton(onClick={library.remove(item);removal=null}){Text("Remove",color=MaterialTheme.colorScheme.error)}},
            dismissButton={TextButton(onClick={removal=null}){Text("Cancel")}})
    }
}
@Composable internal fun ImagePresentation(file:File,item:StudioItem,library:StudioLibrary,foreground:Boolean,fullScreen:Boolean,reduced:Boolean){
    val p=library.preferences(item)
    var settings by remember{mutableStateOf(false)}
    var zoom by remember{mutableFloatStateOf(1f)}
    var rotation by remember{mutableFloatStateOf(0f)}
    var x by remember{mutableFloatStateOf(0f)}
    var y by remember{mutableFloatStateOf(0f)}
    var decoded by remember(file){mutableStateOf(false)}
    val bitmap by produceState<Bitmap?>(null,file){
        value=withContext(Dispatchers.IO){runCatching{
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,bounds)
            var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2000)sample*=2
            BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample})
        }.getOrNull()}
        decoded=true
    }
    LaunchedEffect(bitmap,decoded){if(decoded){if(bitmap!=null)library.markPreviewed(item)else library.previewFailed(item)}}
    Box(Modifier.fillMaxWidth().heightIn(min=200.dp,max=if(fullScreen)650.dp else 300.dp).clip(RoundedCornerShape(14.dp))){
        bitmap?.let{Image(it.asImageBitmap(),item.name,Modifier.fillMaxWidth().graphicsLayer{scaleX=zoom;scaleY=zoom;rotationZ=rotation;translationX=x;translationY=y}.pointerInput(Unit){detectTransformGestures{_,pan,z,_ ->zoom=(zoom*z).coerceIn(1f,4f);if(zoom>1){x+=pan.x;y+=pan.y}}},contentScale=ContentScale.Fit)} ?: Text("Image loading or unavailable")
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(if(p.automatic)"Display: "+p.duration.toInt()+" s" else "Manual playback",Modifier.weight(1f));TextButton(onClick={settings=true}){Text("Preferences")}}
    PlaybackTransport(library)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
        TextButton(onClick={zoom=(zoom+.25f).coerceAtMost(4f)}){Text("Zoom")}
        TextButton(onClick={rotation=(rotation+90)%360}){Text("Rotate")}
        TextButton(onClick={zoom=1f;rotation=0f;x=0f;y=0f}){Text("Reset")}
    }
    if(settings)PlaybackPreferencesSheet(library,item.kind,item){settings=false}
    LaunchedEffect(library.playing,p.automatic,p.duration,foreground,settings){
        if(library.playing&&p.automatic&&foreground&&!settings){delay((PlaybackPolicy.duration(p.duration)*1000).toLong());if(library.selected?.id==item.id)library.advance(1,true)}
    }
}
@Composable internal fun NativeMediaPresentation(file:File,item:StudioItem,library:StudioLibrary,foreground:Boolean,fullScreen:Boolean,reduced:Boolean){
    val audio=item.kind==MediaKind.AUDIO
    val p=library.preferences(item)
    var player by remember(file){mutableStateOf<MediaPlayer?>(null)}
    var ready by remember(file){mutableStateOf(false)}
    var error by remember(file){mutableStateOf(false)}
    var position by remember{mutableFloatStateOf(0f)}
    var length by remember{mutableFloatStateOf(0f)}
    var volume by remember{mutableFloatStateOf(1f)}
    var muted by remember{mutableStateOf(false)}
    var settings by remember{mutableStateOf(false)}
    var controls by remember{mutableStateOf(true)}
    DisposableEffect(file){
        val mp=MediaPlayer()
        try{
            mp.setDataSource(file.path)
            mp.setOnPreparedListener{ready=true;length=it.duration.coerceAtLeast(0).toFloat();library.markPreviewed(item)}
            mp.setOnCompletionListener{library.advance(1,true);if(!library.playing)runCatching{it.seekTo(0)}}
            mp.setOnErrorListener{_,_,_->error=true;library.playing=false;library.previewFailed(item);true}
            player=mp;mp.prepareAsync()
        }catch(e:Exception){error=true;library.playing=false;library.previewFailed(item)}
        onDispose{runCatching{mp.release()};player=null}
    }
    LaunchedEffect(ready,library.playing,foreground,p.speed,volume,muted){
        val mp=player
        if(ready&&mp!=null){
            runCatching{
                val gain=if(muted)0f else volume
                mp.setVolume(gain,gain)
                if(library.playing&&!library.automaticPreparing&&foreground){mp.playbackParams=mp.playbackParams.setSpeed(p.speed);mp.start()}else if(mp.isPlaying)mp.pause()
            }.onFailure{error=true;library.playing=false}
            while(true){position=runCatching{mp.currentPosition.toFloat()}.getOrDefault(0f);delay(150)}
        }
    }
    fun seek(value:Float){if(ready){position=value.coerceIn(0f,length);runCatching{player?.seekTo(position.toInt())}}}
    fun format(ms:Float):String{val sec=(ms/1000).toInt().coerceAtLeast(0);return String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60)}
    val transport:@Composable ()->Unit={
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Text(item.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);TextButton(onClick={settings=true}){Text(if(audio)"Visuals" else "Preferences")}}
            Slider(value=position.coerceIn(0f,length.coerceAtLeast(1f)),onValueChange={seek(it)},valueRange=0f..length.coerceAtLeast(1f),enabled=ready)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(format(position));Text(format(length))}
            PlaybackTransport(library,ready=ready)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){TextButton(onClick={seek(position-10000)}){Text("−10s")};TextButton(onClick={muted=!muted}){Text(if(muted)"Unmute" else "Mute")};Slider(value=volume,onValueChange={volume=it},modifier=Modifier.weight(1f));TextButton(onClick={seek(position+10000)}){Text("+10s")}}
            if(error)Text("Device decoder could not play this file.")
        }
    }
    if(audio){
        Box(Modifier.fillMaxWidth().height(if(fullScreen)560.dp else 420.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black)){
            AudioVisualCanvas(file,p,position,library.playing&&foreground,reduced,Modifier.fillMaxSize())
            if(controls||!fullScreen||!p.autoHide)Box(Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha=.85f))){CompositionLocalProvider(LocalContentColor provides Color.White){transport()}}
            else TextButton(onClick={controls=true},modifier=Modifier.align(Alignment.TopEnd)){Text("Show controls")}
        }
        LaunchedEffect(controls,fullScreen,p.autoHide,library.playing,settings){if(controls&&fullScreen&&p.autoHide&&library.playing&&!settings){delay(5000);controls=false}}
    }else{
        val currentPlayer by rememberUpdatedState(player)
        AndroidView(factory={ctx->SurfaceView(ctx).apply{
            holder.addCallback(object:android.view.SurfaceHolder.Callback{
                override fun surfaceCreated(holder:android.view.SurfaceHolder){runCatching{currentPlayer?.setDisplay(holder)}}
                override fun surfaceChanged(holder:android.view.SurfaceHolder,format:Int,width:Int,height:Int){}
                override fun surfaceDestroyed(holder:android.view.SurfaceHolder){runCatching{currentPlayer?.setDisplay(null)}}
            })
        }},update={view->if(view.holder.surface.isValid)runCatching{player?.setDisplay(view.holder)}},modifier=Modifier.fillMaxWidth().height(if(fullScreen)420.dp else 220.dp))
        transport()
    }
    if(settings)PlaybackPreferencesSheet(library,item.kind,item){settings=false}
}
