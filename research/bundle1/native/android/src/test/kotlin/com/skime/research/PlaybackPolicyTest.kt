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
 @Test fun durationAndFormats(){
  assertEquals(1.0,PlaybackPolicy.duration(0.0),0.0)
  assertEquals(3600.0,PlaybackPolicy.duration(5000.0),0.0)
  assertEquals(12,PlaybackPolicy.visualNames.size)
  assertTrue(PlaybackPolicy.audioExtensions.containsAll(listOf("mp3","wav","aac","m4a","flac","ogg","aiff")))
 }
}
