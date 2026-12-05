package com.skime.research

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

private data class RenderedPage(val bitmap:Bitmap,val count:Int)
private fun renderPDF(file:File,index:Int):RenderedPage{
    ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).use{fd->
        PdfRenderer(fd).use{renderer->
            require(renderer.pageCount>0){"Empty PDF"}
            renderer.openPage(index.coerceIn(0,renderer.pageCount-1)).use{page->
                val ratio=1600f/maxOf(page.width,page.height)
                val bitmap=Bitmap.createBitmap((page.width*ratio).toInt().coerceAtLeast(1),(page.height*ratio).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return RenderedPage(bitmap,renderer.pageCount)
            }
        }
    }
}
@Composable private fun PDFPresentation(file:File,foreground:Boolean,library:StudioLibrary,item:StudioItem,reduced:Boolean,stage:Boolean=false){
    var page by remember(file){mutableIntStateOf(0)}
    var count by remember(file){mutableIntStateOf(0)}
    var rotate by remember(file){mutableIntStateOf(0)}
    var zoom by remember(file){mutableFloatStateOf(1f)}
    var panX by remember(file,page){mutableFloatStateOf(0f)}
    var panY by remember(file,page){mutableFloatStateOf(0f)}
    var choosePage by remember{mutableStateOf(false)}
    var pageEntry by remember{mutableStateOf("")}
    var outgoing by remember(file){mutableStateOf<StudioSnapshot?>(null)}
    val p=library.preferences(item)
    var settings by remember{mutableStateOf(false)}
    var failed by remember(file,page){mutableStateOf(false)}
    val result by produceState<RenderedPage?>(null,file,page){
        value=null
        val loaded=withContext(Dispatchers.IO){runCatching{renderPDF(file,page)}}
        value=loaded.getOrNull();failed=loaded.isFailure
        value?.let{count=it.count}
    }
    LaunchedEffect(result,failed){val rendered=result;if(rendered!=null){outgoing=library.recordVisual(item.id+"-page-"+page,StudioSnapshot.ImageFrame(rendered.bitmap));library.markPreviewed(item)}else if(failed)library.previewFailed(item)}
    if(failed)Text("PDF unavailable: damaged, empty or password protected.")
    else if(result==null)CircularProgressIndicator()
    else{
        Box((if(stage)Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(320.dp)).clipToBounds(),contentAlignment=Alignment.Center){
            val bitmap=result!!.bitmap
            val display=remember(bitmap,rotate){
                if(rotate==0)bitmap else Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,android.graphics.Matrix().apply{postRotate(rotate.toFloat())},true)
            }
            StudioEntrance(p.transition,item.id+"-page-"+page,reduced,outgoing){
                Image(display.asImageBitmap(),"PDF page "+(page+1),Modifier.fillMaxSize()
                    .pointerInput(display){detectTransformGestures{_,pan,scale,_->
                        zoom=(zoom*scale).coerceIn(1f,3f)
                        val fit=minOf(size.width.toFloat()/display.width,size.height.toFloat()/display.height)
                        val limitX=((display.width*fit*zoom-size.width)/2).coerceAtLeast(0f)
                        val limitY=((display.height*fit*zoom-size.height)/2).coerceAtLeast(0f)
                        panX=(panX+pan.x).coerceIn(-limitX,limitX);panY=(panY+pan.y).coerceIn(-limitY,limitY)
                    }}
                    .graphicsLayer{scaleX=zoom;scaleY=zoom;translationX=panX;translationY=panY},
                    contentScale=ContentScale.Fit)
            }
        }
        if(!stage){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            OutlinedButton(onClick={page--},enabled=page>0){Text("Previous")}
            TextButton(onClick={pageEntry=(page+1).toString();choosePage=true}){Text("Page "+(page+1)+" / "+count)}
            OutlinedButton(onClick={page++},enabled=page+1<count){Text("Next")}
        }
        Text("Zoom: "+String.format(java.util.Locale.ROOT,"%.1f×",zoom))
        Slider(value=zoom,onValueChange={zoom=it;panX=0f;panY=0f},valueRange=1f..3f)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            OutlinedButton(onClick={rotate=(rotate+90)%360;zoom=1f;panX=0f;panY=0f}){Text("Rotate")}
            TextButton(onClick={zoom=1f;panX=0f;panY=0f}){Text("Fit page")}
        }
        TextButton(onClick={settings=true}){Text("Document preferences")}
        PlaybackTransport(library,toggle=p.automatic,ready=result!=null)
        }
    }
    // Page steps from the phone console when this page shows on an external screen.
    val pageRequest=StageLink.pageRequest
    val firstRequest=remember(file){pageRequest}
    LaunchedEffect(pageRequest){if(stage&&pageRequest!=firstRequest&&count>0)page=StagePolicy.page(page,StageLink.pageStep,count)}
    if(choosePage)AlertDialog(onDismissRequest={choosePage=false},title={Text("Go to page")},text={OutlinedTextField(value=pageEntry,onValueChange={pageEntry=it.filter(Char::isDigit).take(9)},label={Text("Page 1–"+count)},singleLine=true)},confirmButton={TextButton(onClick={pageEntry.toIntOrNull()?.let{if(it in 1..count)page=it-1};choosePage=false},enabled=pageEntry.toIntOrNull()?.let{it in 1..count}==true){Text("Go")}},dismissButton={TextButton(onClick={choosePage=false}){Text("Cancel")}})
    if(settings)PlaybackPreferencesSheet(library,item.kind,item){settings=false}
    LaunchedEffect(library.playing,p.automatic,p.duration,foreground,count,settings,choosePage){
        while(library.selected?.id==item.id&&library.playing&&p.automatic&&foreground&&count>0&&!settings&&!choosePage){
            delay((PlaybackPolicy.duration(p.duration)*1000).toLong())
            if(page+1<count)page++ else {library.advance(1,true);break}
        }
    }
}
private fun extractXml(zip:ZipFile,path:String):String {
    val entry=zip.getEntry(path) ?: error("Document component missing")
    require(entry.size in 1..2_000_000){"Document component exceeds preview limit"}
    val factory=SAXParserFactory.newInstance()
    factory.isNamespaceAware=true
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true)
    factory.setFeature("http://xml.org/sax/features/external-general-entities",false)
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false)
    val parser=factory.newSAXParser()
    val text=StringBuilder()
    var inside=0
    val handler=object:DefaultHandler(){
        override fun startElement(uri:String?,localName:String?,qName:String?,attributes:Attributes?){
            if(localName in setOf("t","p","v","h","span","text"))inside++
        }
        override fun characters(ch:CharArray,start:Int,length:Int){
            if(inside>0&&text.length<100_000)text.append(ch,start,minOf(length,100_000-text.length))
        }
        override fun endElement(uri:String?,localName:String?,qName:String?){
            if(localName in setOf("t","p","v","h","span","text")){inside=(inside-1).coerceAtLeast(0);if(localName in setOf("p","v","h"))text.append('\n')}
            require(text.length<=110_000){"Document text exceeds preview limit"}
        }
    }
    val bytes=zip.getInputStream(entry).use{input->
        val buffer=java.io.ByteArrayOutputStream()
        val chunk=ByteArray(8192)
        var total=0
        while(true){val n=input.read(chunk);if(n<0)break;total+=n;require(total<=2_000_000){"Expanded document exceeds limit"};buffer.write(chunk,0,n)}
        buffer.toByteArray()
    }
    parser.parse(InputSource(bytes.inputStream()),handler)
    return text.toString().trim()
}
internal fun documentSections(file:File):List<String>{
    val ext=file.extension.lowercase()
    if(ext in DocumentPolicy.textExtensions){
        require(file.length() in 1..2_000_000){"Text preview exceeds 2 MB"}
        return listOf(file.readText(Charsets.UTF_8))
    }
    if(ext !in setOf("docx","pptx","ppsx","xlsx","odt","odp","ods"))return emptyList()
    ZipFile(file).use{zip->
        require(zip.size()<=2048){"Document has too many components"}
        val names=zip.entries().toList().map{it.name}
        val paths=when(ext){
            "docx"->listOf("word/document.xml")
            "pptx","ppsx"->DocumentPolicy.orderedSlidePaths(names).take(100)
            "xlsx"->listOf("xl/sharedStrings.xml").filter{it in names}+names.filter{Regex("xl/worksheets/sheet[0-9]+\\.xml").matches(it)}.sorted().take(50)
            else->listOf("content.xml")
        }
        require(paths.isNotEmpty()){"No supported document text"}
        var total=0
        return paths.map{path->
            val entry=zip.getEntry(path) ?: error("Missing document component")
            require(entry.size in 1..2_000_000){"Document component exceeds limit"}
            total+=entry.size.toInt()
            require(total<=8_000_000){"Document expanded preview exceeds 8 MB"}
            extractXml(zip,path).take(100_000)
        }
    }
}
@Composable internal fun DocumentPresentation(file:File,foreground:Boolean,library:StudioLibrary,item:StudioItem,reduced:Boolean=false,stage:Boolean=false){
    val context=LocalContext.current
    var error by remember(file){mutableStateOf("")}
    if(file.extension.equals("pdf",true)){PDFPresentation(file,foreground,library,item,reduced,stage);return}
    var loaded by remember(file){mutableStateOf(false)}
    val sections by produceState<List<String>>(emptyList(),file){
        val data=withContext(Dispatchers.IO){runCatching{documentSections(file)}}
        value=data.getOrDefault(emptyList());loaded=true
    }
    var section by remember(file){mutableIntStateOf(0)}
    // Section steps from the phone console when this document shows on an external screen.
    val pageRequest=StageLink.pageRequest
    val firstRequest=remember(file){pageRequest}
    LaunchedEffect(pageRequest){if(stage&&pageRequest!=firstRequest&&sections.isNotEmpty())section=StagePolicy.page(section,StageLink.pageStep,sections.size)}
    var outgoing by remember(file){mutableStateOf<StudioSnapshot?>(null)}
    var settings by remember{mutableStateOf(false)}
    val p=library.preferences(item)
    LaunchedEffect(sections,loaded,section){if(loaded){val text=sections.getOrNull(section);if(text!=null){outgoing=library.recordVisual(item.id+"-section-"+section,StudioSnapshot.TextFrame(text.take(65536)));library.markPreviewed(item)}else library.previewFailed(item)}}
    if(!loaded)CircularProgressIndicator()
    else if(sections.isNotEmpty()){
        if(!stage)Text(if(file.extension.lowercase() in DocumentPolicy.textExtensions)"Text preview" else "Text-only extract · original layout and animations are not reproduced",style=MaterialTheme.typography.bodySmall)
        StudioEntrance(p.transition,item.id+"-section-"+section,reduced,outgoing){Text(sections[section].ifBlank{"No readable text in this section"},modifier=Modifier.fillMaxWidth().heightIn(max=380.dp).verticalScroll(rememberScrollState()).padding(8.dp))}
        if(!stage&&sections.size>1){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                OutlinedButton(onClick={section--},enabled=section>0){Text("Previous")}
                Text((section+1).toString()+" / "+sections.size,Modifier.padding(top=12.dp))
                OutlinedButton(onClick={section++},enabled=section+1<sections.size){Text("Next")}
            }
        }
    }else Text("This document is saved. A compatible installed application is needed for preview.")
    if(!stage){
    OutlinedButton(onClick={
        runCatching{
            val uri=FileProvider.getUriForFile(context,context.packageName+".documents",file)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,DocumentPolicy.mime(file.extension)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure{error="No compatible document viewer installed"}
    }){Text("Open original in compatible app")}
    if(error.isNotEmpty())Text(error)
    PlaybackTransport(library,toggle=sections.isNotEmpty()&&p.automatic,ready=sections.isNotEmpty())
    TextButton(onClick={settings=true}){Text("Document preferences")}
    }
    if(settings)PlaybackPreferencesSheet(library,item.kind,item){settings=false}
    LaunchedEffect(library.playing,p.automatic,p.duration,foreground,sections,settings){
        while(library.selected?.id==item.id&&library.playing&&p.automatic&&foreground&&sections.isNotEmpty()&&!settings){
            delay((PlaybackPolicy.duration(p.duration)*1000).toLong())
            if(section+1<sections.size)section++ else {library.advance(1,true);break}
        }
    }
}
