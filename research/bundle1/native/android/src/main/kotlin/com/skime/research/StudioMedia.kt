package com.skime.research

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.UUID
import kotlin.math.atan
import kotlin.math.sqrt

internal enum class MediaKind { PHOTO, VIDEO, YOUTUBE, DOCUMENT, AUDIO }
internal data class StudioItem(val id:String,val name:String,val kind:MediaKind,val location:String)

internal class StudioLibrary(context:Context) {
    private val app=context.applicationContext
    private val folder=File(app.filesDir,"skime_media").apply{mkdirs()}
    private val prefs=app.getSharedPreferences("skime_media_index",Context.MODE_PRIVATE)
    var items by mutableStateOf(load()); private set
    var selected by mutableStateOf(items.firstOrNull{it.id==prefs.getString("selection",null)} ?: items.firstOrNull());private set
    private var previewed by mutableStateOf<Set<String>>(emptySet())
    private var lastVisual:Pair<String,StudioSnapshot>?=null
    fun recordVisual(key:String,snapshot:StudioSnapshot):StudioSnapshot?{
        if(lastVisual?.first==key)return null
        val outgoing=lastVisual?.second
        lastVisual=key to snapshot
        return outgoing
    }
    private var previousPreview:StudioItem?=null
    var pendingNext by mutableStateOf<StudioItem?>(null);private set
    var confirmedNext by mutableStateOf<StudioItem?>(null);private set
    var presentationCursor by mutableStateOf<StudioItem?>(null);private set
    var presentationActive by mutableStateOf(false);private set
    var automaticPreparing by mutableStateOf(false);private set
    private var resumeAfterPreview=false
    private val shuffleVisited=mutableSetOf<String>()
    // Projector mode: full brightness, screen kept awake and system bars hidden while presenting full screen.
    var projectorMode by mutableStateOf(prefs.getBoolean("projector_mode",true));private set
    var projection by mutableStateOf(ProjectionSettings.decode(prefs.getString("projection",null)));private set
    fun updateProjection(next:ProjectionSettings){projection=next.normalized();prefs.edit().putString("projection",projection.encode()).apply()}
    fun updateProjectorMode(enabled:Boolean){projectorMode=enabled;prefs.edit().putBoolean("projector_mode",enabled).apply()}
    var sleepDeadline by mutableLongStateOf(0L);private set
    var sleepMinutes by mutableIntStateOf(0);private set
    fun setSleepTimer(minutes:Int){
        val seconds=PresentationMotion.sleepSeconds(minutes)
        sleepMinutes=seconds/60
        sleepDeadline=if(seconds>0)android.os.SystemClock.elapsedRealtime()+seconds*1000L else 0L
    }
    fun expireSleepTimer(){if(sleepDeadline>0&&android.os.SystemClock.elapsedRealtime()>=sleepDeadline){endPresentation();message="Sleep timer ended playback."}}
    var auditPlaybackAdvanced=false
    var auditAudioSignal=false
    var auditTransitionSource:StudioSnapshot.ImageFrame?=null
    var auditTransitionStyle:String?=null
    var playing by mutableStateOf(false)
    var restart by mutableIntStateOf(0)
    private var defaults by mutableStateOf(readPreferences("playback_defaults"))
    private var overrides by mutableStateOf(readPreferences("playback_overrides"))
    init{if(!prefs.getBoolean("ordered_v1",false)){persist(items.reversed());prefs.edit().putBoolean("ordered_v1",true).apply()}}
    private fun readPreferences(key:String):Map<String,PlaybackPreferences> = runCatching{
        val json=JSONObject(prefs.getString(key,"{}") ?: "{}")
        json.keys().asSequence().associateWith{k->
            val o=json.getJSONObject(k)
            PlaybackPreferences(o.optBoolean("automatic"),PlaybackPolicy.duration(o.optDouble("duration",10.0)),o.optString("repeat","Off"),o.optBoolean("shuffle"),o.optString("transition","Crossfade"),o.optDouble("speed",1.0).toFloat().coerceIn(.5f,2f),o.optInt("visual").coerceIn(0,11),o.optBoolean("rotate"),o.optDouble("intensity",.6).toFloat().coerceIn(0f,1f),o.optInt("palette").coerceIn(0,3),o.optBoolean("hide",true),AudioEqualizerPolicy.gains((0..2).map{o.optJSONArray("equalizer")?.optDouble(it,0.0)?.toFloat() ?: 0f}))
        }
    }.getOrDefault(emptyMap())
    private fun writePreferences(key:String,values:Map<String,PlaybackPreferences>){
        val json=JSONObject()
        values.forEach{(k,p)->json.put(k,JSONObject().put("automatic",p.automatic).put("duration",p.duration).put("repeat",p.repeatMode).put("shuffle",p.shuffle).put("transition",p.transition).put("speed",p.speed.toDouble()).put("visual",p.visual).put("rotate",p.rotateVisuals).put("intensity",p.visualIntensity.toDouble()).put("palette",p.palette).put("hide",p.autoHide).put("equalizer",JSONArray(AudioEqualizerPolicy.gains(p.equalizer))))}
        prefs.edit().putString(key,json.toString()).apply()
    }
    fun global(kind:MediaKind)=defaults[kind.name] ?: PlaybackPreferences()
    fun preferences(item:StudioItem)=overrides[item.id] ?: global(item.kind)
    fun save(value:PlaybackPreferences,kind:MediaKind,item:StudioItem?=null){
        if(item==null){defaults=defaults+(kind.name to value);writePreferences("playback_defaults",defaults)}
        else{overrides=overrides+(item.id to value);writePreferences("playback_overrides",overrides)}
    }
    fun reset(item:StudioItem){overrides=overrides-item.id;writePreferences("playback_overrides",overrides)}
    private fun updateQueueSelection(item:StudioItem?){selected=item;prefs.edit().putString("selection",item?.id).apply();restart++}
    fun select(item:StudioItem){
        if(item !in items||presentationActive)return
        if(automaticPreparing)endPresentation()
        if(pendingNext==null)previousPreview=selected
        playing=false;shuffleVisited.clear();previewed=previewed-item.id;updateQueueSelection(item);pendingNext=item
    }
    fun markPreviewed(item:StudioItem){
        if(selected?.id!=item.id||item !in items)return
        if(!presentationActive||automaticPreparing)previewed=previewed+item.id
        if(automaticPreparing){
            automaticPreparing=false;if(presentationActive)presentationCursor=item
            playing=resumeAfterPreview&&preferences(item).automatic
            resumeAfterPreview=false
        }
    }
    fun previewFailed(item:StudioItem){
        if(selected?.id!=item.id)return
        previewed=previewed-item.id
        if(automaticPreparing||presentationActive){endPresentation();message="Preview unavailable. Playback stopped."}
    }
    private fun prepareAutomatically(item:StudioItem){
        playing=false;pendingNext=null;previousPreview=null
        automaticPreparing=true;resumeAfterPreview=true;updateQueueSelection(item)
    }
    fun isPreviewed(item:StudioItem)=PlaybackPolicy.canPresent(item.id,items.map{it.id},previewed)
    fun confirmNext(){if(pendingNext!=null||automaticPreparing)return;val item=selected ?: return;if(!isPreviewed(item))return;confirmedNext=item;previousPreview=null}
    fun previewOnly(){pendingNext=null;previousPreview=null}
    fun cancelSelection(){playing=false;updateQueueSelection(previousPreview?.takeIf{it in items} ?: presentationTarget ?: items.firstOrNull());pendingNext=null;previousPreview=null}
    fun cancelNext(){confirmedNext=null}
    val presentationTarget:StudioItem?
        get()=PlaybackPolicy.presentationStart(items.map{it.id},confirmedNext?.id,presentationCursor?.id)?.let{items[it]}
    fun beginPresentation(){
        if(pendingNext!=null||automaticPreparing)return
        val target=presentationTarget ?: return
        if(!isPreviewed(target)){select(target);return}
        playing=false;pendingNext=null;confirmedNext=null;previousPreview=null
        shuffleVisited.clear();shuffleVisited.add(target.id);presentationCursor=target;updateQueueSelection(target);presentationActive=true
    }
    fun endPresentation(){setSleepTimer(0);playing=false;automaticPreparing=false;resumeAfterPreview=false;presentationActive=false}

    fun move(item:StudioItem,offset:Int){
        val i=items.indexOf(item);if(i<0||i+offset !in items.indices)return
        val next=items.toMutableList();java.util.Collections.swap(next,i,i+offset)
        runCatching{persist(next)}.onFailure{message=it.message.orEmpty()}
    }
    fun advance(direction:Int,automatic:Boolean=false){
        if(automatic&&pendingNext!=null){playing=false;return}
        if(automaticPreparing||pendingNext!=null)return
        val item=selected ?: return
        val p=preferences(item)
        if(automatic&&(!p.automatic||!playing)){playing=false;return}
        val i=items.indexOf(item)
        val override=confirmedNext?.let{items.indexOf(it)}?.takeIf{it>=0}
        val next=if(presentationActive&&direction>0&&override!=null){confirmedNext=null;override}else if(automatic){
            shuffleVisited.add(item.id)
            val visited=items.indices.filter{items[it].id in shuffleVisited}.toSet()
            PlaybackPolicy.groupNext(items.map{group(it)},i,p.repeatMode,p.shuffle,visited).also{index->
                if(p.shuffle&&index!=null){
                    if(items[index].id in shuffleVisited&&p.repeatMode=="All")shuffleVisited.clear()
                    shuffleVisited.add(items[index].id)
                }
            }
        } else PlaybackPolicy.nextIndex(items.size,i,direction,"Off",false)
        if(next==null){playing=false;return}
        val target=items[next]
        if(automatic){prepareAutomatically(target);return}
        endPresentation();select(target)
    }
    var message by mutableStateOf("")
    private fun load():List<StudioItem> = runCatching {
        val a=JSONArray(prefs.getString("items","[]") ?: "[]")
        (0 until a.length()).map { i ->
            val o=a.getJSONObject(i)
            StudioItem(o.getString("id"),o.getString("name"),MediaKind.valueOf(o.getString("kind")),o.getString("location"))
        }
    }.getOrElse{emptyList()}
    private fun persist(next:List<StudioItem>) {
        val a=JSONArray()
        next.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("kind",it.kind.name).put("location",it.location))}
        check(prefs.edit().putString("items",a.toString()).commit()){ "Could not save library" }
        items=next
    }
    fun file(item:StudioItem):File? {
        if(item.kind==MediaKind.YOUTUBE || File(item.location).name!=item.location)return null
        return File(folder,item.location)
    }
    private fun group(item:StudioItem)=PlaybackPolicy.queueGroup(item.kind.name,if(item.kind==MediaKind.DOCUMENT)File(item.location).extension else "")
    private fun queueWith(item:StudioItem):List<StudioItem> {
        val next=items.toMutableList()
        next.add(PlaybackPolicy.insertionIndex(items.map{group(it)},group(item)),item)
        return next
    }
    // Invoked only through a debug emulator fixture route; files supplied by the CI runner.
    suspend fun prepareAuditFixture(route:String){
        if(!BuildConfig.DEBUG)return
        val names=listOf("audit-image-a.png","audit-audio.wav","audit-document.pdf","audit-image-b.png","audit-video.mp4")
        val expected=listOf(names[0],names[3],names[1],names[2],names[4])
        try{
            if(items.isEmpty()){
                for(name in names){
                    val source=File(folder,"audit-fixtures/"+name)
                    val uri=androidx.core.content.FileProvider.getUriForFile(app,app.packageName+".documents",source)
                    addFile(uri)
                }
                check(items.map{it.name}==expected)
                val first=items[0];val second=items[1]
                move(second,-1);check(items.first().id==second.id);move(second,1)
                select(items[2]);cancelSelection()
                check(selected?.id==first.id&&items.map{it.name}==expected)
            }
            check(items.map{it.name}==expected)
            if(route=="library"){android.util.Log.i("SkimeAudit","SKIME_FIXTURE_READY "+route);return}
            val targetName=when{route=="video"->names[4];route=="pdf"->names[2];route.startsWith("audio-")->names[1];else->names[0]}
            val target=items.first{it.name==targetName}
            var settings=PlaybackPreferences()
            if(route.startsWith("audio-"))settings=settings.copy(visual=route.removePrefix("audio-").toIntOrNull() ?: 0,autoHide=false,equalizer=listOf(3f,-2f,2f))
            if(route.startsWith("transition-")){
                val styles=mapOf("crossfade" to "Crossfade","dissolve" to "Dissolve","slide" to "Slide","zoom" to "Zoom","3d" to "3D")
                settings=settings.copy(transition=styles[route.removePrefix("transition-")] ?: "Crossfade",automatic=true,duration=1.0)
                save(settings,MediaKind.PHOTO);save(settings,MediaKind.PHOTO,items.first{it.name==names[3]})
            }
            save(settings,target.kind,target)
            auditPlaybackAdvanced=false;auditAudioSignal=false
            auditTransitionSource=null;auditTransitionStyle=null
            select(target);previewOnly()
            check(kotlinx.coroutines.withTimeoutOrNull(20_000){while(selected?.id!=target.id||!isPreviewed(target))kotlinx.coroutines.delay(100);true}==true){"Preview readiness timeout: "+route}
            if(route=="video"||(route.startsWith("audio-")&&route!="audio-eq")){
                playing=true
                check(kotlinx.coroutines.withTimeoutOrNull(15_000){while(!auditPlaybackAdvanced||(route!="video"&&!auditAudioSignal))kotlinx.coroutines.delay(100);true}==true){"Playback evidence timeout: "+route+" advanced="+auditPlaybackAdvanced+" signal="+auditAudioSignal+" playing="+playing}
            }
            if(route.startsWith("transition-")){
                check(auditTransitionSource!=null){"Missing decoded outgoing image: "+route}
                playing=true
                val next=items.first{it.name==names[3]}
                check(kotlinx.coroutines.withTimeoutOrNull(15_000){
                    while(selected?.id!=next.id||!isPreviewed(next)||automaticPreparing||auditTransitionStyle!=settings.transition)kotlinx.coroutines.delay(100)
                    true
                }==true){"Transition midpoint not verified: "+route+" actual="+auditTransitionStyle}
                playing=false
            }
            android.util.Log.i("SkimeAudit","SKIME_FIXTURE_READY "+route)
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){message="Audit fixture failed: "+e.message;android.util.Log.e("SkimeAudit","SKIME_FIXTURE_FAILURE "+route,e)}
    }
    suspend fun addFile(uri:Uri) {
        val item=withContext(Dispatchers.IO) {
            require(uri.scheme=="content"){"Choose a local media or document file"}
            val resolver=app.contentResolver
            val mime=resolver.getType(uri).orEmpty()
            var displayName=""
            resolver.query(uri,arrayOf(OpenableColumns.SIZE,OpenableColumns.DISPLAY_NAME),null,null,null)?.use{c->
                if(c.moveToFirst()){
                    val size=c.getColumnIndex(OpenableColumns.SIZE)
                    if(size>=0&&!c.isNull(size))require(c.getLong(size)<=250_000_000){"Choose a file smaller than 250 MB"}
                    val name=c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if(name>=0&&!c.isNull(name))displayName=c.getString(name)
                }
            }
            val suppliedExt=displayName.substringAfterLast('.',"").lowercase()
            val inferredExt=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
            val kind=when {
                DocumentPolicy.supports(suppliedExt)->MediaKind.DOCUMENT
                mime.startsWith("image/")->MediaKind.PHOTO
                mime.startsWith("audio/")||suppliedExt in PlaybackPolicy.audioExtensions->MediaKind.AUDIO
                mime.startsWith("video/")->MediaKind.VIDEO
                DocumentPolicy.supports(inferredExt)->MediaKind.DOCUMENT
                else->error("Choose a supported media or document file")
            }
            val id=UUID.randomUUID().toString()
            val ext=if(kind==MediaKind.DOCUMENT){if(DocumentPolicy.supports(suppliedExt))suppliedExt else inferredExt}
                else if(kind==MediaKind.AUDIO&&suppliedExt in PlaybackPolicy.audioExtensions)suppliedExt else inferredExt.takeIf{Regex("[A-Za-z0-9]{1,12}").matches(it)} ?: if(kind==MediaKind.PHOTO)"jpg" else if(kind==MediaKind.AUDIO)"m4a" else "mp4"
            val dest=File(folder,id+"."+ext)
            try {
                val input=resolver.openInputStream(uri) ?: error("Media unavailable")
                input.use{src->dest.outputStream().use{out->
                    val bytes=ByteArray(65536);var total=0L
                    while(true){val n=src.read(bytes);if(n<0)break;total+=n;require(total<=250_000_000){"Choose a file smaller than 250 MB"};out.write(bytes,0,n)}
                    require(total>0){"Empty media file"}
                }}
                StudioItem(id,displayName.take(120).ifBlank{kind.name.lowercase().replaceFirstChar{it.uppercase()}},kind,dest.name)
            }catch(e:Exception){dest.delete();throw e}
        }
        try { persist(queueWith(item));if(selected==null)updateQueueSelection(item);message="" }catch(e:Exception){file(item)?.delete();throw e}
    }
    fun addLink(input:String) {
        val url=VideoLinks.canonical(input) ?: error("Enter a valid YouTube video link")
        val item=StudioItem(UUID.randomUUID().toString(),"YouTube video",MediaKind.YOUTUBE,url)
        persist(queueWith(item));if(selected==null)updateQueueSelection(item);message=""
    }
    fun remove(item:StudioItem){
        try{val index=items.indexOf(item);if(index<0)return;persist(items.filter{it.id!=item.id});if(selected?.id==item.id){endPresentation();updateQueueSelection(items.getOrNull(index.coerceAtMost(items.lastIndex)))};if(pendingNext?.id==item.id)pendingNext=null;if(confirmedNext?.id==item.id)confirmedNext=null;if(presentationCursor?.id==item.id)presentationCursor=items.getOrNull(index.coerceAtMost(items.lastIndex));previewed=previewed-item.id;lastVisual=null;reset(item);file(item)?.let{if(it.exists()&&!it.delete())message="Removed from queue; local copy cleanup failed"}}catch(e:Exception){message=e.message.orEmpty()}
    }
}

// Stage: content only, for an external screen. Controls stay on the phone.
@Composable internal fun SelectedPreview(item:StudioItem,library:StudioLibrary,foreground:Boolean,fullScreen:Boolean=false,reduced:Boolean=false,stage:Boolean=false){
    val context=LocalContext.current
    key(item.id,library.restart){
        when(item.kind){
            MediaKind.PHOTO -> library.file(item)?.let{ImagePresentation(it,item,library,foreground,fullScreen,reduced,stage)} ?: Text("Photo unavailable")
            MediaKind.VIDEO,MediaKind.AUDIO -> library.file(item)?.let{NativeMediaPresentation(it,item,library,foreground,fullScreen,reduced,stage)} ?: Text("Media unavailable")
            MediaKind.DOCUMENT -> library.file(item)?.let{DocumentPresentation(it,foreground,library,item,reduced,stage)} ?: Text("Document unavailable")
            MediaKind.YOUTUBE -> if(stage){
                Text("This YouTube video opens on the phone.",color=Color.White,style=MaterialTheme.typography.titleMedium)
            }else{
                Text("External player · advance manually when finished.")
                Button(onClick={
                    val url=VideoLinks.canonical(item.location)
                    if(url!=null)runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{library.message="No supported player available"}
                }){Text("Open in YouTube")}
                PlaybackTransport(library,toggle=false)
            }
        }
    }
}
@Composable private fun SourceRow(title:String,subtitle:String,glyph:String,color:Color,reduced:Boolean,action:()->Unit){
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed&&!reduced)SkimeTokens.motionPressScale else 1f,spring(dampingRatio=SkimeTokens.motionSpringDamping,stiffness=SkimeTokens.motionSpringStiffness),label="press")
    val haptic=LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().graphicsLayer{scaleX=scale;scaleY=scale}.clip(RoundedCornerShape(SkimeTokens.radiusControl)).clickable(interactionSource=interaction,indication=null){if(!reduced)haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);action()}.heightIn(min=60.dp).padding(6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(46.dp).background(color.copy(alpha=.13f),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){Text(glyph,color=color,style=MaterialTheme.typography.headlineSmall)}
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        Text("›",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.titleLarge)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ProjectorScreen(library:StudioLibrary,reduced:Boolean,foreground:Boolean){
    val scope=rememberCoroutineScope()
    DisposableEffect(Unit){onDispose{library.endPresentation()}}
    LaunchedEffect(foreground){if(!foreground)library.endPresentation()}
    var busy by remember{mutableStateOf(false)}
    var link by remember{mutableStateOf("")}
    var source by remember{mutableStateOf("")}
    var presenting by remember{mutableStateOf(false)}
    // A new presenter per presentation, shared by the phone and an external screen.
    val presenter=remember(presenting){PresenterState()}
    val display=rememberPresentationDisplay()
    ExternalStageHost(display,library,presenter,presenting,foreground,reduced)
    val haptic=LocalHapticFeedback.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->
        if(uris.isNotEmpty()){busy=true;scope.launch{try{uris.forEach{uri->try{library.addFile(uri)}catch(e:Exception){library.message=e.message ?: "Import failed"}}}finally{busy=false}}}
    }
    LaunchedEffect(library.presentationActive){if(!library.presentationActive)presenting=false}
    LaunchedEffect(library.sleepDeadline){
        if(library.sleepDeadline>0){kotlinx.coroutines.delay((library.sleepDeadline-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0));library.expireSleepTimer()}
    }
    LaunchedEffect(library.automaticPreparing,library.restart){if(library.automaticPreparing){kotlinx.coroutines.delay(30000);if(library.automaticPreparing)library.selected?.let{library.previewFailed(it)}}}
    ProjectionCard(library)
    val selected=library.selected
    if(selected!=null){
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
            if(library.pendingNext!=null||library.confirmedNext!=null)androidx.compose.animation.AnimatedVisibility(visibleState=remember{androidx.compose.animation.core.MutableTransitionState(false).apply{targetState=true}},enter=if(reduced)androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(SkimeTokens.motionBase))+androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(SkimeTokens.motionBase))){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){NextPresentationChoice(library)}}
            val target=library.presentationTarget
            if(library.pendingNext==null&&target!=null){
                val action:@Composable (Modifier)->Unit={modifier->
                    Button(onClick={if(!reduced)haptic.performHapticFeedback(HapticFeedbackType.LongPress);library.beginPresentation();presenting=library.presentationActive},enabled=!library.automaticPreparing,modifier=modifier.heightIn(min=48.dp)){Text(if(library.isPreviewed(target))"Full screen" else "Preview next item")}
                }
                val next:@Composable (Modifier)->Unit={modifier->
                    OutlinedButton(onClick={library.confirmNext()},enabled=library.isPreviewed(selected),modifier=modifier.heightIn(min=48.dp)){Text("Present next")}
                }
                if(library.confirmedNext==null){
                    if(androidx.compose.ui.platform.LocalDensity.current.fontScale>=1.3f){
                        next(Modifier.fillMaxWidth());action(Modifier.fillMaxWidth())
                    }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        next(Modifier.weight(1f));action(Modifier.weight(1f))
                    }
                    Text("Presentation target: "+target.name,style=MaterialTheme.typography.bodySmall)
                }else action(Modifier.fillMaxWidth())
            }
            if(selected.kind==MediaKind.AUDIO){
                if(!presenting)SelectedPreview(selected,library,foreground,reduced=reduced)
            }else PrismPanel("PREVIEW",selected.name){
                if(!presenting)SelectedPreview(selected,library,foreground,reduced=reduced)
            }
            // Unlocked by a successful preview; a separate, explicit action that sends this item to the active projection mode.
            val previewed=library.isPreviewed(selected)
            val projectReady=previewed&&!library.automaticPreparing&&library.presentationTarget?.id==selected.id
            Button(onClick={if(!reduced)haptic.performHapticFeedback(HapticFeedbackType.LongPress);library.beginPresentation();presenting=library.presentationActive},enabled=projectReady,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(if(display!=null)"Send to screen" else if(library.projection.mode==ProjectionMode.LENS)"Begin lens projection" else "Start projection")}
            Text(
                when{
                    !previewed->"Preview this item first. Projection unlocks after a successful preview."
                    !projectReady->"Finish the next item or cancel Present next to project this item."
                    display!=null->"Sends this item to your connected screen. Your phone becomes the remote."
                    library.projection.mode==ProjectionMode.LENS->"Lens mode: shows black and white content for a magnifier you supply. Hold the lens in front of the screen."
                    else->"Shows this item full screen on this phone. Connect a screen or pico projector, or use Lens mode. The phone cannot project by itself."
                },
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }else{
        Surface(shape=RoundedCornerShape(SkimeTokens.radiusCard),color=MaterialTheme.colorScheme.surface,tonalElevation=2.dp){
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                PrismGpu(Modifier.size(64.dp),enabled=!reduced&&foreground)
                Column(Modifier.weight(1f)){Text("Up next",style=MaterialTheme.typography.headlineSmall);Text("Media, documents and presentations.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
        }
    }
    Button(onClick={picker.launch(arrayOf("*/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("+  Import content")}
    Text("Sources",style=MaterialTheme.typography.titleLarge)
    Surface(shape=RoundedCornerShape(SkimeTokens.radiusCard),color=MaterialTheme.colorScheme.surface,tonalElevation=2.dp,modifier=Modifier.fillMaxWidth().border(1.dp,MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(SkimeTokens.radiusCard))){
        Column(Modifier.padding(12.dp)){
            SourceRow("Media","Photos, videos and audio","◈",MaterialTheme.colorScheme.primary,reduced){if(!busy)source="Media"}
            HorizontalDivider()
            SourceRow("Documents","PDF, PowerPoint, Word, Excel & more","▤",MaterialTheme.colorScheme.tertiary,reduced){if(!busy)source="Documents"}
            HorizontalDivider()
            SourceRow("Online","YouTube video links","◎",MaterialTheme.colorScheme.secondary,reduced){if(!busy)source="Online"}
        }
    }
    if(busy)CircularProgressIndicator()
    if(library.message.isNotEmpty())Text(library.message)
    if(selected!=null)Text("Up next",style=MaterialTheme.typography.titleLarge)
    if(library.items.isEmpty())Text("Imported content will appear here.",color=MaterialTheme.colorScheme.onSurfaceVariant)
    QueueList(library)
    if(source.isNotEmpty()){
        ModalBottomSheet(onDismissRequest={source=""}){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                Text(source,style=MaterialTheme.typography.headlineSmall)
                when(source){
                    "Media"->{
                        SourceRow("Photos","Device and cloud photo files","◈",MaterialTheme.colorScheme.primary,reduced){source="";picker.launch(arrayOf("image/*"))}
                        SourceRow("Videos","Device and cloud video files","▷",MaterialTheme.colorScheme.primary,reduced){source="";picker.launch(arrayOf("video/*"))}
                        SourceRow("Audio","MP3, WAV, AAC, FLAC & more","♫",MaterialTheme.colorScheme.primary,reduced){source="";picker.launch(arrayOf("audio/*"))}
                    }
                    "Documents"->{
                        Text("Import PDF, Office, OpenDocument and text files. Preview fidelity depends on the format.")
                        Button(onClick={source="";picker.launch(DocumentPolicy.extensions.map{DocumentPolicy.mime(it)}.distinct().toTypedArray())},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Choose document")}
                        OutlinedButton(onClick={source="";picker.launch(arrayOf("*/*"))}){Text("Browse all files")}
                    }
                    else->{
                        OutlinedTextField(value=link,onValueChange={link=it.take(2048)},label={Text("YouTube video link")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                        Button(onClick={try{library.addLink(link);link="";source=""}catch(e:Exception){library.message=e.message.orEmpty()}},enabled=link.isNotBlank()){Text("Add link")}
                        if(library.message.isNotEmpty())Text(library.message)
                        Text("Opens in YouTube. No downloads.")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if(presenting&&selected!=null){
        if(display!=null)Dialog(onDismissRequest={presenting=false;library.endPresentation()},properties=DialogProperties(usePlatformDefaultWidth=false)){
            // An external screen shows the content; the phone becomes the remote.
            StageConsole(library,presenter,selected,done={presenting=false;library.endPresentation()})
        }else Dialog(onDismissRequest={presenting=false;library.endPresentation()},properties=DialogProperties(usePlatformDefaultWidth=false)){
            ProjectorModeEffect(library.projectorMode||library.projection.dark)
            val projection=library.projection
            val density=androidx.compose.ui.platform.LocalDensity.current.density
            Box(Modifier.fillMaxSize()){
            Surface(Modifier.fillMaxSize(),color=if(projection.dark)Color.Black else MaterialTheme.colorScheme.background,contentColor=if(projection.dark)Color.White else MaterialTheme.colorScheme.onBackground){
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    PresenterBar(presenter)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){if(selected.kind!=MediaKind.AUDIO)Text(selected.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)else Spacer(Modifier.weight(1f));TextButton(onClick={presenting=false;library.endPresentation()},modifier=Modifier.heightIn(min=48.dp)){Text("Done")}}
                    if(library.automaticPreparing){CircularProgressIndicator();Text("Preparing next preview…")}
                    Column(Modifier.weight(1f).fillMaxWidth().padding(projection.margin.dp).projectionTransform(projection,density).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){SelectedPreview(selected,library,foreground,true,reduced)}
                }
            }
            PresenterOverlay(presenter)
            }
        }
    }
}
// Applies projector-grade window settings to the full-screen presentation dialog and restores them on exit.
@Composable internal fun ProjectorModeEffect(enabled:Boolean){
    val view=androidx.compose.ui.platform.LocalView.current
    val window=(view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    DisposableEffect(window,enabled){
        if(window==null||!enabled){onDispose{}}else{
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val params=window.attributes
            val previous=params.screenBrightness
            params.screenBrightness=1f
            window.attributes=params
            val controller=androidx.core.view.WindowCompat.getInsetsController(window,view)
            controller.systemBarsBehavior=androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            onDispose{
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val restore=window.attributes
                restore.screenBrightness=previous
                window.attributes=restore
                controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
@Composable internal fun StudioLibraryScreen(library:StudioLibrary,open:()->Unit){
    if(library.items.isEmpty())PrismPanel("LIBRARY","Your library is empty"){Text("Import photos, videos, audio, documents or YouTube links in Projector.")}
    QueueList(library,onOpen=open)
    if(library.message.isNotEmpty())Text(library.message)
}
