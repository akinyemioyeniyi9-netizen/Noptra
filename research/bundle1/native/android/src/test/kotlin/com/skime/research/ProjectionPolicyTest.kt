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
        assertEquals(ProjectionSettings(mode=ProjectionMode.WALL,margin=8),ProjectionSettings.decode("WALL|false|false|0|0|8"))
        assertEquals(40,ProjectionSettings(contrast=99).normalized().contrast)
        assertEquals(-20,ProjectionSettings(brightness=-99).normalized().brightness)
        assertTrue(lens.contrast>0&&lens.brightness>0)
        assertEquals(0,ProjectionSettings().contrast)
        val identity=PictureMatrix.values(0,0)
        assertEquals(1f,identity[0],0.0001f);assertEquals(0f,identity[4],0.0001f);assertEquals(1f,identity[18],0.0001f)
        assertEquals(100,ProjectionSettings(sharpen=999).normalized().sharpen)
        assertEquals(30,ProjectionSettings.decode(ProjectionSettings().withMode(ProjectionMode.WALL).encode()).sharpen)
        val flat=IntArray(25){0xFF808080.toInt()}
        assertEquals(flat.toList(),Sharpen.apply(flat,5,5,80).toList())
        val edge=IntArray(25){if(it%5<2)0xFF404040.toInt() else 0xFFC0C0C0.toInt()}
        val sharp=Sharpen.apply(edge,5,5,100)
        assertTrue((sharp[12] and 255)>(edge[12] and 255)||(sharp[11] and 255)<(edge[11] and 255))
        assertEquals(edge.toList(),Sharpen.apply(edge,5,5,0).toList())
        assertEquals(30,ProjectionSettings(lensWarp=99).normalized().lensWarp)
        assertEquals(-30,ProjectionSettings.decode(ProjectionSettings(lensWarp=-30).encode()).lensWarp)
        assertEquals(Pair(0.5f,-0.25f),LensWarp.source(0.5f,-0.25f,0).let{Pair(it.first,it.second)})
        assertTrue(LensWarp.source(0.8f,0f,30).first>0.8f&&LensWarp.source(0.8f,0f,-30).first<0.8f)
        assertTrue(LensWarp.displayed(0.8f,0f,30).first<0.8f)
        val grid=IntArray(16){it+1}
        assertEquals(grid.toList(),LensWarp.apply(grid,4,4,0).toList())
        assertEquals(16,LensWarp.apply(grid,4,4,20).size)
        assertEquals(100,ProjectionSettings().evenness)
        assertEquals(20,ProjectionSettings(evenness=1).normalized().evenness)
        assertEquals(60,ProjectionSettings.decode(ProjectionSettings(evenness=60).encode()).evenness)
        assertEquals(1f,Evenness.gain(1f,100),0.0001f)
        assertEquals(0.6f,Evenness.gain(0f,60),0.0001f)
        assertTrue(Evenness.gain(0f,60)<=Evenness.gain(1f,60))
        val flatPixels=IntArray(16){0xFFC0C0C0.toInt()}
        assertEquals(flatPixels.toList(),Evenness.apply(flatPixels,4,4,100).toList())
        assertTrue((Evenness.apply(flatPixels,4,4,50)[0] and 255)<=(flatPixels[0] and 255))
        val wall=ProjectionSettings().withMode(ProjectionMode.WALL)
        assertTrue(WallCalibration.next(wall,20.0).contrast>wall.contrast)
        assertTrue(WallCalibration.next(wall,90.0).brightness<wall.brightness)
        assertEquals(wall,WallCalibration.next(wall,50.0))
        assertEquals(wall,WallCalibration.next(wall,null))
        assertEquals(wall,WallCalibration.next(wall,Double.NaN))
        assertEquals(40,ProjectionSettings(contrast=40).let{WallCalibration.next(it,10.0)}.contrast)
        assertEquals(1.25f,PictureMatrix.values(25,0)[6],0.0001f)
        assertEquals(ProjectionSettings(),ProjectionSettings.decode("garbage"))
        assertEquals(ProjectionSettings(),ProjectionSettings.decode(null))
    }
    @Test fun stageRules() {
        assertEquals(Pair(0.5f,0.5f),StagePolicy.normalize(50f,25f,100f,50f))
        assertEquals(Pair(0f,1f),StagePolicy.normalize(-10f,900f,100f,50f))
        assertNull(StagePolicy.normalize(1f,1f,0f,50f))
        assertNull(StagePolicy.normalize(Float.NaN,1f,10f,10f))
        assertTrue(StagePolicy.showsContent(true,true))
        assertFalse(StagePolicy.showsContent(false,true));assertFalse(StagePolicy.showsContent(true,false))
        assertEquals(0,StagePolicy.page(0,-1,5));assertEquals(4,StagePolicy.page(4,1,5));assertEquals(3,StagePolicy.page(2,1,5));assertEquals(0,StagePolicy.page(3,1,0))
    }
    @Test fun projectionLabRules() {
        assertTrue(ProjectionLabPolicy.rateAllowed(10));assertFalse(ProjectionLabPolicy.rateAllowed(40))
        assertEquals(1.0,ProjectionLabPolicy.throwRatio(31.0)!!,0.01);assertNull(ProjectionLabPolicy.throwRatio(0.0))
        assertEquals(40.0,ProjectionLabPolicy.distanceCM(2.5)!!,1e-9);assertNull(ProjectionLabPolicy.distanceCM(0.0))
        assertEquals(0.0,ProjectionLabPolicy.angleDegrees(1.0)!!,1e-6);assertEquals(90.0,ProjectionLabPolicy.angleDegrees(0.0)!!,1e-6)
        assertEquals(0.0,ProjectionLabPolicy.elevationDegrees(0.0,9.8)!!,1e-6);assertEquals(-90.0,ProjectionLabPolicy.elevationDegrees(9.8,9.8)!!,1e-6)
        assertEquals(100.0,ProjectionLabPolicy.brightness(intArrayOf(255,255))!!,1e-9);assertNull(ProjectionLabPolicy.brightness(IntArray(0)))
        assertEquals(0.0,ProjectionLabPolicy.sharpness(intArrayOf(0,0,0,0),2,2)!!,1e-9);assertTrue(ProjectionLabPolicy.sharpness(intArrayOf(0,255,255,0),2,2)!!>90)
        assertEquals(3,ProjectionLabPolicy.flashes(listOf(0.0,0.0,50.0,50.0,0.0,0.0,50.0,0.0,50.0,0.0)));assertEquals(0,ProjectionLabPolicy.flashes(listOf(10.0,10.5,10.0)))
        assertEquals(5.0,ProjectionLabPolicy.observedRate(10,2.0),1e-9)
    }
    @Test fun glowRules() {
        assertEquals(Pair(5,3),GlowPolicy.zones(2.0));assertEquals(1,GlowPolicy.zones(10.0).first);assertTrue(GlowPolicy.zones(0.0).first>=1)
        assertTrue(GlowPolicy.zones(1.0).first>GlowPolicy.zones(3.0).first)
        val arrow=GlowPolicy.cells(GlowPolicy.pictures[0].rows,10,5)
        assertEquals(50,arrow.size);assertEquals(1.0,arrow[22],0.0);assertEquals(0.0,arrow[0],0.0);assertTrue(GlowPolicy.cells(listOf("#."),0,1).isEmpty())
        assertEquals(listOf(1.0),GlowPolicy.cells(listOf("##","##"),1,1))
        val sharp=List(4){r->DoubleArray(4){if(it==r)40.0 else 0.0}}
        assertTrue(GlowPolicy.separation(sharp)!!>0.9)
        val blob=List(4){DoubleArray(4){10.0}}
        assertTrue(GlowPolicy.separation(blob)!!<0.05);assertNull(GlowPolicy.separation(List(4){r->DoubleArray(4){if(r==0&&it==0)0.1 else 0.0}}))
        assertEquals("Zones resolved",GlowPolicy.verdict(0.8));assertEquals("Blurry but distinguishable",GlowPolicy.verdict(0.4));assertEquals("One blob",GlowPolicy.verdict(0.1))
        val identity=List(4){r->DoubleArray(4){if(it==r)50.0 else 0.0}}
        assertEquals(4,GlowPolicy.effectiveRank(identity));assertEquals(1,GlowPolicy.effectiveRank(blob));assertEquals(0,GlowPolicy.effectiveRank(List(2){DoubleArray(2)}))
        val sv=GlowPolicy.singularValues(listOf(doubleArrayOf(3.0,0.0),doubleArrayOf(0.0,1.0)))
        assertEquals(3.0,sv[0],1e-9);assertEquals(1.0,sv[1],1e-9)
        assertArrayEquals(doubleArrayOf(1.0,3.0,5.0,7.0),GlowPolicy.regionMeans(doubleArrayOf(1.0,1.0,3.0,3.0,1.0,1.0,3.0,3.0,5.0,5.0,7.0,7.0,5.0,5.0,7.0,7.0),4,4)!!,1e-9)
        val flat=DoubleArray(64)
        val lit=DoubleArray(64){val x=it%8;val y=it/8;val rho=kotlin.math.max(kotlin.math.abs(x-3.5),kotlin.math.abs(y-3.5))/3.5;200*(1-0.4*rho*rho)}
        val ratio=GlowPolicy.edgeRatio(lit,flat,8,8)!!
        assertTrue(ratio>0.55&&ratio<0.8);assertNull(GlowPolicy.edgeRatio(flat,flat,8,8))
        assertEquals(1.0,GlowPolicy.evenGain(1.0,0.6),1e-9);assertEquals(0.6,GlowPolicy.evenGain(0.0,0.6),1e-9);assertEquals(1.0,GlowPolicy.evenGain(0.5,Double.NaN),0.0)
        val kept=GlowPolicy.lightKept(0.6)
        assertTrue(kept>0.6&&kept<1.0);assertEquals(1.0,GlowPolicy.lightKept(1.0),0.0)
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
