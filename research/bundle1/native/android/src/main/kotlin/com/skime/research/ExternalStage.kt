package com.skime.research

import android.app.Presentation
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSavedStateRegistryOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

// Page steps sent from the phone console to a document shown on the external screen.
internal object StageLink {
    var pageRequest by mutableIntStateOf(0)
        private set
    var pageStep=0
        private set
    fun stepPage(step:Int){pageStep=step;pageRequest++}
}

// The first connected presentation display (HDMI, USB-C, Cast or wireless display), updated live.
@Composable internal fun rememberPresentationDisplay():Display?{
    val context=LocalContext.current
    var display by remember{mutableStateOf<Display?>(null)}
    DisposableEffect(context){
        val manager=context.getSystemService(DisplayManager::class.java)
        fun refresh(){display=manager?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.firstOrNull()}
        refresh()
        val listener=object:DisplayManager.DisplayListener{
            override fun onDisplayAdded(displayId:Int){refresh()}
            override fun onDisplayRemoved(displayId:Int){refresh()}
            override fun onDisplayChanged(displayId:Int){refresh()}
        }
        manager?.registerDisplayListener(listener,null)
        onDispose{manager?.unregisterDisplayListener(listener)}
    }
    return display
}

// Gives the external screen its own content instead of a mirror of the phone, controls included.
// While presenting, the content plays only here and the phone becomes the remote: one player, no duplicate audio.
@Composable internal fun ExternalStageHost(display:Display?,library:StudioLibrary,presenter:PresenterState,presenting:Boolean,foreground:Boolean,reduced:Boolean){
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current
    val saved=LocalSavedStateRegistryOwner.current
    val showing=rememberUpdatedState(presenting)
    val visible=rememberUpdatedState(foreground)
    val current=rememberUpdatedState(presenter)
    DisposableEffect(display?.displayId,context){
        if(display==null){onDispose{}}else{
            val stage=Presentation(context,display)
            val view=ComposeView(context).apply{
                setViewTreeLifecycleOwner(lifecycle)
                setViewTreeSavedStateRegistryOwner(saved)
                setContent{
                    MaterialTheme(colorScheme=darkColorScheme()){
                        StageScreen(library,current.value,StagePolicy.showsContent(true,showing.value),visible.value,reduced)
                    }
                }
            }
            stage.setContentView(view)
            val shown=runCatching{stage.show()}.isSuccess
            if(!shown)library.message="The connected screen could not be used. Skime will present on this phone."
            onDispose{runCatching{stage.dismiss()}}
        }
    }
}
@Composable private fun StageScreen(library:StudioLibrary,presenter:PresenterState,presenting:Boolean,foreground:Boolean,reduced:Boolean){
    val selected=library.selected
    val density=LocalDensity.current.density
    Box(Modifier.fillMaxSize().background(Color.Black),contentAlignment=Alignment.Center){
        if(presenting&&selected!=null){
            val projection=library.projection
            CompositionLocalProvider(LocalContentColor provides Color.White){
                Column(Modifier.fillMaxSize().padding(projection.margin.dp).projectionTransform(projection,density),verticalArrangement=Arrangement.Center){
                    SelectedPreview(selected,library,foreground,fullScreen=true,reduced=reduced,stage=true)
                }
            }
            val at=presenter.remotePointer
            if(presenter.pointer&&!presenter.blackout&&at!=null){
                Canvas(Modifier.fillMaxSize()){
                    val centre=Offset(at.x*size.width,at.y*size.height)
                    drawCircle(Brush.radialGradient(listOf(Color.Red.copy(alpha=.95f),Color.Red.copy(alpha=.35f),Color.Transparent),centre,72f),72f,centre)
                    drawCircle(Color.White,12f,centre)
                }
            }
            if(presenter.blackout)Box(Modifier.fillMaxSize().background(Color.Black))
        }else{
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text("Skime",color=Color.White,fontSize=56.sp)
                Text("Ready to present. Choose Full screen on your phone.",color=Color.White.copy(alpha=.7f),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
            }
        }
    }
}

// The phone's remote while the content shows on the external screen.
@Composable internal fun StageConsole(library:StudioLibrary,presenter:PresenterState,item:StudioItem,done:()->Unit){
    val toggles=item.kind==MediaKind.VIDEO||item.kind==MediaKind.AUDIO||library.preferences(item).automatic
    Surface(Modifier.fillMaxSize(),color=Color(0xFF0B1220),contentColor=Color.White){
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            PresenterBar(presenter)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(item.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,maxLines=2)
                TextButton(onClick=done,modifier=Modifier.heightIn(min=48.dp)){Text("Done")}
            }
            Text("Showing on the external screen",style=MaterialTheme.typography.bodyMedium,color=Color.White.copy(alpha=.7f))
            if(library.automaticPreparing){CircularProgressIndicator();Text("Preparing next preview…")}
            if(presenter.blackout)Button(onClick={presenter.blackout=false},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Show content")}
            PointerPad(presenter)
            if(item.kind==MediaKind.DOCUMENT)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={StageLink.stepPage(-1)},modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Previous page")}
                OutlinedButton(onClick={StageLink.stepPage(1)},modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Next page")}
            }
            PlaybackTransport(library,toggle=toggles)
        }
    }
}
// Touch area on the phone that moves the pointer dot on the external screen.
@Composable private fun PointerPad(presenter:PresenterState){
    val shape=RoundedCornerShape(SkimeTokens.radiusCard)
    Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).background(Color.White.copy(alpha=.06f),shape).border(1.dp,Color.White.copy(alpha=.2f),shape)
        .semantics{contentDescription=if(presenter.pointer)"Pointer pad. Drag to point on the external screen." else "Pointer pad. Turn on Pointer first."}
        .pointerInput(presenter){
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false)
                fun place(at:Offset){if(presenter.pointer)presenter.remotePointer=StagePolicy.normalize(at.x,at.y,size.width.toFloat(),size.height.toFloat())?.let{Offset(it.first,it.second)}}
                place(down.position)
                do{
                    val event=awaitPointerEvent()
                    event.changes.firstOrNull()?.takeIf{it.pressed}?.let{place(it.position)}
                }while(event.changes.any{it.pressed})
                presenter.remotePointer=null
            }
        },contentAlignment=Alignment.Center){
        Text(if(presenter.pointer)"Drag here to point on the screen" else "Turn on Pointer to point on the screen",color=Color.White.copy(alpha=.7f),textAlign=TextAlign.Center,modifier=Modifier.padding(16.dp))
        val at=presenter.remotePointer
        if(presenter.pointer&&at!=null)Canvas(Modifier.fillMaxSize()){drawCircle(Color.Red,16f,Offset(at.x*size.width,at.y*size.height))}
    }
}
