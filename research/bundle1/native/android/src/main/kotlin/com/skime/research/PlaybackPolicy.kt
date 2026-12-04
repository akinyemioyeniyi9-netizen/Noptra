package com.skime.research
internal object PlaybackPolicy {
    val audioExtensions=setOf("mp3","wav","wave","aac","m4a","flac","ogg","oga","aiff","aif","opus","caf")
    val visualNames=listOf("Liquid Prism","Aurora","Nebula","Pulse","Particle Flow","Crystal","Wavefield","Solar","Kaleidoscope","Abyss","Silk","Infinity")
    // Exact document extensions form separate groups, media uses the broad category.
    fun queueGroup(kind:String,fileExtension:String):String {
        val category=kind.lowercase(java.util.Locale.ROOT)
        return if(category=="document")"document:"+fileExtension.lowercase(java.util.Locale.ROOT) else category
    }
    // Existing manual order is not reset by imports or app restarts.
    fun insertionIndex(groups:List<String>,incoming:String):Int {
        val last=groups.lastIndexOf(incoming)
        return if(last<0)groups.size else last+1
    }
    fun <ID> canPresent(id:ID,queued:List<ID>,previewed:Set<ID>)=id in queued && id in previewed
    fun <ID> presentationStart(ids:List<ID>,confirmed:ID?,cursor:ID?):Int? {
        val next=confirmed?.let{ids.indexOf(it)} ?: -1
        if(next>=0)return next
        val current=cursor?.let{ids.indexOf(it)} ?: -1
        return if(current>=0)current else if(ids.isEmpty())null else 0
    }
    fun groupNext(groups:List<String>,current:Int,repeatMode:String,shuffle:Boolean,visited:Set<Int> = emptySet()):Int? {
        if(current !in groups.indices)return null
        if(repeatMode=="One")return current
        val matching=groups.indices.filter{groups[it]==groups[current]}
        val remaining=matching.filter{it>current}
        if(shuffle){
            val unplayed=matching.filter{it!=current&&it !in visited}
            return unplayed.randomOrNull() ?: if(repeatMode=="All")(matching.filter{it!=current}.randomOrNull() ?: current) else null
        }
        return remaining.firstOrNull() ?: if(repeatMode=="All")matching.firstOrNull() else null
    }
    fun nextIndex(count:Int,current:Int,direction:Int,repeatMode:String,automatic:Boolean):Int? {
        if(count<=0||current !in 0 until count)return null
        if(automatic&&repeatMode=="One")return current
        val next=current+if(direction<0)-1 else 1
        return if(next in 0 until count)next else if(repeatMode=="All")(next+count)%count else null
    }
    fun duration(value:Double)=if(value.isFinite())value.coerceIn(1.0,3600.0)else 10.0
}
internal data class PlaybackPreferences(val automatic:Boolean=false,val duration:Double=10.0,val repeatMode:String="Off",val shuffle:Boolean=false,val transition:String="Crossfade",val speed:Float=1f,val visual:Int=0,val rotateVisuals:Boolean=false,val visualIntensity:Float=.6f,val palette:Int=0,val autoHide:Boolean=true,val equalizer:List<Float> = listOf(0f,0f,0f))

internal data class MotionFrame(val opacity:Float,val offset:Float,val scale:Float,val rotation:Float)
internal object PresentationMotion {
    fun frame(style:String,progress:Float,reduced:Boolean):MotionFrame {
        val p=if(reduced||!progress.isFinite())1f else progress.coerceIn(0f,1f)
        val q=1-p
        return when(style){
            "Crossfade"->MotionFrame(p,0f,1f,0f)
            "Dissolve"->MotionFrame(p*p*(3-2*p),0f,1f,0f)
            "Slide"->MotionFrame(p,32*q,1f,0f)
            "Zoom"->MotionFrame(p,0f,.90f+.10f*p,0f)
            "3D"->MotionFrame(p,0f,.96f+.04f*p,18*q)
            else->MotionFrame(1f,0f,1f,0f)
        }
    }
    fun sleepSeconds(minutes:Int)=minutes.coerceIn(0,180)*60
    fun dissolveThreshold(index:Int)=((index%324)*137+53)%324/324f
    fun outgoingOpacity(style:String,progress:Float,reduced:Boolean):Float{
        if(reduced||!progress.isFinite()||progress>=1f)return 0f
        return if(style=="Crossfade"||style=="Dissolve")1f else 0f
    }
}

internal object AudioEqualizerPolicy{
    val labels=listOf("Bass","Mid","Treble")
    fun gains(values:List<Float>)=(0..2).map{index->values.getOrNull(index)?.takeIf{it.isFinite()}?.coerceIn(-12f,6f) ?: 0f}
    fun headroom(values:List<Float>)=-gains(values).map{it.coerceAtLeast(0f)}.sum()
}

// Smoothed sample-envelope motion; bass rise estimates an onset, not an exact tempo.
internal class ReactiveAudioMotion{
    var bass=0f;private set
    var mid=0f;private set
    var high=0f;private set
    var amplitude=0f;private set
    var pulse=0f;private set
    var angle=0f;private set
    private var targets=listOf(0f,0f,0f,0f)
    private var onset=0f
    private fun bounded(value:Float)=if(value.isFinite())value.coerceIn(0f,1f) else 0f
    fun ingest(bass:Float,mid:Float,high:Float,amplitude:Float){
        val b=bounded(bass)
        onset=maxOf(onset,bounded((b-targets[0]-.06f)*4f))
        targets=listOf(b,bounded(mid),bounded(high),bounded(amplitude))
    }
    fun tick(seconds:Float){
        val dt=if(seconds.isFinite())seconds.coerceIn(0f,.15f)else 0f
        val factor=1f-kotlin.math.exp(-dt*4f)
        bass+=(targets[0]-bass)*factor;mid+=(targets[1]-mid)*factor
        high+=(targets[2]-high)*factor;amplitude+=(targets[3]-amplitude)*factor
        onset*=kotlin.math.exp(-dt*3.4f)
        pulse+=(onset-pulse)*factor
        angle=(angle+dt*(.12f+.30f*mid))%(2f*kotlin.math.PI.toFloat())
    }
    val energy get()=bounded(.35f*amplitude+.45f*bass+.20f*pulse)
    val lift get()=bounded(mid)
    val spark get()=bounded(.65f*high+.35f*pulse)
}
