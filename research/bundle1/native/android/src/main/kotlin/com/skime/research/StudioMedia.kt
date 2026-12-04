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

internal enum class MediaKind { PHOTO, VIDEO, YOUTUBE }
internal data class StudioItem(val id:String,val name:String,val kind:MediaKind,val location:String)

internal object ProjectorGeometry {
    val widthCM=14.0*2.54*16/sqrt(337.0)
    val heightCM=14.0*2.54*9/sqrt(337.0)
    fun horizontalFov(distance:Double)=2*atan(widthCM/(2*distance.coerceIn(20.0,50.0)))*180/Math.PI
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
            require(uri.scheme=="content"){"Choose a local photo or video"}
            val resolver=app.contentResolver
            val mime=resolver.getType(uri).orEmpty()
            val kind=when {
                mime.startsWith("image/")->MediaKind.PHOTO
                mime.startsWith("video/")->MediaKind.VIDEO
                else->error("Choose a supported photo or video")
            }
            resolver.query(uri,arrayOf(OpenableColumns.SIZE),null,null,null)?.use{c->
                if(c.moveToFirst()&&!c.isNull(0))require(c.getLong(0)<=250_000_000){"Choose a file smaller than 250 MB"}
            }
            val id=UUID.randomUUID().toString()
            val ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.takeIf{Regex("[A-Za-z0-9]{1,12}").matches(it)} ?: if(kind==MediaKind.PHOTO)"jpg" else "mp4"
            val dest=File(folder,id+"."+ext)
            try {
                val input=resolver.openInputStream(uri) ?: error("Media unavailable")
                input.use{src->dest.outputStream().use{out->
                    val bytes=ByteArray(65536);var total=0L
                    while(true){val n=src.read(bytes);if(n<0)break;total+=n;require(total<=250_000_000){"Choose a file smaller than 250 MB"};out.write(bytes,0,n)}
                    require(total>0){"Empty media file"}
                }}
                StudioItem(id,if(kind==MediaKind.PHOTO)"Photo" else "Video",kind,dest.name)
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

@Composable private fun PhotoPreview(file:File,name:String){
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
    if(bitmap!=null)Image(bitmap!!.asImageBitmap(),contentDescription=name,modifier=Modifier.fillMaxWidth().heightIn(max=300.dp),contentScale=ContentScale.Fit)
    else Text("Photo preview loading or unavailable")
}
@Composable private fun VideoPreview(file:File,foreground:Boolean){
    var video by remember(file){mutableStateOf<VideoView?>(null)}
    var error by remember(file){mutableStateOf(false)}
    AndroidView(factory={context->
        VideoView(context).apply{
            val controls=MediaController(context);controls.setAnchorView(this);setMediaController(controls)
            setOnErrorListener{_,_,_->error=true;true}
            setVideoURI(Uri.fromFile(file));video=this
        }
    },modifier=Modifier.fillMaxWidth().height(220.dp),onRelease={it.stopPlayback()})
    LaunchedEffect(foreground){if(!foreground)video?.pause()}
    DisposableEffect(file){onDispose{video?.stopPlayback();video=null}}
    if(error)Text("Video format unavailable")
    else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={video?.start()},enabled=foreground){Text("Play")}
        OutlinedButton(onClick={video?.pause()}){Text("Pause")}
    }
}
@Composable private fun SelectedPreview(item:StudioItem,library:StudioLibrary,foreground:Boolean){
    val context=LocalContext.current
    when(item.kind){
        MediaKind.PHOTO -> library.file(item)?.let{PhotoPreview(it,item.name)} ?: Text("Photo unavailable")
        MediaKind.VIDEO -> library.file(item)?.let{key(item.id){VideoPreview(it,foreground)}} ?: Text("Video unavailable")
        MediaKind.YOUTUBE -> {
            Text("Plays through YouTube. No video is downloaded.")
            Button(onClick={
                val url=VideoLinks.canonical(item.location)
                if(url!=null)runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{library.message="No supported player available"}
            }){Text("Open in YouTube")}
        }
    }
}
@Composable internal fun ProjectorScreen(library:StudioLibrary,reduced:Boolean,foreground:Boolean){
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var link by remember{mutableStateOf("")}
    var distance by remember{mutableStateOf(30f)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){busy=true;scope.launch{try{library.addFile(uri)}catch(e:Exception){library.message=e.message ?: "Import failed"}finally{busy=false}}}
    }
    val selected=library.selected
    if(selected!=null)PrismPanel("ON-DEVICE PREVIEW",selected.name){SelectedPreview(selected,library,foreground)}
    else InstrumentHero(reduced || !foreground)
    PrismPanel("SOURCE","Choose your media"){
        Button(onClick={picker.launch(arrayOf("image/*","video/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Photos & videos")}
        OutlinedTextField(value=link,onValueChange={link=it.take(2048)},label={Text("YouTube video link")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedButton(onClick={try{library.addLink(link);link=""}catch(e:Exception){library.message=e.message.orEmpty()}},enabled=link.isNotBlank()&&!busy){Text("Add YouTube link")}
        if(busy)CircularProgressIndicator()
        if(library.message.isNotEmpty())Text(library.message)
    }
    PrismPanel("PROJECTION","Physical output unavailable"){
        Text("This phone has no verified image-forming light output. Media plays on this screen only.")
        Text("Target: 14-inch · 16:9")
        Text("Distance: "+distance.toInt()+" cm (target)")
        Slider(value=distance,onValueChange={distance=it},valueRange=20f..50f,steps=29)
        Text(String.format(java.util.Locale.ROOT,"Required horizontal field: %.1f°",ProjectorGeometry.horizontalFov(distance.toDouble())))
        Button(onClick={},enabled=false,modifier=Modifier.fillMaxWidth()){Text("Start projection")}
        Text("Focus, alignment and light output require supported projection hardware.")
    }
}
@Composable internal fun StudioLibraryScreen(library:StudioLibrary,open:()->Unit){
    if(library.items.isEmpty())PrismPanel("LIBRARY","Your library is empty"){Text("Add photos, videos or YouTube links in Projector.")}
    library.items.forEach{item->
        PrismPanel(item.kind.name,item.name){
            Button(onClick={library.selected=item;open()}){Text("Open preview")}
            OutlinedButton(onClick={library.remove(item)}){Text("Remove")}
        }
    }
    if(library.message.isNotEmpty())Text(library.message)
}
