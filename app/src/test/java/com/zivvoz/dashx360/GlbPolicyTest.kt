package com.zivvoz.dashx360

import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GlbPolicyTest {
    private fun glb(version:Int=2,magic:Int=0x46546c67,total:Int=24,chunk:Int=4):ByteArray =
        ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(magic).putInt(version).putInt(total).putInt(chunk).putInt(0x4e4f534a)
            .put(byteArrayOf(123,125,32,32)).array()
    @Test fun acceptsHeader(){assertEquals(4,GlbPolicy.validateHeader(glb()))}
    @Test fun rejectsZip(){val error=runCatching{GlbPolicy.validateHeader(glb(magic=0x04034b50))}.exceptionOrNull();assertTrue(error is IllegalArgumentException);assertTrue(error!!.message!!.contains("Not a GLB"))}
    @Test fun rejectsVersion(){assertTrue(runCatching{GlbPolicy.validateHeader(glb(version=1))}.isFailure)}
    @Test fun rejectsTruncatedLength(){assertTrue(runCatching{GlbPolicy.validateHeader(glb(total=48))}.isFailure)}
    @Test fun rejectsInvalidChunk(){assertTrue(runCatching{GlbPolicy.validateHeader(glb(chunk=12))}.isFailure)}
}
