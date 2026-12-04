package com.optovox.research

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.*
import org.json.JSONArray

class OpticalLab(context:Context) {
    private val manager=context.getSystemService(CameraManager::class.java)
    private val power=context.getSystemService(PowerManager::class.java)
    private val prefs=context.getSharedPreferences("optovox_observations",Context.MODE_PRIVATE)
    private val handler=Handler(Looper.getMainLooper())
    private var cameraId:String?=null
    private var actualMax=0
    private var deadline=0L
    private var cooldownUntil=0L
    private var lastSetting="No activation recorded"
    var foreground=false
    var ack by mutableStateOf(false)
    var engaged by mutableStateOf(false); private set
    var available by mutableStateOf(false); private set
    var cooling by mutableStateOf(false); private set
    var maxLevel by mutableIntStateOf(1); private set
    var level by mutableIntStateOf(1)
    var distance by mutableIntStateOf(20)
    var status by mutableStateOf("OFF · no command issued"); private set
    var capability by mutableStateOf("Checking documented capabilities"); private set
    var records by mutableStateOf(load()); private set
    private fun thermalSafe()=Build.VERSION.SDK_INT>=29 && power?.currentThermalStatus==PowerManager.THERMAL_STATUS_NONE
    val canStart get()=foreground && ack && available && !engaged && !cooling && thermalSafe()
    private val watchdog=object:Runnable { override fun run() {
        val now=SystemClock.elapsedRealtime()
        if(cooling && now>=cooldownUntil) cooling=false
        if(engaged && (now>=deadline || !foreground || !thermalSafe())) stop("Safety shutdown")
        handler.postDelayed(this,250)
    }}
    init { handler.post(watchdog) }
    fun refresh() {
        if(engaged)return
        try {
            val m=manager ?: error("Camera service unavailable")
            cameraId=m.cameraIdList.firstOrNull { id ->
                val c=m.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.LENS_FACING)==CameraCharacteristics.LENS_FACING_BACK && c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)==true
            }
            actualMax=if(Build.VERSION.SDK_INT>=33 && cameraId!=null) m.getCameraCharacteristics(cameraId!!).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)?:0 else 0
            maxLevel=(actualMax/2).coerceAtLeast(1)
            level=level.coerceIn(1,maxLevel)
            available=actualMax>=2 && cameraId!=null && Build.VERSION.SDK_INT>=33 && power!=null
            capability="Android ${Build.VERSION.RELEASE} · rear torch strength maximum: $actualMax\nBounded experiment: ${if(available) "supported" else "unavailable"}\nSpatial controls: not established"
        } catch(e:Exception) { available=false;capability="Capability query unavailable: ${e.javaClass.simpleName}" }
    }
    fun start() {
        val id=cameraId ?: return
        if(!canStart || Build.VERSION.SDK_INT<33 || level !in 1..maxLevel)return
        engaged=true; deadline=SystemClock.elapsedRealtime()+15000
        try {
            manager!!.turnOnTorchWithStrengthLevel(id,level)
            lastSetting="Requested level $level of $actualMax at $distance cm"
            status="ON command accepted · strength $level"
        } catch(e:Exception) { stop("Start failed") }
    }
    fun stop(reason:String) {
        if(!engaged)return
        try {
            manager!!.setTorchMode(cameraId!!,false)
            engaged=false;ack=false;cooling=true;cooldownUntil=SystemClock.elapsedRealtime()+30000
            status="OFF command issued · $reason"
        } catch(e:Exception) { ack=false; status="STOP failed — use system flashlight control; stop experiment" }
    }
    fun close(){foreground=false;stop("Activity destroyed");handler.removeCallbacks(watchdog)}
    private fun load():List<String> = try { val a=JSONArray(prefs.getString("records","[]")); List(a.length().coerceAtMost(100)){a.getString(it)} } catch(e:Exception){emptyList()}
    fun save(note:String) {
        if(engaged || note.isBlank())return
        val row="USER_SUPPLIED_UNVERIFIED · ${java.time.Instant.now()}\nDistance $distance cm · $lastSetting\n${note.take(500)}"
        records=(listOf(row)+records).take(100)
        prefs.edit().putString("records",JSONArray(records).toString()).apply()
    }
    fun clear(){records=emptyList();prefs.edit().remove("records").apply()}
}
