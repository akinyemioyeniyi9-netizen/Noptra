package com.skime.research

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Presenter state for one full-screen presentation: blackout, laser pointer and elapsed time.
internal class PresenterState{
    var blackout by mutableStateOf(false)
    var pointer by mutableStateOf(false)
    var pointerAt by mutableStateOf<Offset?>(null)
    // Pointer position on an external screen, 0..1 on each axis.
    var remotePointer by mutableStateOf<Offset?>(null)
    val startedAt=android.os.SystemClock.elapsedRealtime()
}
internal fun formatElapsed(milliseconds:Long):String{
    val seconds=(milliseconds/1000).coerceAtLeast(0)
    return if(seconds>=3600)String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds%3600/60,seconds%60) else String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PresenterBar(state:PresenterState){
    var elapsed by remember{mutableLongStateOf(0L)}
    LaunchedEffect(state){while(true){elapsed=android.os.SystemClock.elapsedRealtime()-state.startedAt;delay(1000)}}
    val large=androidx.compose.ui.platform.LocalDensity.current.fontScale>=1.3f
    val timer:@Composable ()->Unit={Text(formatElapsed(elapsed),Modifier.semantics{contentDescription="Elapsed presentation time"},style=MaterialTheme.typography.titleMedium)}
    val controls:@Composable ()->Unit={
        FilterChip(selected=state.pointer,onClick={state.pointer=!state.pointer;state.pointerAt=null},label={Text("Pointer")},modifier=Modifier.heightIn(min=48.dp).semantics{contentDescription=if(state.pointer)"Pointer on" else "Pointer off"})
        OutlinedButton(onClick={state.blackout=true},modifier=Modifier.heightIn(min=48.dp)){Text("Blackout")}
    }
    if(large)Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        timer()
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){controls()}
    }else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        timer()
        Spacer(Modifier.weight(1f))
        controls()
    }
}
// Blackout hides the content until tapped; pointer mode shows a glowing dot where the finger touches.
@Composable internal fun PresenterOverlay(state:PresenterState){
    if(state.pointer&&!state.blackout){
        Box(Modifier.fillMaxSize().pointerInput(state){
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false)
                state.pointerAt=down.position
                do{
                    val event=awaitPointerEvent()
                    state.pointerAt=event.changes.firstOrNull()?.takeIf{it.pressed}?.position
                }while(event.changes.any{it.pressed})
                state.pointerAt=null
            }
        }){
            state.pointerAt?.let{at->
                Canvas(Modifier.fillMaxSize()){
                    drawCircle(Brush.radialGradient(listOf(Color.Red.copy(alpha=.95f),Color.Red.copy(alpha=.35f),Color.Transparent),at,56f),56f,at)
                    drawCircle(Color.White,10f,at)
                }
            }
        }
    }
    if(state.blackout)Box(Modifier.fillMaxSize().background(Color.Black).clickable{state.blackout=false}.semantics{contentDescription="Blackout. Tap to resume."})
}
