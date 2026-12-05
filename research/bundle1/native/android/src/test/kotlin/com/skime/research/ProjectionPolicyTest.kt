package com.skime.research
import org.junit.Test
import org.junit.Assert.*
class ProjectionPolicyTest {
    @Test fun geometry() {
        assertEquals(30.99,ProjectorGeometry.widthCM,0.05)
        assertEquals(17.43,ProjectorGeometry.heightCM,0.05)
        assertTrue(ProjectorGeometry.horizontalFov(20.0)>ProjectorGeometry.horizontalFov(50.0))
    }
    @Test fun projectionModes() {
        val lens=ProjectionSettings().withMode(ProjectionMode.LENS)
        assertTrue(lens.mirror&&lens.flip&&lens.dark)
        assertEquals(-1f,lens.scaleX,0f);assertEquals(-1f,lens.scaleY,0f)
        assertFalse(ProjectionSettings().withMode(ProjectionMode.WALL).mirror)
        assertEquals(ProjectionSettings(),lens.withMode(ProjectionMode.SCREEN))
        assertEquals(30,ProjectionSettings(keystoneH=99).normalized().keystoneH)
        assertEquals(0,ProjectionSettings(margin=-5).normalized().margin)
        assertEquals(lens,ProjectionSettings.decode(lens.encode()))
        assertEquals(ProjectionSettings(),ProjectionSettings.decode("garbage"))
        assertEquals(ProjectionSettings(),ProjectionSettings.decode(null))
    }
    @Test fun elapsedFormat() {
        assertEquals("00:00",formatElapsed(-5))
        assertEquals("01:05",formatElapsed(65_000))
        assertEquals("1:00:00",formatElapsed(3_600_000))
    }
    @Test fun safeVideoLinks() {
        val expected="https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        for(input in listOf(expected,"https://youtu.be/dQw4w9WgXcQ?si=abc","https://www.youtube.com/shorts/dQw4w9WgXcQ"))assertEquals(expected,VideoLinks.canonical(input))
        for(input in listOf("http://youtu.be/dQw4w9WgXcQ","https://youtube.com.evil.test/watch?v=dQw4w9WgXcQ","https://user@youtube.com/watch?v=dQw4w9WgXcQ","https://youtu.be/abc","https://www.youtube.com:444/watch?v=dQw4w9WgXcQ"))assertNull(VideoLinks.canonical(input))
    }
}
