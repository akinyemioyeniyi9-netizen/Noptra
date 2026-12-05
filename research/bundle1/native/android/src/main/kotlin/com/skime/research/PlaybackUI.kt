package com.skime.research
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import android.media.audiofx.Equalizer
import android.media.audiofx.AudioEffect
import android.view.SurfaceView
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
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
        if(toggle)Button(onClick={library.playing=!library.playing},enabled=!library.automaticPreparing&&library.pendingNext==null&&ready){Text(if(library.playing)"Pause" else "Play")}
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
@Composable internal fun PlaybackPreferencesSheet(library:StudioLibrary,kind:MediaKind,item:StudioItem?=null,equalizerOnly:Boolean=false,close:()->Unit){
    var p by remember{mutableStateOf(if(item==null)library.global(kind)else library.preferences(item))}
    var duration by remember{mutableStateOf(p.duration.toString())}
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=equalizerOnly)){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(if(equalizerOnly)"Equaliser" else if(kind==MediaKind.PHOTO)"Image playback" else kind.name.lowercase().replaceFirstChar{it.uppercase()}+" playback",style=MaterialTheme.typography.headlineSmall)
            if(!equalizerOnly){
            PreferenceToggle("Automatic advancement",p.automatic){p=p.copy(automatic=it)}
            if(p.automatic&&(kind==MediaKind.PHOTO||kind==MediaKind.DOCUMENT))OutlinedTextField(value=duration,onValueChange={duration=it.take(8)},label={Text("Duration (seconds, 1–3600)")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Choice("Repeat",listOf("Off","One","All"),p.repeatMode){p=p.copy(repeatMode=it)}
            PreferenceToggle("Shuffle",p.shuffle){p=p.copy(shuffle=it)}
            if(kind==MediaKind.PHOTO||kind==MediaKind.DOCUMENT)Choice("Transition",listOf("None","Crossfade","Slide","Dissolve","Zoom","3D"),p.transition){p=p.copy(transition=it)}
            if(kind==MediaKind.AUDIO||kind==MediaKind.VIDEO)Choice("Playback speed",listOf("0.5","0.75","1.0","1.25","1.5","2.0"),p.speed.toString()){p=p.copy(speed=it.toFloat())}
            }
            if(kind==MediaKind.AUDIO){
                if(!equalizerOnly)Text("Equaliser",style=MaterialTheme.typography.titleMedium)
                AudioEqualizerPolicy.gains(p.equalizer).forEachIndexed{band,gain->
                    Text(AudioEqualizerPolicy.labels[band]+" · "+gain.toInt()+" dB")
                    Slider(value=gain,onValueChange={value->
                        val gains=AudioEqualizerPolicy.gains(p.equalizer).toMutableList()
                        gains[band]=value;p=p.copy(equalizer=gains)
                    },valueRange=-12f..6f,steps=17,modifier=Modifier.semantics{contentDescription=AudioEqualizerPolicy.labels[band]+" equaliser gain"})
                }
                TextButton(onClick={p=p.copy(equalizer=listOf(0f,0f,0f))}){Text("Flat")}
                Text("Device audio-session support varies. Boosts reserve output headroom.",style=MaterialTheme.typography.bodySmall)
                if(!equalizerOnly){
                Choice("Visual environment",PlaybackPolicy.visualNames,PlaybackPolicy.visualNames[p.visual]){p=p.copy(visual=PlaybackPolicy.visualNames.indexOf(it))}
                PreferenceToggle("Rotate visuals automatically",p.rotateVisuals){p=p.copy(rotateVisuals=it)}
                Text("Visual intensity");Slider(value=p.visualIntensity,onValueChange={p=p.copy(visualIntensity=it)})
                val palettes=listOf("Original","Glacier","Ember","Violet")
                Choice("Palette",palettes,palettes[p.palette]){p=p.copy(palette=palettes.indexOf(it))}
                PreferenceToggle("Auto-hide controls",p.autoHide){p=p.copy(autoHide=it)}
                }
            }
            if(item!=null&&!equalizerOnly)TextButton(onClick={library.reset(item);close()}){Text("Restore global defaults")}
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
    if(pending==null)library.confirmedNext?.let{item->
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Next: "+item.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            TextButton(onClick={library.cancelNext()},modifier=Modifier.heightIn(min=48.dp)){Text("Clear")}
        }
        Text("Your saved queue order is unchanged.",style=MaterialTheme.typography.bodySmall)
    }
}
internal fun kindLabel(kind:MediaKind)=when(kind){MediaKind.PHOTO->"Photo";MediaKind.VIDEO->"Video";MediaKind.AUDIO->"Audio";MediaKind.DOCUMENT->"Document";MediaKind.YOUTUBE->"YouTube link"}
@Composable internal fun QueueList(library:StudioLibrary,onOpen:(()->Unit)?=null){
    var removal by remember{mutableStateOf<StudioItem?>(null)}
    val haptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    if(library.items.isNotEmpty())Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Text(library.items.size.toString()+if(library.items.size==1)" item" else " items",style=MaterialTheme.typography.bodySmall)
        Text("Playback order",style=MaterialTheme.typography.bodySmall)
    }
    library.items.forEachIndexed{i,item->
        key(item.id){
            Surface(shape=RoundedCornerShape(SkimeTokens.radiusControl),tonalElevation=1.dp,modifier=Modifier.fillMaxWidth().animateContentSize(androidx.compose.animation.core.tween(SkimeTokens.motionBase))){
                Column(Modifier.padding(horizontal=12.dp,vertical=4.dp)){
                    TextButton(onClick={haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove);library.select(item);onOpen?.invoke()},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics{contentDescription=item.name+", position "+(i+1)+" of "+library.items.size;selected=library.selected?.id==item.id}){
                        Text(String.format(java.util.Locale.ROOT,"%02d",i+1));Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)){Text(item.name);Text(if(library.confirmedNext?.id==item.id)"Present next" else if(library.selected?.id==item.id)"Previewing" else kindLabel(item.kind),style=MaterialTheme.typography.bodySmall)}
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
internal sealed interface StudioSnapshot{
    data class ImageFrame(val bitmap:Bitmap):StudioSnapshot
    data class TextFrame(val text:String):StudioSnapshot
}
@Composable internal fun StudioEntrance(style:String,identity:String,reduced:Boolean,outgoing:StudioSnapshot?=null,auditMidpoint:Boolean=false,onAuditFrame:()->Unit={},content:@Composable ()->Unit){
    var animatedProgress by remember(identity){mutableFloatStateOf(0f)}
    // Freeze only the actual second image of a debug transition investigation.
    // Derive the midpoint during composition, not via a competing animation task.
    val frozen=auditMidpoint&&!reduced&&outgoing!=null
    val progress=if(frozen).5f else animatedProgress
    LaunchedEffect(identity,style,reduced,frozen){
        if(reduced||style=="None"){animatedProgress=1f;return@LaunchedEffect}
        if(frozen){
            withFrameNanos{it};withFrameNanos{it}
            onAuditFrame()
            return@LaunchedEffect
        }
        animatedProgress=0f
        for(step in 1..20){delay(16);animatedProgress=step/20f}
    }
    val f=PresentationMotion.frame(style,progress,reduced)
    val oldOpacity=PresentationMotion.outgoingOpacity(style,progress,reduced)
    Box{
        if(outgoing!=null&&oldOpacity>0f){
            Box(Modifier.matchParentSize().graphicsLayer{alpha=oldOpacity;clip=true}.background(MaterialTheme.colorScheme.surface).clearAndSetSemantics{},contentAlignment=Alignment.Center){
                when(outgoing){
                    is StudioSnapshot.ImageFrame->Image(outgoing.bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                    is StudioSnapshot.TextFrame->Text(outgoing.text,Modifier.fillMaxSize().padding(8.dp))
                }
            }
        }
        Box(Modifier.graphicsLayer{alpha=if(style=="Dissolve")1f else f.opacity;translationX=f.offset*density;scaleX=f.scale;scaleY=f.scale;rotationY=f.rotation;cameraDistance=12*density}
            .drawWithContent{
                if(style=="Dissolve"&&!reduced&&progress<1f){
                    val w=size.width/18;val h=size.height/18
                    val path=Path()
                    for(index in 0 until 324)if(PresentationMotion.dissolveThreshold(index)<progress){
                        val x=(index%18)*w;val y=(index/18)*h
                        path.addRect(Rect(x,y,x+w+.5f,y+h+.5f))
                    }
                    clipPath(path){this@drawWithContent.drawContent()}
                }else drawContent()
            }.background(if(style=="Crossfade"||style=="Dissolve")MaterialTheme.colorScheme.surface else Color.Transparent)){content()}
    }
}
@Composable internal fun ImagePresentation(file:File,item:StudioItem,library:StudioLibrary,foreground:Boolean,fullScreen:Boolean,reduced:Boolean,stage:Boolean=false){
    val p=library.preferences(item)
    val fixture=auditFixtureRoute(LocalContext.current)
    val auditTransition=fixture?.startsWith("transition-")==true&&item.name=="audit-image-b.png"
    var settings by remember{mutableStateOf(false)}
    var zoom by remember{mutableFloatStateOf(1f)}
    var rotation by remember{mutableFloatStateOf(0f)}
    var x by remember{mutableFloatStateOf(0f)}
    var y by remember{mutableFloatStateOf(0f)}
    var decoded by remember(file){mutableStateOf(false)}
    var outgoing by remember(file){mutableStateOf<StudioSnapshot?>(null)}
    val bitmap by produceState<Bitmap?>(null,file){
        value=withContext(Dispatchers.IO){runCatching{
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,bounds)
            var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2000)sample*=2
            BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample})
        }.getOrNull()}
        decoded=true
    }
    val sharpen=library.projection.sharpen
    val lensWarp=library.projection.lensWarp
    val evenness=library.projection.evenness
    val shown by produceState<Bitmap?>(bitmap,bitmap,sharpen,lensWarp,evenness){
        val source=bitmap
        value=if(source==null||(sharpen<=0&&lensWarp==0&&evenness>=100))source else withContext(Dispatchers.Default){runCatching{
            val w=source.width;val h=source.height
            val pixels=IntArray(w*h);source.getPixels(pixels,0,w,0,0,w,h)
            Bitmap.createBitmap(Evenness.apply(LensWarp.apply(Sharpen.apply(pixels,w,h,sharpen),w,h,lensWarp),w,h,evenness),w,h,Bitmap.Config.ARGB_8888)
        }.getOrDefault(source)}
    }
    LaunchedEffect(bitmap,decoded){if(decoded){val image=bitmap;if(image!=null){
        val snapshot=StudioSnapshot.ImageFrame(image)
        val previous=library.recordVisual(item.id+"-image",snapshot)
        if(fixture?.startsWith("transition-")==true&&item.name=="audit-image-a.png")library.auditTransitionSource=snapshot
        outgoing=if(auditTransition)library.auditTransitionSource else previous
        library.markPreviewed(item)
    }else library.previewFailed(item)}}
    Box((if(stage)Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(if(fullScreen)440.dp else 252.dp)).clip(RoundedCornerShape(SkimeTokens.radiusControl)).background(Color.Black),contentAlignment=Alignment.Center){
        bitmap?.let{StudioEntrance(p.transition,item.id+"-"+library.restart,reduced,outgoing,auditMidpoint=auditTransition,onAuditFrame={
            if(auditTransition&&library.selected?.id==item.id&&library.auditTransitionSource!=null){
                library.auditTransitionStyle=p.transition
                android.util.Log.i("SkimeAudit","SKIME_TRANSITION_MIDPOINT "+p.transition)
            }
        }){Image((shown ?: it).asImageBitmap(),item.name,Modifier.fillMaxSize().graphicsLayer{scaleX=zoom;scaleY=zoom;rotationZ=rotation;translationX=x;translationY=y}.pointerInput(Unit){detectTransformGestures{_,pan,z,_ ->zoom=(zoom*z).coerceIn(1f,4f);if(zoom>1){x+=pan.x;y+=pan.y}}},contentScale=ContentScale.Fit)}} ?: Text("Image loading or unavailable")
    }
    if(!stage){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(if(p.automatic)"Display: "+p.duration.toInt()+" s" else "Manual playback",Modifier.weight(1f));TextButton(onClick={settings=true}){Text("Preferences")}}
    PlaybackTransport(library,toggle=p.automatic,ready=bitmap!=null)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
        TextButton(onClick={zoom=(zoom+.25f).coerceAtMost(4f)}){Text("Zoom")}
        TextButton(onClick={rotation=(rotation+90)%360}){Text("Rotate")}
        TextButton(onClick={zoom=1f;rotation=0f;x=0f;y=0f}){Text("Reset")}
    }
    }
    if(settings)PlaybackPreferencesSheet(library,item.kind,item){settings=false}
    LaunchedEffect(library.playing,p.automatic,p.duration,foreground,settings){
        if(library.playing&&p.automatic&&foreground&&!settings){delay((PlaybackPolicy.duration(p.duration)*1000).toLong());if(library.selected?.id==item.id)library.advance(1,true)}
    }
}
@Composable internal fun NativeMediaPresentation(file:File,item:StudioItem,library:StudioLibrary,foreground:Boolean,fullScreen:Boolean,reduced:Boolean,stage:Boolean=false){
    val audio=item.kind==MediaKind.AUDIO
    val fixture=auditFixtureRoute(LocalContext.current)
    val p=library.preferences(item)
    val appContext=LocalContext.current.applicationContext
    var player by remember(file){mutableStateOf<ExoPlayer?>(null)}
    var videoHolder by remember(file){mutableStateOf<android.view.SurfaceHolder?>(null)}
    var videoRendered by remember(file){mutableStateOf(false)}
    var appliedSpeed by remember(file){mutableFloatStateOf(1f)}
    var equalizer by remember(file){mutableStateOf<Equalizer?>(null)}
    var eqAvailable by remember(file){mutableStateOf(false)}
    var ready by remember(file){mutableStateOf(false)}
    var error by remember(file){mutableStateOf(false)}
    var position by remember{mutableFloatStateOf(0f)}
    var length by remember{mutableFloatStateOf(0f)}
    var volume by remember{mutableFloatStateOf(1f)}
    var muted by remember{mutableStateOf(false)}
    var settings by remember(file){mutableStateOf(fixture=="audio-eq")}
    var equalizerOnly by remember(file){mutableStateOf(fixture=="audio-eq")}
    var controls by remember{mutableStateOf(true)}
    var mediaTitle by remember(file){mutableStateOf("")}
    var artist by remember(file){mutableStateOf("")}
    var artwork by remember(file){mutableStateOf<Bitmap?>(null)}
    var timerMenu by remember{mutableStateOf(false)}
    LaunchedEffect(file){
        if(audio){
            val data=withContext(Dispatchers.IO){
                runCatching{
                    val retriever=android.media.MediaMetadataRetriever()
                    try{
                        retriever.setDataSource(file.path)
                        val title=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty().take(120)
                        val creator=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().take(120)
                        val bytes=retriever.embeddedPicture
                        val art=if(bytes!=null&&bytes.size<=4_000_000){
                            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                            var scale=1;while(maxOf(bounds.outWidth,bounds.outHeight)/scale>160)scale*=2
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=scale})
                        }else null
                        Triple(title,creator,art)
                    }finally{retriever.release()}
                }.getOrNull()
            }
            data?.let{mediaTitle=it.first;artist=it.second;artwork=it.third}
        }
    }
    DisposableEffect(file,videoHolder){
        // A video source must have a live output surface before the player is bound to it.
        // Bind it once per surface lifetime, not on each Compose recomposition.
        val holder=videoHolder
        if(!audio&&(holder==null||!holder.surface.isValid)){
            onDispose{}
        }else{
        val exo=ExoPlayer.Builder(appContext).build()
        ready=false;error=false;videoRendered=false;appliedSpeed=1f
        try{
            exo.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            if(!audio)exo.setVideoSurfaceHolder(holder)
            exo.addListener(object:Player.Listener{
                override fun onPlaybackStateChanged(state:Int){
                    if(player!==exo)return
                    if(state==Player.STATE_READY&&!ready){
                        if(fixture!=null)android.util.Log.i("SkimeAudit","Media prepared: "+item.kind+" duration="+exo.duration)
                        if(audio){
                            equalizer=runCatching{if(exo.audioSessionId>0)Equalizer(0,exo.audioSessionId)else null}.getOrNull()
                            eqAvailable=equalizer!=null
                        }
                        ready=true;length=exo.duration.coerceAtLeast(0L).toFloat();library.markPreviewed(item)
                    }
                    if(state==Player.STATE_ENDED&&library.selected?.id==item.id){
                        library.advance(1,true)
                        if(!library.playing)runCatching{exo.seekTo(0L)}
                    }
                }
                override fun onRenderedFirstFrame(){
                    if(player!==exo)return
                    videoRendered=true
                    if(fixture!=null)android.util.Log.i("SkimeAudit","Video first frame rendered")
                }
                override fun onPlayerError(failure:PlaybackException){
                    if(fixture!=null)android.util.Log.e("SkimeAudit","Media decoder error "+failure.errorCodeName)
                    if(player===exo){ready=false;error=true;library.playing=false;library.previewFailed(item)}
                }
            })
            player=exo;exo.prepare()
        }catch(e:Exception){if(fixture!=null)android.util.Log.e("SkimeAudit","Media preparation failed",e);error=true;library.playing=false;library.previewFailed(item)}
        onDispose{runCatching{equalizer?.release()};equalizer=null;runCatching{exo.release()};if(player===exo)player=null;ready=false}
        }
    }
    LaunchedEffect(ready,library.playing,library.automaticPreparing,foreground,p.speed,volume,muted,p.equalizer){
        val mp=player
        if(ready&&mp!=null){
            runCatching{
                val bands=AudioEqualizerPolicy.gains(p.equalizer)
                val eq=equalizer
                val active=audio&&eq!=null&&bands.any{it!=0f}
                var applied=false
                if(audio&&eq!=null){
                    eqAvailable=runCatching{
                        check(eq.hasControl())
                        val range=eq.bandLevelRange
                        check(range.size==2&&eq.numberOfBands>0)
                        for(index in 0 until eq.numberOfBands.toInt()){
                            val band=index.toShort()
                            val hz=eq.getCenterFreq(band)/1000
                            val region=if(hz<300)0 else if(hz<3000)1 else 2
                            val gain=(bands[region]*100).toInt().coerceIn(range[0].toInt(),range[1].toInt()).toShort()
                            eq.setBandLevel(band,gain)
                        }
                        check(eq.setEnabled(active)==AudioEffect.SUCCESS)
                        applied=active
                        true
                    }.getOrElse{runCatching{eq.setEnabled(false)};false}
                }
                val reserve=if(applied)Math.pow(10.0,AudioEqualizerPolicy.headroom(bands)/20.0).toFloat() else 1f
                val gain=if(muted)0f else volume*reserve
                mp.volume=gain.coerceIn(0f,1f)
                if(library.playing&&!library.automaticPreparing&&foreground){
                    mp.playWhenReady=true
                    // Do not reconfigure the playback clock for normal-speed media.
                    if(appliedSpeed!=p.speed){mp.setPlaybackSpeed(p.speed);appliedSpeed=p.speed}
                    if(fixture!=null)android.util.Log.i("SkimeAudit","Media start: "+item.kind+" speed="+p.speed)
                }else mp.playWhenReady=false
            }.onFailure{if(fixture!=null)android.util.Log.e("SkimeAudit","Media playback failed",it);ready=false;error=true;library.playing=false;library.previewFailed(item)}
            while(true){
                position=runCatching{mp.currentPosition.toFloat()}.getOrDefault(0f)
                if(fixture!=null&&position>250&&(audio||videoRendered)&&library.selected?.id==item.id&&!library.auditPlaybackAdvanced){
                    library.auditPlaybackAdvanced=true
                    android.util.Log.i("SkimeAudit","Media playback advanced: "+position.toInt()+"ms")
                }
                delay(150)
            }
        }
    }
    fun seek(value:Float){if(ready){position=value.coerceIn(0f,length);runCatching{player?.seekTo(position.toLong())}}}
    fun format(ms:Float):String{val sec=(ms/1000).toInt().coerceAtLeast(0);return String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60)}
    val transport:@Composable ()->Unit={
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                artwork?.let{Image(it.asImageBitmap(),null,Modifier.size(40.dp).clip(RoundedCornerShape(7.dp)),contentScale=ContentScale.Crop);Spacer(Modifier.width(8.dp))}
                Column(Modifier.weight(1f)){Text(mediaTitle.ifBlank{item.name},style=MaterialTheme.typography.titleMedium,maxLines=2);if(artist.isNotEmpty())Text(artist,style=MaterialTheme.typography.bodySmall,maxLines=1)}
                TextButton(onClick={equalizerOnly=false;settings=true}){Text(if(audio)"Visuals" else "Preferences")}
            }
            Slider(value=position.coerceIn(0f,length.coerceAtLeast(1f)),onValueChange={seek(it)},valueRange=0f..length.coerceAtLeast(1f),enabled=ready)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(format(position));Text(format(length))}
            PlaybackTransport(library,ready=ready)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly){
                TextButton(onClick={seek(position-10000)}){Text("−10s")}
                TextButton(onClick={muted=!muted}){Text(if(muted)"Unmute" else "Mute")}
                TextButton(onClick={seek(position+10000)}){Text("+10s")}
            }
            Slider(value=volume,onValueChange={volume=it},modifier=Modifier.fillMaxWidth().semantics{contentDescription="Volume"})
            if(audio)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(onClick={equalizerOnly=true;settings=true},enabled=!ready||eqAvailable){Text(if(ready&&!eqAvailable)"EQ unavailable" else "Equaliser",color=Color.White)}
                Box{
                    TextButton(onClick={timerMenu=true}){Text(if(library.sleepMinutes>0)"Timer · "+library.sleepMinutes+" min" else "Sleep timer")}
                    DropdownMenu(expanded=timerMenu,onDismissRequest={timerMenu=false}){
                        listOf(0,15,30,60,90,120,180).forEach{minutes->
                            DropdownMenuItem(text={Text(if(minutes==0)"Off" else "$minutes min")},onClick={library.setSleepTimer(minutes);timerMenu=false})
                        }
                    }
                }
            }
            if(error)Text("Device decoder could not play this file.")
        }
    }
    if(audio){
        Column((if(stage)Modifier.fillMaxSize() else Modifier.fillMaxWidth()).clip(RoundedCornerShape(18.dp)).background(Color.Black)){
            // A dedicated bounded viewport avoids mixing native texture alpha with the transport.
            Box(if(stage)Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(if(fullScreen)340.dp else 216.dp)){
                AudioVisualCanvas(file,p,position,library.playing&&foreground,reduced,Modifier.fillMaxSize()){if(fixture!=null)library.auditAudioSignal=true}
                if(!stage&&!controls&&fullScreen)TextButton(onClick={controls=true},modifier=Modifier.align(Alignment.TopEnd)){Text("Show controls",color=Color.White)}
            }
            if(!stage&&(controls||!fullScreen||!p.autoHide)){
                Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF101924),Color.Black)))){
                    CompositionLocalProvider(LocalContentColor provides Color.White){transport()}
                }
            }
        }
        LaunchedEffect(controls,fullScreen,p.autoHide,library.playing,settings){if(controls&&fullScreen&&p.autoHide&&library.playing&&!settings){delay(5000);controls=false}}
    }else{
        AndroidView(factory={ctx->SurfaceView(ctx).apply{
            holder.addCallback(object:android.view.SurfaceHolder.Callback{
                override fun surfaceCreated(holder:android.view.SurfaceHolder){videoHolder=holder}
                override fun surfaceChanged(holder:android.view.SurfaceHolder,format:Int,width:Int,height:Int){}
                override fun surfaceDestroyed(holder:android.view.SurfaceHolder){if(videoHolder===holder)videoHolder=null}
            })
        }},modifier=if(stage)Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(if(fullScreen)420.dp else 220.dp))
        if(!stage)transport()
    }
    if(settings)PlaybackPreferencesSheet(library,item.kind,item,equalizerOnly=equalizerOnly){settings=false}
}
