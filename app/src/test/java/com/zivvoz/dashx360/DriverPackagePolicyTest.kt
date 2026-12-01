package com.zivvoz.dashx360
import org.junit.Assert.*
import org.junit.Test
class DriverPackagePolicyTest {
    @Test fun paths(){
        assertTrue(DriverPackagePolicy.safeLibrary("libvulkan_freedreno.so"))
        listOf("../x.so","/x.so","a/b.so","a\\b.so","a..b.so","x.txt").forEach{assertFalse(DriverPackagePolicy.safeLibrary(it))}
        assertTrue(DriverPackagePolicy.safeEntry("meta.json"));assertFalse(DriverPackagePolicy.safeEntry("../meta.json"))
    }
    @Test fun elf(){
        val h=ByteArray(64);h[0]=0x7f;h[1]=69;h[2]=76;h[3]=70;h[4]=2;h[5]=1;h[6]=1;h[16]=3;h[18]=183.toByte()
        assertTrue(DriverPackagePolicy.arm64SharedObject(h));h[18]=62;assertFalse(DriverPackagePolicy.arm64SharedObject(h))
        assertFalse(DriverPackagePolicy.arm64SharedObject(ByteArray(10)))
    }
    @Test fun hardware(){
        assertTrue(DriverPackagePolicy.supported("Adreno 740",34,true,true,29))
        assertFalse(DriverPackagePolicy.supported("Mali G78",34,true,true,29))
        assertFalse(DriverPackagePolicy.supported("Adreno 740",29,true,true,30))
        assertFalse(DriverPackagePolicy.supported("Adreno 740",34,false,true,29))
    }
}
