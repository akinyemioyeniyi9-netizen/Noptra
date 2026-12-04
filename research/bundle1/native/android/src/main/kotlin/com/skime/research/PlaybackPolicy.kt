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
internal data class PlaybackPreferences(val automatic:Boolean=false,val duration:Double=10.0,val repeatMode:String="Off",val shuffle:Boolean=false,val transition:String="Crossfade",val speed:Float=1f,val visual:Int=0,val rotateVisuals:Boolean=false,val visualIntensity:Float=.6f,val palette:Int=0,val autoHide:Boolean=true)
