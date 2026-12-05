package com.skime.research

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

internal fun auditFixtureRoute(context:android.content.Context):String?{
    if(!BuildConfig.DEBUG)return null
    val emulator=android.os.Build.FINGERPRINT.contains("generic")||android.os.Build.HARDWARE.contains("ranchu")||android.os.Build.HARDWARE.contains("goldfish")
    if(!emulator)return null
    var host=context
    while(host is android.content.ContextWrapper && host !is android.app.Activity){host=host.baseContext}
    val value=(host as? android.app.Activity)?.intent?.getStringExtra("skimeFixture") ?: return null
    val routes=listOf("library","image","video","pdf","audio-eq","transition-crossfade","transition-dissolve","transition-slide","transition-zoom","transition-3d")+(0 until 12).map{"audio-"+it}
    return value.takeIf{it in routes}
}
class MainActivity : ComponentActivity() {
    private lateinit var lab: OpticalLab
    private lateinit var library: StudioLibrary
    private var launchPlayer: android.media.MediaPlayer? = null
    private var soundAttempted = false
    private val experiencePrefs by lazy { getSharedPreferences("skime_experience", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        lab=OpticalLab(this)
        library=StudioLibrary(this)
        val reduced=runCatching { Settings.Global.getFloat(contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f }.getOrDefault(false) || getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode==true
        val previewTab=if(BuildConfig.DEBUG && intent.hasExtra("skimeTab")) intent.getIntExtra("skimeTab",0).coerceIn(0,2) else null
        val previewFrame=if(BuildConfig.DEBUG && intent.hasExtra("skimeFrame")) intent.getIntExtra("skimeFrame",2600).coerceIn(0,2600).toFloat() else null
        setContent { val dark=isSystemInDarkTheme(); MaterialTheme(colorScheme=if(dark) DarkColors else LightColors) { Root(lab,library,reduced,previewTab,previewFrame,experiencePrefs.getBoolean("launch_sound",false),{ experiencePrefs.edit().putBoolean("launch_sound",it).apply() },{ playLaunchSound() },{ stopLaunchSound() },{ intro -> WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightStatusBars=!intro && !dark; WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightNavigationBars=false }) { share(it) } } }
    }
    override fun onResume() { super.onResume(); lab.foreground=true; lab.refresh() }
    override fun onPause() { stopLaunchSound(); lab.foreground=false; lab.stop("Application inactive"); super.onPause() }
    override fun onDestroy() { stopLaunchSound(); lab.close(); super.onDestroy() }
    private fun playLaunchSound() {
        if(soundAttempted) return
        soundAttempted=true
        if(!experiencePrefs.getBoolean("launch_sound",false)) return
        val manager=getSystemService(android.media.AudioManager::class.java) ?: return
        val access=getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        if(manager.ringerMode!=android.media.AudioManager.RINGER_MODE_NORMAL || manager.isMusicActive || manager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)==0 || access?.isTouchExplorationEnabled==true) return
        try {
            val player=android.media.MediaPlayer()
            launchPlayer=player
            player.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
            assets.openFd("launch_signature.mp3").use { player.setDataSource(it.fileDescriptor,it.startOffset,it.length) }
            player.setVolume(.65f,.65f)
            player.setOnCompletionListener { if(launchPlayer===it) stopLaunchSound() }
            player.setOnErrorListener { p,_,_ -> if(launchPlayer===p) stopLaunchSound(); true }
            player.setOnPreparedListener { if(launchPlayer===it) it.start() }
            player.prepareAsync()
        } catch (_:Exception) { stopLaunchSound() }
    }
    private fun stopLaunchSound() { launchPlayer?.let { runCatching { it.release() } }; launchPlayer=null }
    private fun share(value:String) { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,value) },"Share observations")) }
}

@Composable private fun Root(lab:OpticalLab,library:StudioLibrary,reduced:Boolean,previewTab:Int?,previewFrame:Float?,soundEnabled:Boolean,onSoundChange:(Boolean)->Unit,startSound:()->Unit,stopSound:()->Unit,onIntroChange:(Boolean)->Unit,share:(String)->Unit) {
    var sound by remember { mutableStateOf(soundEnabled) }
    var intro by remember { mutableStateOf(!reduced && previewTab==null) }
    var tab by remember { mutableIntStateOf(previewTab ?: 0) }
    var checks by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(false) }
    var projectionLab by remember { mutableStateOf(false) }
    val context=androidx.compose.ui.platform.LocalContext.current
    val auditRoute=auditFixtureRoute(context)
    LaunchedEffect(auditRoute){if(auditRoute!=null)library.prepareAuditFixture(auditRoute)}
    SideEffect { onIntroChange(intro) }
    if(intro) {
        DisposableEffect(Unit) { if(previewFrame==null && previewTab==null) startSound(); onDispose { stopSound() } }
        PrismLaunch(previewFrame) { stopSound(); intro=false }
    } else {
        Scaffold(topBar={
            Surface(color=MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                    if(checks||notes||projectionLab)TextButton(onClick={lab.stop("Left device checks");checks=false;notes=false;projectionLab=false}){Text("Back")}
                    Text(if(tab==0)"Skime" else if(tab==1)"Library" else if(checks)"Device checks" else if(notes)"Observations" else if(projectionLab)"Projection Lab" else "Settings",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                }
            }
        },bottomBar={Column{
            if(lab.engaged)Button(onClick={lab.stop("Manual stop")},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error),modifier=Modifier.fillMaxWidth().padding(8.dp).heightIn(min=48.dp)){Text("STOP LIGHT")}
            val names=listOf("Projector","Library","Settings")
            val choose:(Int)->Unit={index->lab.stop("Left device checks");if(tab!=index)library.endPresentation();checks=false;notes=false;projectionLab=false;tab=index}
            if(LocalDensity.current.fontScale>=1.6f){
                var menu by remember{mutableStateOf(false)}
                Surface(color=MaterialTheme.colorScheme.surface){
                    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp,vertical=4.dp)){
                        TextButton(onClick={menu=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics{contentDescription="Navigation, current tab "+names[tab]}){
                            PrismNavIcon(tab);Spacer(Modifier.width(12.dp));Text(names[tab],Modifier.weight(1f));Text("⌃")
                        }
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){names.forEachIndexed{index,name->DropdownMenuItem(text={Text(name)},onClick={menu=false;choose(index)})}}
                    }
                }
            }else NavigationBar(containerColor=MaterialTheme.colorScheme.surface){
                names.forEachIndexed{index,name->
                    NavigationBarItem(selected=tab==index,onClick={choose(index)},icon={PrismNavIcon(index)},label={Text(name,maxLines=1)})
                }
            }
        }}){padding->
            key(tab,checks,notes,projectionLab){
                val pageScroll=rememberScrollState()
                LaunchedEffect(tab,library.pendingNext?.id){if(tab==0&&library.pendingNext!=null)pageScroll.scrollTo(0)}
                Column(Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(pageScroll).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    when(tab){
                        0 -> ProjectorScreen(library,reduced,lab.foreground)
                        1 -> StudioLibraryScreen(library,open={tab=0})
                        else -> {
                            if(checks)LabScreen(lab,reduced,1f)
                            else if(projectionLab)ProjectionLabScreen(lab,library)
                            else if(notes){
                                PrismPanel("OBSERVATIONS","Local observations"){Text("Notes from device checks, not calibrated measurements.")}
                                lab.records.forEachIndexed{index,record->PrismPanel("NOTE "+(lab.records.size-index),"Observation"){Text(record)}}
                                if(lab.records.isNotEmpty()){Button(onClick={share(lab.records.joinToString("\n\n"))}){Text("Share observations")};OutlinedButton(onClick={lab.clear()}){Text("Delete all observations")}}
                            }else{
                                PrismPanel("PLAYBACK","Playback preferences"){GlobalPlaybackSettings(library)}
                                PrismPanel("OUTPUT","Device capability"){
                                    Text("On-device media preview is available. Physical image projection is not established on this phone.")
                                    var advanced by remember{mutableStateOf(false)}
                                    TextButton(onClick={advanced=!advanced}){Text(if(advanced)"Hide advanced diagnostics" else "Advanced diagnostics")}
                                    if(advanced){Button(onClick={projectionLab=true}){Text("Projection Lab")};OutlinedButton(onClick={checks=true}){Text("Device checks")};OutlinedButton(onClick={notes=true}){Text("Device observations")}}
                                }
                                PrismPanel("PROJECTOR MODE","Presenting full screen"){
                                    Row(verticalAlignment=Alignment.CenterVertically){Text("Projector mode",Modifier.weight(1f));Switch(checked=library.projectorMode,onCheckedChange={library.updateProjectorMode(it)})}
                                    Text("Full screen presentation uses maximum brightness, keeps the screen awake and hides system bars. Brightness and bars are restored when you finish.")
                                }
                                PrismPanel("EXPERIENCE","Launch sound"){Row(verticalAlignment=Alignment.CenterVertically){Text("Signature launch sound",Modifier.weight(1f));Switch(checked=sound,onCheckedChange={sound=it;onSoundChange(it)})};Text("Optional stereo sound on next launch. Respects silent mode and reduced motion.")}
                                PrismPanel("LOCAL BY DESIGN","Privacy"){Text("Media is stored locally. YouTube opens in an external player only when requested. No account required.")}
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun LabScreen(lab:OpticalLab,reduced:Boolean,entry:Float) {
    var note by remember { mutableStateOf("") }
    Text("Device checks do not project media.")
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
    PrismPanel("03 / OBSERVATION","Observations") {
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
