package com.optovox.research

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal val Midnight=Color(0xFF070D19)
internal val Glacial=Color(0xFF75DFFF)
internal val Ember=Color(0xFFFFC57D)
private val blades=listOf(
    listOf(Offset(50f,7f),Offset(82f,25f),Offset(69f,42f),Offset(50f,30f),Offset(50f,19f)),
    listOf(Offset(87.239f,28.5f),Offset(87.651f,65.213f),Offset(66.428f,62.454f),Offset(67.321f,40f),Offset(76.847f,34.5f)),
    listOf(Offset(87.239f,71.5f),Offset(55.651f,90.213f),Offset(47.428f,70.454f),Offset(67.321f,60f),Offset(76.847f,65.5f)),
    listOf(Offset(50f,93f),Offset(18f,75f),Offset(31f,58f),Offset(50f,70f),Offset(50f,81f)),
    listOf(Offset(12.761f,71.5f),Offset(12.349f,34.787f),Offset(33.572f,37.546f),Offset(32.679f,60f),Offset(23.153f,65.5f)),
    listOf(Offset(12.761f,28.5f),Offset(44.349f,9.787f),Offset(52.572f,29.546f),Offset(32.679f,40f),Offset(23.153f,34.5f))
)
private val tints=listOf(Color(0xFFE2FAFF),Color(0xFF75DFFF),Color(0xFF449CCF),Color(0xFFFFBD73),Color(0xFFFFE1B2),Color(0xFFA9EEFF))

@Composable internal fun PrismMark(modifier:Modifier=Modifier,elapsed:Float=2600f,tiltX:Float=0f,tiltY:Float=0f) {
    Canvas(modifier) {
        val k=size.minDimension/100f
        val c=center
        fun pt(x:Float,y:Float)=c+Offset((x-50)*k,(y-50)*k)
        val core=PrismMotion.core(elapsed)
        drawCircle(Brush.radialGradient(listOf(Glacial.copy(alpha=.16f*core),Ember.copy(alpha=.07f*core),Color.Transparent),c,49*k),49*k,c)
        blades.forEachIndexed { i,poly ->
            val q=PrismMotion.blade(elapsed,i)
            if(q>0) {
                val a=(1-q)*.9f; val s=.65f+.35f*q
                val path=Path()
                poly.forEachIndexed { j,p ->
                    val x=(p.x-50)*s;val y=(p.y-50)*s
                    val v=pt(50+x*cos(a)-y*sin(a),50+x*sin(a)+y*cos(a))
                    if(j==0)path.moveTo(v.x,v.y) else path.lineTo(v.x,v.y)
                }
                path.close()
                // Portable extruded side faces use the same canonical front geometry.
                val vertices=poly.map { p ->
                    val x=(p.x-50)*s;val y=(p.y-50)*s
                    pt(50+x*cos(a)-y*sin(a),50+x*sin(a)+y*cos(a))
                }
                val depth=3.8f+4f*(1-q)
                val offset=Offset(depth*(.55f+tiltY/28f)*k,depth*(.70f-tiltX/28f)*k)
                vertices.forEachIndexed { j,v ->
                    val b=vertices[(j+1)%vertices.size]
                    if(b.x<v.x){
                        val side=Path().apply {moveTo(v.x,v.y);lineTo(b.x,b.y);lineTo(b.x+offset.x,b.y+offset.y);lineTo(v.x+offset.x,v.y+offset.y);close()}
                        drawPath(side,Brush.linearGradient(listOf(tints[i].copy(alpha=q*.65f),Midnight.copy(alpha=q)),v,v+offset))
                    }
                }
                drawPath(path,Brush.linearGradient(listOf(tints[i].copy(alpha=q),tints[i].copy(alpha=.65f*q)),pt(20f,8f),pt(80f,95f)))
                drawPath(path,Color.White.copy(alpha=.20f*q),style=Stroke(.45f*k))
            }
        }
        val d=Path().apply {
            moveTo(c.x,c.y-7*k*core);lineTo(c.x+7*k*core,c.y);lineTo(c.x,c.y+7*k*core);lineTo(c.x-7*k*core,c.y);close()
        }
        drawPath(d,Color.White.copy(alpha=core))
    }
}
@Composable internal fun PrismWordmark(modifier:Modifier=Modifier,color:Color=Color.White) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(fontWeight=FontWeight.Light)){append("Ski")}
        withStyle(SpanStyle(fontWeight=FontWeight.ExtraBold)){append("me")}
    },modifier=modifier,color=color,fontSize=34.sp,letterSpacing=1.6.sp)
}
@Composable internal fun OpticalDepth(modifier:Modifier=Modifier,frozen:Boolean=false) {
    val loop=if(frozen) .35f else {
        val transition=rememberInfiniteTransition(label="optical depth")
        val phase by transition.animateFloat(0f,1f,infiniteRepeatable(tween(18000,easing=LinearEasing),RepeatMode.Restart),label="depth")
        phase
    }
    Canvas(modifier) {
        val c=Offset(size.width*.5f,size.height*.42f)
        val r=size.minDimension*.7f
        if(r>0) drawCircle(Brush.radialGradient(listOf(Glacial.copy(alpha=.15f),Color.Transparent),c,r),r,c)
        for(j in 0 until 64) {
            val x=sin(j*13.17f);val y=cos(j*7.31f)
            val z=(j*.618033f+loop)%1f
            val depth=.45f+z*1.6f
            val p=c+Offset(x*size.width*.38f/depth,y*size.height*.42f/depth)
            if(p.x in 0f..size.width && p.y in 0f..size.height)
                drawCircle((if(j%5==0)Ember else Glacial).copy(alpha=.14f+.35f*(1-z)),.7f+(1-z)*1.9f,p)
        }
        for(j in 0 until 4) {
            val q=(j+1)/4f;val width=size.width*(.28f+q*.65f);val h=width*.34f
            val y=c.y+(q-.5f)*size.height*.25f
            drawOval(Glacial.copy(alpha=.08f+.04f*j),Offset(c.x-width/2,y-h/2),Size(width,h),style=Stroke(1f))
        }
    }
}
@Composable internal fun PrismLaunch(fixedFrame:Float?=null,onFinish:()->Unit) {
    val clock=remember{Animatable(0f)}
    LaunchedEffect(fixedFrame){if(fixedFrame==null){clock.animateTo(2600f,tween(2600,easing=LinearEasing));onFinish()}}
    val t=fixedFrame ?: clock.value;val word=PrismMotion.word(t)
    Box(Modifier.fillMaxSize().background(Midnight).safeDrawingPadding()) {
        OpticalDepth(Modifier.fillMaxSize(),fixedFrame!=null)
        Column(Modifier.align(Alignment.Center).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(226.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.fillMaxSize().graphicsLayer{rotationX=24f*(1-PrismMotion.phase(t,0f,1900f));cameraDistance=14*density}){
                    drawCircle(Brush.linearGradient(listOf(Glacial.copy(alpha=.7f),Color.Transparent,Ember.copy(alpha=.65f))),size.minDimension/2-2f,style=Stroke(2f))
                }
                PrismGpu(Modifier.size(205.dp),elapsed=t,enabled=t>=1250f)
            }
            PrismWordmark(Modifier.graphicsLayer{alpha=word;translationY=18.dp.toPx()*(1-word)})
            Text("BEYOND THE SCREEN",color=Glacial,letterSpacing=3.sp,fontSize=12.sp,modifier=Modifier.graphicsLayer{alpha=word})
            Text("OPTICAL RESEARCH",color=Color.White.copy(alpha=.8f),letterSpacing=2.sp,fontSize=11.sp,modifier=Modifier.graphicsLayer{alpha=word})
        }
        TextButton(onClick=onFinish,modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=16.dp).heightIn(min=48.dp)){Text("Skip",color=Color.White)}
    }
}
@Composable internal fun InstrumentHero(frozen:Boolean) {
    var rx by remember{mutableFloatStateOf(0f)};var ry by remember{mutableFloatStateOf(0f)}
    val x by animateFloatAsState(if(frozen)0f else rx,animationSpec=if(frozen)snap() else spring(dampingRatio=.65f,stiffness=400f),label="tilt x")
    val y by animateFloatAsState(if(frozen)0f else ry,animationSpec=if(frozen)snap() else spring(dampingRatio=.65f,stiffness=400f),label="tilt y")
    val shape=RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Midnight).border(1.dp,Brush.linearGradient(listOf(Glacial.copy(alpha=.65f),Color.Transparent,Ember.copy(alpha=.4f))),shape)){
        OpticalDepth(Modifier.matchParentSize(),frozen)
        Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text("SKIME / R&D",color=Glacial,fontSize=11.sp,letterSpacing=2.sp,fontWeight=FontWeight.SemiBold)
                Text("RESEARCH",color=Glacial,fontSize=11.sp,fontWeight=FontWeight.Bold)
            }
            val drag=if(frozen)Modifier else Modifier.pointerInput(Unit){
                detectDragGestures(onDragEnd={rx=0f;ry=0f},onDragCancel={rx=0f;ry=0f}){change,amount->change.consume();rx=(rx-amount.y/5).coerceIn(-14f,14f);ry=(ry+amount.x/5).coerceIn(-14f,14f)}
            }
            Box(Modifier.fillMaxWidth().height(190.dp).then(drag).graphicsLayer{rotationX=x;rotationY=y;cameraDistance=14*density},contentAlignment=Alignment.Center){
                for(j in 0 until 3){
                    Canvas(Modifier.size((145+j*20).dp).graphicsLayer{rotationX=28f+j*10f;translationY=(j*7-7).dp.toPx();cameraDistance=14*density}){
                        drawCircle(Brush.linearGradient(listOf(Glacial.copy(alpha=.65f),Color.White.copy(alpha=.08f),Ember.copy(alpha=.45f))),size.minDimension/2-2f,style=Stroke(2f))
                    }
                }
                PrismGpu(Modifier.size(145.dp),tiltX=x,tiltY=y,enabled=!frozen)
            }
            Text("Optical laboratory",color=Color.White,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Text("Characterise light. Measure the evidence.",color=Color(0xFFBFCFE7),style=MaterialTheme.typography.bodyMedium)
        }
    }
}
@Composable internal fun PrismPanel(title:String,subtitle:String,content:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp,MaterialTheme.colorScheme.outlineVariant,shape).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Text(title,color=MaterialTheme.colorScheme.primary,fontSize=12.sp,letterSpacing=1.4.sp,fontWeight=FontWeight.Bold)
        Text(subtitle,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
        content()
    }
}

@Composable internal fun PrismNavIcon(index:Int) {
    val color=LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u=size.width/24f
        fun p(x:Float,y:Float)=Offset(x*u,y*u)
        when(index) {
            0 -> { drawCircle(color,8*u,p(12f,12f),style=Stroke(1.6f*u));drawCircle(color,2.5f*u,p(12f,12f));drawLine(color,p(12f,2f),p(12f,5f),1.6f*u);drawLine(color,p(12f,19f),p(12f,22f),1.6f*u) }
            1 -> { drawRoundRect(color,p(4f,3f),Size(16*u,18*u),cornerRadius=androidx.compose.ui.geometry.CornerRadius(3*u),style=Stroke(1.6f*u));for(y in listOf(8f,12f,16f))drawLine(color,p(8f,y),p(16f,y),1.5f*u) }
            else -> { drawCircle(color,9*u,p(12f,12f),style=Stroke(1.6f*u));drawCircle(color,1.2f*u,p(12f,7f));drawLine(color,p(12f,10f),p(12f,17f),1.8f*u) }
        }
    }
}
@Composable internal fun JournalHero(count:Int,frozen:Boolean,modifier:Modifier=Modifier) {
    val shape=RoundedCornerShape(26.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(Midnight).border(1.dp,Brush.linearGradient(listOf(Glacial.copy(alpha=.5f),Color.Transparent,Ember.copy(alpha=.3f))),shape)){
        OpticalDepth(Modifier.matchParentSize(),frozen)
        Column(Modifier.fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("SKIME / ARCHIVE",color=Glacial,fontSize=12.sp,letterSpacing=2.sp)
            PrismMark(Modifier.size(66.dp))
            Text("Research journal",color=Color.White,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
            Text("$count local observations",color=Color(0xFFBFCFE7))
        }
    }
}
