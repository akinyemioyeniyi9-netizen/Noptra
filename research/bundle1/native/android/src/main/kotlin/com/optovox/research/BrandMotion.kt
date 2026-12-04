package com.optovox.research
object PrismMotion {
    const val DURATION=2600
    fun phase(t:Float,start:Float,span:Float):Float {
        if(!t.isFinite() || span<=0f) return 0f
        val x=((t-start)/span).coerceIn(0f,1f)
        return 1f-(1f-x)*(1f-x)*(1f-x)
    }
    fun blade(t:Float,i:Int)=phase(t,220f+i*110f,950f)
    fun core(t:Float)=phase(t,1250f,500f)
    fun word(t:Float)=phase(t,1650f,650f)
}
