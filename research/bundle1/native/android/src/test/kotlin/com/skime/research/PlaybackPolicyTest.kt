package com.skime.research
import org.junit.Test
import org.junit.Assert.*
class PlaybackPolicyTest {
 @Test fun orderAndRepeat(){
  assertEquals(1,PlaybackPolicy.nextIndex(3,0,1,"Off",false))
  assertNull(PlaybackPolicy.nextIndex(3,2,1,"Off",true))
  assertEquals(0,PlaybackPolicy.nextIndex(3,2,1,"All",true))
  assertEquals(1,PlaybackPolicy.nextIndex(3,1,1,"One",true))
  assertEquals(0,PlaybackPolicy.nextIndex(3,1,-1,"One",false))
  assertFalse(PlaybackPreferences().automatic)
 }
 @Test fun groupedImportOrder(){
  fun group(kind:String,ext:String)=PlaybackPolicy.queueGroup(kind,ext)
  assertEquals(group("PHOTO","jpg"),group("PHOTO","png"))
  assertEquals(group("AUDIO","mp3"),group("AUDIO","wav"))
  assertEquals(group("VIDEO","mp4"),group("VIDEO","mov"))
  assertEquals(group("DOCUMENT","PDF"),group("document","pdf"))
  assertNotEquals(group("DOCUMENT","doc"),group("DOCUMENT","docx"))
  assertNotEquals(group("DOCUMENT","ppt"),group("DOCUMENT","pptx"))
  val inputs=listOf("photo" to "jpg","audio" to "mp3","document" to "PDF","video" to "mp4","photo" to "png","document" to "docx","audio" to "wav","document" to "pdf","video" to "mov","document" to "pptx","document" to "DOCX","youtube" to "","document" to "pptx")
  val groups=mutableListOf<String>();val ids=mutableListOf<Int>()
  inputs.forEachIndexed{id,(kind,ext)->
    val key=group(kind,ext);val index=PlaybackPolicy.insertionIndex(groups,key)
    groups.add(index,key);ids.add(index,id)
  }
  assertEquals(listOf(0,4,1,6,2,7,3,8,5,10,9,12,11),ids)
  assertEquals(0,PlaybackPolicy.insertionIndex(emptyList(),"photo"))
  assertEquals(3,PlaybackPolicy.insertionIndex(listOf("photo","audio","photo","video"),"photo"))
  assertEquals(2,PlaybackPolicy.insertionIndex(listOf("photo","audio"),"document:pdf"))
 }
 @Test fun confirmedPresentationTarget(){
  val ordered=listOf("photo","audio","pdf","video")
  assertEquals(3,PlaybackPolicy.presentationStart(ordered,"video","photo"))
  assertEquals(0,PlaybackPolicy.presentationStart(ordered,null,"photo"))
  assertEquals(1,PlaybackPolicy.presentationStart(ordered,"removed","audio"))
  assertEquals(0,PlaybackPolicy.presentationStart(ordered,null,null))
  assertEquals(0,PlaybackPolicy.presentationStart(listOf("audio","photo"),null,null))
  assertNull(PlaybackPolicy.presentationStart(emptyList<String>(),"removed",null))
 }
 @Test fun previewGate(){
  val ordered=listOf("photo","audio","pdf","video")
  assertFalse(PlaybackPolicy.canPresent("video",ordered,setOf("photo")))
  assertTrue(PlaybackPolicy.canPresent("video",ordered,setOf("photo","video")))
  assertFalse(PlaybackPolicy.canPresent("removed",ordered,setOf("removed")))
  assertFalse(PlaybackPolicy.canPresent("video",ordered,emptySet()))
 }
 @Test fun continuousWithinGroup(){
  val mixed=listOf("photo","audio","photo","document:pdf","audio","document:docx","document:pdf","photo")
  assertEquals(2,PlaybackPolicy.groupNext(mixed,0,"Off",false))
  assertEquals(7,PlaybackPolicy.groupNext(mixed,2,"Off",false))
  assertNull(PlaybackPolicy.groupNext(mixed,7,"Off",false))
  assertEquals(0,PlaybackPolicy.groupNext(mixed,7,"All",false))
  assertEquals(6,PlaybackPolicy.groupNext(mixed,3,"Off",false))
  assertNull(PlaybackPolicy.groupNext(mixed,5,"Off",false))
  assertEquals(4,PlaybackPolicy.groupNext(mixed,4,"One",true))
  assertEquals(2,PlaybackPolicy.groupNext(mixed,0,"Off",true,setOf(0,7)))
  assertNull(PlaybackPolicy.groupNext(mixed,2,"Off",true,setOf(0,2,7)))
  assertTrue(PlaybackPolicy.groupNext(mixed,2,"All",true,setOf(0,2,7)) in listOf(0,7))
 }
 @Test fun motionAndTimer(){
  for(style in listOf("None","Crossfade","Slide","Dissolve","Zoom","3D","invalid")){
   for(progress in listOf(0f,.25f,.5f,1f,-1f,2f,Float.NaN)){
    val f=PresentationMotion.frame(style,progress,false)
    assertTrue(f.opacity in 0f..1f && f.scale in .90f..1f)
    assertEquals(MotionFrame(1f,0f,1f,0f),PresentationMotion.frame(style,progress,true))
   }
  }
  assertEquals(0,PresentationMotion.sleepSeconds(-1))
  assertEquals(900,PresentationMotion.sleepSeconds(15))
  assertEquals(10800,PresentationMotion.sleepSeconds(999))
 }
 @Test fun sampledAudioMotion(){
  val motion=ReactiveAudioMotion()
  motion.ingest(1f,.8f,.6f,.7f)
  repeat(8){motion.tick(.067f)}
  assertTrue(motion.energy>0f&&motion.lift>0f&&motion.spark>0f&&motion.angle>0f&&motion.pulse>0f)
  motion.ingest(Float.NaN,-4f,Float.POSITIVE_INFINITY,0f)
  repeat(100){motion.tick(.067f)}
  assertTrue(motion.energy<.001f&&motion.spark<.001f&&motion.pulse<.001f)
 }
 @Test fun equalizerAndCompositing(){
  assertEquals(listOf(6f,-12f,0f),AudioEqualizerPolicy.gains(listOf(9f,-18f,Float.NaN,1f)))
  assertEquals(listOf(0f,0f,0f),AudioEqualizerPolicy.gains(emptyList()))
  assertEquals(-9f,AudioEqualizerPolicy.headroom(listOf(6f,-4f,3f)),.001f)
  assertEquals(0f,AudioEqualizerPolicy.headroom(listOf(-2f,-4f,-6f)),.001f)
  assertEquals(listOf(0f,0f,0f),PlaybackPreferences().equalizer)
  assertEquals(324,(0 until 324).map{PresentationMotion.dissolveThreshold(it)}.toSet().size)
  assertEquals(1f,PresentationMotion.outgoingOpacity("Crossfade",.5f,false),.001f)
  assertEquals(1f,PresentationMotion.outgoingOpacity("Dissolve",.5f,false),.001f)
  assertEquals(0f,PresentationMotion.outgoingOpacity("Crossfade",1f,false),.001f)
  assertEquals(0f,PresentationMotion.outgoingOpacity("Crossfade",.5f,true),.001f)
  assertEquals(0f,PresentationMotion.outgoingOpacity("Slide",.5f,false),.001f)
 }
 @Test fun durationAndFormats(){
  assertEquals(1.0,PlaybackPolicy.duration(0.0),0.0)
  assertEquals(3600.0,PlaybackPolicy.duration(5000.0),0.0)
  assertEquals(12,PlaybackPolicy.visualNames.size)
  assertTrue(PlaybackPolicy.audioExtensions.containsAll(listOf("mp3","wav","aac","m4a","flac","ogg","aiff")))
 }
}
