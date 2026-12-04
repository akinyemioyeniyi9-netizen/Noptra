package com.skime.research
import org.junit.Test
import org.junit.Assert.*
class ProjectionPolicyTest {
    @Test fun geometry() {
        assertEquals(30.99,ProjectorGeometry.widthCM,0.05)
        assertEquals(17.43,ProjectorGeometry.heightCM,0.05)
        assertTrue(ProjectorGeometry.horizontalFov(20.0)>ProjectorGeometry.horizontalFov(50.0))
    }
    @Test fun safeVideoLinks() {
        val expected="https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        for(input in listOf(expected,"https://youtu.be/dQw4w9WgXcQ?si=abc","https://www.youtube.com/shorts/dQw4w9WgXcQ"))assertEquals(expected,VideoLinks.canonical(input))
        for(input in listOf("http://youtu.be/dQw4w9WgXcQ","https://youtube.com.evil.test/watch?v=dQw4w9WgXcQ","https://user@youtube.com/watch?v=dQw4w9WgXcQ","https://youtu.be/abc","https://www.youtube.com:444/watch?v=dQw4w9WgXcQ"))assertNull(VideoLinks.canonical(input))
    }
}
