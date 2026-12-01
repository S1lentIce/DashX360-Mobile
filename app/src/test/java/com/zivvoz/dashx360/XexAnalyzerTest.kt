package com.zivvoz.dashx360
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.nio.ByteBuffer
class XexAnalyzerTest{
    private fun fixture(edit:(ByteBuffer)->Unit={}):File{
        val b=ByteBuffer.allocate(160)
        b.putInt(0x58455832).putInt(1).putInt(160).putInt(0).putInt(0).putInt(5)
        b.putInt(0x00040006).putInt(64).putInt(0x00010100).putInt(0x82000000.toInt())
        b.putInt(0x00010201).putInt(0x82000000.toInt()).putInt(0x000003ff).putInt(88).putInt(0x000103ff).putInt(96)
        b.position(64);b.putInt(0x12345678).putInt(0).putInt(0).putInt(0x454107d9).putLong(0)
        b.position(88);b.putInt(8).putShort(1).putShort(2)
        b.position(96);b.putInt(16).putInt(4).putInt(1).putInt(0)
        edit(b);return File.createTempFile("xex-fixture",".xex").apply{writeBytes(b.array())}
    }
    @Test fun readsFields(){val f=fixture();try{val i=XexAnalyzer.inspect(f);assertEquals("454107D9",XexAnalyzer.hex(i.titleId));assertEquals("82000000",XexAnalyzer.hex(i.entryPoint));assertEquals(1,i.encryption);assertEquals(2,i.compression);assertEquals(1L,i.importNames)}finally{f.delete()}}
    @Test fun rejectsMalformed(){for(edit in listOf<(ByteBuffer)->Unit>({it.putInt(0,0)},{it.putInt(20,-1)},{it.putInt(28,159)},{it.putInt(88,1000)},{it.putInt(100,-1)})){val f=fixture(edit);try{assertTrue(runCatching{XexAnalyzer.inspect(f)}.isFailure)}finally{f.delete()}}}
}
