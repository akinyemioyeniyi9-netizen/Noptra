package com.optovox.research
object LabPolicy {
    const val DURATION_MS=15000L
    const val COOLDOWN_MS=30000L
    fun maxLevel(hardwareMax:Int)=(hardwareMax/2).coerceAtLeast(1)
    fun levelAllowed(level:Int,hardwareMax:Int)=hardwareMax>=2 && level in 1..maxLevel(hardwareMax)
    fun expired(now:Long,deadline:Long)=now>=deadline
}
