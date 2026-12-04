package com.optovox.research

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Graphite=Color(0xFF101826)
private val Optical=Color(0xFF78D9FF)
private val LightColors=lightColorScheme(primary=Color(0xFF00658A),background=Color(0xFFF4F7FB),surface=Color.White,onSurface=Color(0xFF162436))
private val DarkColors=darkColorScheme(primary=Optical,background=Graphite,surface=Color(0xFF1C293B),onSurface=Color(0xFFF1F5FB),onPrimary=Graphite)

class MainActivity : ComponentActivity() {
    private lateinit var lab: OpticalLab
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        lab=OpticalLab(this)
        val reduced=Settings.Global.getFloat(contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f
        setContent { MaterialTheme(colorScheme=if(isSystemInDarkTheme()) DarkColors else LightColors) { Root(lab,reduced) { share(it) } } }
    }
    override fun onResume() { super.onResume(); lab.foreground=true; lab.refresh() }
    override fun onPause() { lab.foreground=false; lab.stop("Application inactive"); super.onPause() }
    override fun onDestroy() { lab.close(); super.onDestroy() }
    private fun share(value:String) { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,value) },"Share observations")) }
}

@Composable private fun Mark(modifier:Modifier=Modifier) {
    Canvas(modifier) {
        val k=minOf(size.width,size.height)/100f
        val ox=(size.width-100*k)/2; val oy=(size.height-100*k)/2
        fun pt(x:Float,y:Float)=Offset(ox+x*k,oy+y*k)
        for(y in listOf(25f,50f,75f)) drawLine(Optical,pt(20f,50f),pt(72f,y),3*k)
        drawRect(Optical,pt(72f,18f),Size(19*k,64*k),style=Stroke(3*k))
        drawCircle(Color.White,7*k,pt(20f,50f))
    }
}

@Composable private fun Root(lab:OpticalLab,reduced:Boolean,share:(String)->Unit) {
    var intro by remember { mutableStateOf(!reduced) }
    var reveal by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    val scale by animateFloatAsState(if(reveal) 1f else .94f,label="launch")
    if(intro) {
        LaunchedEffect(Unit){ reveal=true; delay(1200); intro=false }
        Column(Modifier.fillMaxSize().background(Graphite).safeDrawingPadding(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            Mark(Modifier.size(180.dp).graphicsLayer{scaleX=scale;scaleY=scale})
            Text("Optovox",fontSize=34.sp,fontWeight=FontWeight.Bold,color=Color.White)
            Text("Beyond the screen",color=Optical)
            TextButton(onClick={intro=false}){Text("Skip",color=Color.White)}
        }
    } else {
        Scaffold(bottomBar={ NavigationBar { listOf("Laboratory","Records","About").forEachIndexed { index,name ->
            NavigationBarItem(selected=tab==index,onClick={if(tab!=index)lab.stop("Left laboratory");tab=index},icon={Text(listOf("◉","≡","ⓘ")[index])},label={Text(name)})
        } } }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                when(tab) {
                    0 -> LabScreen(lab)
                    1 -> {
                        Text("Records",style=MaterialTheme.typography.headlineMedium)
                        Text("Local user observations, not calibrated measurements.")
                        lab.records.forEach { Card { Text(it,Modifier.padding(16.dp)) } }
                        if(lab.records.isNotEmpty()) { Button(onClick={share(lab.records.joinToString("\n\n"))}){Text("Share observations")}; OutlinedButton(onClick={lab.clear()}){Text("Delete all observations")} }
                    }
                    else -> {
                        Box(Modifier.background(Graphite).padding(16.dp)){Mark(Modifier.size(120.dp))}
                        Text("Beyond the screen",style=MaterialTheme.typography.headlineMedium)
                        Text("Research platform. Steady torch control only; spatial control and physical image projection are not established. No camera capture, networking or accounts. Observations remain local unless you share them.")
                    }
                }
            }
        }
    }
}
@Composable private fun LabScreen(lab:OpticalLab) {
    var note by remember { mutableStateOf("") }
    Card(colors=CardDefaults.cardColors(containerColor=Graphite)) {
        Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
            Mark(Modifier.size(84.dp))
            Column(Modifier.padding(start=12.dp)) {
                Text("Optical laboratory",color=Color.White,style=MaterialTheme.typography.titleLarge)
                Text("Hardware research",color=Optical)
            }
        }
    }
    Text(lab.status,style=MaterialTheme.typography.titleMedium)
    Text("Steady torch only. Never aim at eyes. Use a matte wall; stop if uncomfortable or warm. No projection is established.")
    Row(verticalAlignment=Alignment.CenterVertically) {
        Checkbox(checked=lab.ack,onCheckedChange={lab.ack=it},enabled=!lab.engaged)
        Text("I have prepared a safe setup")
    }
    Text("Requested strength: ${lab.level} / ${lab.maxLevel}")
    if(lab.maxLevel>1) Slider(value=lab.level.toFloat(),onValueChange={lab.level=it.toInt().coerceIn(1,lab.maxLevel)},valueRange=1f..lab.maxLevel.toFloat(),steps=(lab.maxLevel-2).coerceAtLeast(0),enabled=!lab.engaged)
    Text("Set before starting. Hardware strength levels are discrete, not measured brightness.")
    Button(onClick={lab.start()},enabled=lab.canStart,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Start steady light")}
    OutlinedButton(onClick={lab.stop("Manual stop")},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Stop light")}
    Text("15-second maximum · 30-second cooldown · no automatic restart",style=MaterialTheme.typography.bodySmall)
    Text("Distance: ${lab.distance} cm",style=MaterialTheme.typography.titleMedium)
    Slider(value=lab.distance.toFloat(),onValueChange={lab.distance=it.toInt()},valueRange=5f..50f,steps=44,enabled=!lab.engaged)
    OutlinedTextField(value=note,onValueChange={note=it.take(500)},label={Text("Describe observed pattern")},enabled=!lab.engaged,modifier=Modifier.fillMaxWidth())
    Button(onClick={lab.save(note);note=""},enabled=!lab.engaged && note.isNotBlank()){Text("Save observation")}
    Text(lab.capability)
    TextButton(onClick={lab.refresh()},enabled=!lab.engaged){Text("Refresh capabilities")}
}
