package com.skime.research

import java.net.URI
import kotlin.math.atan
import kotlin.math.sqrt

internal object ProjectorGeometry {
    val widthCM=14.0*2.54*16/sqrt(337.0)
    val heightCM=14.0*2.54*9/sqrt(337.0)
    fun horizontalFov(distance:Double)=2*atan(widthCM/(2*distance.coerceIn(20.0,50.0)))*180/Math.PI
}
internal object VideoLinks {
    fun canonical(input:String):String? = runCatching {
        val u=URI(input.trim())
        if(!u.scheme.equals("https",true)||u.userInfo!=null||u.port!=-1)return null
        val host=u.host?.lowercase() ?: return null
        val parts=u.path.orEmpty().split('/').filter{it.isNotEmpty()}
        val id=when {
            host=="youtu.be" && parts.size==1 -> parts[0]
            host in setOf("youtube.com","www.youtube.com","m.youtube.com") && u.path=="/watch" -> u.rawQuery.orEmpty().split('&').firstOrNull{it.startsWith("v=")}?.substring(2)
            host in setOf("youtube.com","www.youtube.com","m.youtube.com") && parts.size==2 && parts[0] in setOf("shorts","live") -> parts[1]
            else -> null
        }
        if(id==null || !Regex("[A-Za-z0-9_-]{11}").matches(id))null else "https://www.youtube.com/watch?v="+id
    }.getOrNull()
}
