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

private val Graphite=Midnight
private val Optical=Glacial
private val LightColors=lightColorScheme(primary=Color(0xFF00648A),background=Color(0xFFF3F7FC),surface=Color.White,onSurface=Color(0xFF102139),onBackground=Color(0xFF102139))
private val DarkColors=darkColorScheme(primary=Optical,background=Graphite,surface=Color(0xFF142135),onSurface=Color(0xFFF3F7FF),onBackground=Color(0xFFF3F7FF),onPrimary=Graphite)

class MainActivity : ComponentActivity() {
    private lateinit var lab: OpticalLab
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        lab=OpticalLab(this)
        val reduced=runCatching { Settings.Global.getFloat(contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f }.getOrDefault(false) || getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode==true
        val previewTab=if(BuildConfig.DEBUG && intent.hasExtra("optovoxTab")) intent.getIntExtra("optovoxTab",0).coerceIn(0,2) else null
        val previewFrame=if(BuildConfig.DEBUG && intent.hasExtra("optovoxFrame")) intent.getIntExtra("optovoxFrame",2600).coerceIn(0,2600).toFloat() else null
        setContent { MaterialTheme(colorScheme=if(isSystemInDarkTheme()) DarkColors else LightColors) { Root(lab,reduced,previewTab,previewFrame) { share(it) } } }
    }
    override fun onResume() { super.onResume(); lab.foreground=true; lab.refresh() }
    override fun onPause() { lab.foreground=false; lab.stop("Application inactive"); super.onPause() }
    override fun onDestroy() { lab.close(); super.onDestroy() }
    private fun share(value:String) { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,value) },"Share observations")) }
}

@Composable private fun Root(lab:OpticalLab,reduced:Boolean,previewTab:Int?,previewFrame:Float?,share:(String)->Unit) {
    var intro by remember { mutableStateOf(!reduced && previewTab==null) }
    var tab by remember { mutableIntStateOf(previewTab ?: 0) }
    if(intro) {
        PrismLaunch(previewFrame) { intro=false }
    } else {
        Scaffold(bottomBar={ Column { if(lab.engaged) Button(onClick={lab.stop("Manual stop")},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError),modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp).heightIn(min=48.dp)){Text("STOP LIGHT")} 
            NavigationBar { listOf("Laboratory","Records","About").forEachIndexed { index,name ->
            NavigationBarItem(selected=tab==index,onClick={if(tab!=index)lab.stop("Left laboratory");tab=index},icon={PrismNavIcon(index)},label={Text(name)})
        } } } }) { padding ->
            val entry=remember{androidx.compose.animation.core.Animatable(1f)}
            LaunchedEffect(tab,reduced,lab.engaged){ if(!reduced && !lab.engaged){entry.snapTo(.94f);entry.animateTo(1f,androidx.compose.animation.core.tween(380))}else entry.snapTo(1f) }
            Column(Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                when(tab) {
                    0 -> LabScreen(lab,reduced,entry.value)
                    1 -> {
                        JournalHero(lab.records.size,reduced || lab.engaged || !lab.foreground,Modifier.graphicsLayer{scaleX=entry.value;scaleY=entry.value})
                        Text("Local user observations, not calibrated measurements.")
                        if(lab.records.isEmpty()) PrismPanel("LOCAL RECORDS","No observations yet"){Text("Save an observation in the laboratory to begin your research journal.")}
                        lab.records.forEachIndexed { index,record -> PrismPanel("RECORD "+(lab.records.size-index),"User observation"){Text(record)} }
                        if(lab.records.isNotEmpty()) { Button(onClick={share(lab.records.joinToString("\n\n"))}){Text("Share observations")}; OutlinedButton(onClick={lab.clear()}){Text("Delete all observations")} }
                    }
                    else -> {
                        Box(Modifier.graphicsLayer{scaleX=entry.value;scaleY=entry.value}){InstrumentHero(reduced || lab.engaged || !lab.foreground)}
                        PrismPanel("IDENTITY","Beyond the screen"){PrismWordmark(color=MaterialTheme.colorScheme.onBackground);Text("Six prismatic blades converge around an open aperture, a symbol of the investigation of light.")}
                        PrismPanel("RESEARCH INTEGRITY","What Optovox does"){Text("Research platform. Steady torch control only; spatial control and physical image projection are not established.")}
                        PrismPanel("LOCAL BY DESIGN","Privacy"){Text("No camera capture, networking or accounts. Observations remain local unless you share them.")}
                    }
                }
            }
        }
    }
}
@Composable private fun LabScreen(lab:OpticalLab,reduced:Boolean,entry:Float) {
    var note by remember { mutableStateOf("") }
    Box(Modifier.graphicsLayer{scaleX=entry;scaleY=entry}){InstrumentHero(reduced || lab.engaged || !lab.foreground)}
    PrismPanel("01 / LIVE STATE","Instrument status"){Text(lab.status,style=MaterialTheme.typography.titleMedium)}
    PrismPanel("SAFETY / PREPARE","Safe setup") {
    Text("Steady torch only. Never aim at eyes. Use a matte wall; stop if uncomfortable or warm. No projection is established.")
    Row(verticalAlignment=Alignment.CenterVertically) {
        Checkbox(checked=lab.ack,onCheckedChange={lab.ack=it},enabled=!lab.engaged)
        Text("I have prepared a safe setup")
    }
    }
    PrismPanel("02 / LIGHT CONTROL","Steady illumination") {
    Text("Requested strength: ${lab.level} / ${lab.maxLevel}")
    if(lab.maxLevel>1) Slider(value=lab.level.toFloat(),onValueChange={lab.level=it.toInt().coerceIn(1,lab.maxLevel)},valueRange=1f..lab.maxLevel.toFloat(),steps=(lab.maxLevel-2).coerceAtLeast(0),enabled=!lab.engaged)
    Text("Set before starting. Hardware strength levels are discrete, not measured brightness.")
    Button(onClick={lab.start()},enabled=lab.canStart,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Start steady light")}
    OutlinedButton(onClick={lab.stop("Manual stop")},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Stop light")}
    Text("15-second maximum · 30-second cooldown · no automatic restart",style=MaterialTheme.typography.bodySmall)
    }
    PrismPanel("03 / OBSERVATION","Research journal") {
    Text("Distance: ${lab.distance} cm",style=MaterialTheme.typography.titleMedium)
    Slider(value=lab.distance.toFloat(),onValueChange={lab.distance=it.toInt()},valueRange=5f..50f,steps=44,enabled=!lab.engaged)
    OutlinedTextField(value=note,onValueChange={note=it.take(500)},label={Text("Describe observed pattern")},enabled=!lab.engaged,modifier=Modifier.fillMaxWidth())
    Button(onClick={lab.save(note);note=""},enabled=!lab.engaged && note.isNotBlank()){Text("Save observation")}
    }
    PrismPanel("04 / DEVICE","Available capabilities") {
    Text(lab.capability)
    TextButton(onClick={lab.refresh()},enabled=!lab.engaged){Text("Refresh capabilities")}
    }
}
