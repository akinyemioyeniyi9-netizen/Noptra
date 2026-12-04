package com.optovox.research
import org.junit.Assert.*
import org.junit.Test
class PrismMotionTest {
 @Test fun timeline() {
   assertEquals(0f,PrismMotion.blade(0f,0),0f)
   assertTrue(PrismMotion.blade(800f,0)>PrismMotion.blade(800f,5))
   assertEquals(0f,PrismMotion.core(1000f),0f)
   assertEquals(0f,PrismMotion.word(1500f),0f)
   for(i in 0..5)assertEquals(1f,PrismMotion.blade(2600f,i),0f)
   assertEquals(1f,PrismMotion.word(2600f),0f)
   assertEquals(0f,PrismMotion.phase(Float.NaN,0f,1f),0f)
 }
}
