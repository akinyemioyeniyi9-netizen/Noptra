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

internal enum class MediaKind { PHOTO, VIDEO, YOUTUBE, DOCUMENT }
internal data class StudioItem(val id:String,val name:String,val kind:MediaKind,val location:String)

internal class StudioLibrary(context:Context) {
    private val app=context.applicationContext
    private val folder=File(app.filesDir,"skime_media").apply{mkdirs()}
    private val prefs=app.getSharedPreferences("skime_media_index",Context.MODE_PRIVATE)
    var items by mutableStateOf(load()); private set
    var selected by mutableStateOf(items.firstOrNull())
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
                mime.startsWith("video/")->MediaKind.VIDEO
                DocumentPolicy.supports(inferredExt)->MediaKind.DOCUMENT
                else->error("Choose a supported media or document file")
            }
            val id=UUID.randomUUID().toString()
            val ext=if(kind==MediaKind.DOCUMENT){if(DocumentPolicy.supports(suppliedExt))suppliedExt else inferredExt}
                else inferredExt.takeIf{Regex("[A-Za-z0-9]{1,12}").matches(it)} ?: if(kind==MediaKind.PHOTO)"jpg" else "mp4"
            val dest=File(folder,id+"."+ext)
            try {
                val input=resolver.openInputStream(uri) ?: error("Media unavailable")
                input.use{src->dest.outputStream().use{out->
                    val bytes=ByteArray(65536);var total=0L
                    while(true){val n=src.read(bytes);if(n<0)break;total+=n;require(total<=250_000_000){"Choose a file smaller than 250 MB"};out.write(bytes,0,n)}
                    require(total>0){"Empty media file"}
                }}
                StudioItem(id,if(kind==MediaKind.DOCUMENT)displayName.take(120).ifBlank{DocumentPolicy.label(ext)} else if(kind==MediaKind.PHOTO)"Photo" else "Video",kind,dest.name)
            }catch(e:Exception){dest.delete();throw e}
        }
        try { persist(listOf(item)+items);selected=item;message="" }catch(e:Exception){file(item)?.delete();throw e}
    }
    fun addLink(input:String) {
        val url=VideoLinks.canonical(input) ?: error("Enter a valid YouTube video link")
        val item=StudioItem(UUID.randomUUID().toString(),"YouTube video",MediaKind.YOUTUBE,url)
        persist(listOf(item)+items);selected=item;message=""
    }
    fun remove(item:StudioItem){
        try{persist(items.filter{it.id!=item.id});if(selected?.id==item.id)selected=items.firstOrNull();file(item)?.delete()}catch(e:Exception){message=e.message.orEmpty()}
    }
}

@Composable private fun PhotoPreview(file:File,name:String,fullScreen:Boolean=false){
    val bitmap by produceState<Bitmap?>(null,file) {
        value=withContext(Dispatchers.IO){
            runCatching{
                val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeFile(file.path,bounds)
                var sample=1
                while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600)sample*=2
                BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample})
            }.getOrNull()
        }
    }
    if(bitmap!=null)Image(bitmap!!.asImageBitmap(),contentDescription=name,modifier=Modifier.fillMaxWidth().heightIn(max=if(fullScreen) 1200.dp else 300.dp),contentScale=ContentScale.Fit)
    else Text("Photo preview loading or unavailable")
}
@Composable private fun VideoPreview(file:File,foreground:Boolean,fullScreen:Boolean=false){
    var video by remember(file){mutableStateOf<VideoView?>(null)}
    var error by remember(file){mutableStateOf(false)}
    AndroidView(factory={context->
        VideoView(context).apply{
            val controls=MediaController(context);controls.setAnchorView(this);setMediaController(controls)
            setOnErrorListener{_,_,_->error=true;true}
            setVideoURI(Uri.fromFile(file));video=this
        }
    },modifier=Modifier.fillMaxWidth().height(if(fullScreen) 420.dp else 220.dp),onReset=null,onRelease={it.stopPlayback()})
    LaunchedEffect(foreground){if(!foreground)video?.pause()}
    DisposableEffect(file){onDispose{video?.stopPlayback();video=null}}
    if(error)Text("Video format unavailable")
    else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={video?.start()},enabled=foreground){Text("Play")}
        OutlinedButton(onClick={video?.pause()}){Text("Pause")}
    }
}
@Composable private fun SelectedPreview(item:StudioItem,library:StudioLibrary,foreground:Boolean,fullScreen:Boolean=false){
    val context=LocalContext.current
    when(item.kind){
        MediaKind.PHOTO -> library.file(item)?.let{PhotoPreview(it,item.name,fullScreen)} ?: Text("Photo unavailable")
        MediaKind.VIDEO -> library.file(item)?.let{key(item.id){VideoPreview(it,foreground,fullScreen)}} ?: Text("Video unavailable")
        MediaKind.DOCUMENT -> library.file(item)?.let{key(item.id){DocumentPresentation(it,foreground)}} ?: Text("Document unavailable")
        MediaKind.YOUTUBE -> {
            Text("Plays through YouTube. No video is downloaded.")
            Button(onClick={
                val url=VideoLinks.canonical(item.location)
                if(url!=null)runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{library.message="No supported player available"}
            }){Text("Open in YouTube")}
        }
    }
}
@Composable private fun SourceRow(title:String,subtitle:String,glyph:String,color:Color,reduced:Boolean,action:()->Unit){
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed&&!reduced).97f else 1f,spring(dampingRatio=.7f,stiffness=500f),label="press")
    val haptic=LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().graphicsLayer{scaleX=scale;scaleY=scale}.clip(RoundedCornerShape(14.dp)).clickable(interactionSource=interaction,indication=null){if(!reduced)haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);action()}.heightIn(min=60.dp).padding(6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(46.dp).background(color.copy(alpha=.13f),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){Text(glyph,color=color,style=MaterialTheme.typography.headlineSmall)}
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        Text("›",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.titleLarge)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ProjectorScreen(library:StudioLibrary,reduced:Boolean,foreground:Boolean){
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var link by remember{mutableStateOf("")}
    var source by remember{mutableStateOf("")}
    var presenting by remember{mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){busy=true;scope.launch{try{library.addFile(uri)}catch(e:Exception){library.message=e.message ?: "Import failed"}finally{busy=false}}}
    }
    val selected=library.selected
    if(selected!=null){
        PrismPanel("PREVIEW",selected.name){
            if(!presenting)SelectedPreview(selected,library,foreground)
            if(selected.kind!=MediaKind.YOUTUBE)Button(onClick={presenting=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Full-screen presentation")}
        }
    }else{
        Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface,tonalElevation=2.dp){
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                PrismGpu(Modifier.size(64.dp),enabled=!reduced&&foreground)
                Column(Modifier.weight(1f)){Text("Your world, in view.",style=MaterialTheme.typography.headlineSmall);Text("Media, documents and presentations.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
        }
    }
    Button(onClick={picker.launch(arrayOf("*/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("+  Import content")}
    Text("Sources",style=MaterialTheme.typography.titleLarge)
    Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface,tonalElevation=2.dp,modifier=Modifier.fillMaxWidth().border(1.dp,MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(20.dp))){
        Column(Modifier.padding(12.dp)){
            SourceRow("Media","Photos and videos","◈",MaterialTheme.colorScheme.primary,reduced){if(!busy)source="Media"}
            HorizontalDivider()
            SourceRow("Documents","PDF, PowerPoint, Word, Excel & more","▤",MaterialTheme.colorScheme.tertiary,reduced){if(!busy)source="Documents"}
            HorizontalDivider()
            SourceRow("Online","YouTube video links","◎",MaterialTheme.colorScheme.secondary,reduced){if(!busy)source="Online"}
        }
    }
    if(busy)CircularProgressIndicator()
    if(library.message.isNotEmpty())Text(library.message)
    Text("Recent content",style=MaterialTheme.typography.titleLarge)
    if(library.items.isEmpty())Text("Imported content will appear here.",color=MaterialTheme.colorScheme.onSurfaceVariant)
    library.items.take(3).forEach{item->SourceRow(item.name,item.kind.name,"▤",MaterialTheme.colorScheme.primary,reduced){library.selected=item}}
    Text("Physical projection unavailable on this device",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    if(source.isNotEmpty()){
        ModalBottomSheet(onDismissRequest={source=""}){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                Text(source,style=MaterialTheme.typography.headlineSmall)
                when(source){
                    "Media"->{
                        SourceRow("Photos","Device and cloud photo files","◈",MaterialTheme.colorScheme.primary,reduced){source="";picker.launch(arrayOf("image/*"))}
                        SourceRow("Videos","Device and cloud video files","▷",MaterialTheme.colorScheme.primary,reduced){source="";picker.launch(arrayOf("video/*"))}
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
        Dialog(onDismissRequest={presenting=false},properties=DialogProperties(usePlatformDefaultWidth=false)){
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(selected.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);TextButton(onClick={presenting=false}){Text("Done")}}
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){SelectedPreview(selected,library,foreground,true)}
                }
            }
        }
    }
}
@Composable internal fun StudioLibraryScreen(library:StudioLibrary,open:()->Unit){
    if(library.items.isEmpty())PrismPanel("LIBRARY","Your library is empty"){Text("Import photos, videos, documents or YouTube links in Projector.")}
    library.items.forEach{item->
        PrismPanel(item.kind.name,item.name){
            Button(onClick={library.selected=item;open()}){Text("Open preview")}
            OutlinedButton(onClick={library.remove(item)}){Text("Remove")}
        }
    }
    if(library.message.isNotEmpty())Text(library.message)
}
