package com.zivvoz.dashx360
import org.junit.Assert.*
import org.junit.Test

class HardwarePolicyTest {
    @Test fun adrenoGenerations() {
        val lite=HardwarePolicy.select("Adreno (TM) 644",7000,8,false)
        assertEquals(HardwarePolicy.Tier.LITE,lite.tier);assertEquals(2,lite.threads!!)
        val mid=HardwarePolicy.select("Adreno (TM) 740",11000,8,false)
        assertEquals(HardwarePolicy.Tier.BALANCED,mid.tier);assertEquals(3,mid.threads!!)
        val high=HardwarePolicy.select("Adreno 830",15000,8,false)
        assertEquals(HardwarePolicy.Tier.HIGH,high.tier);assertEquals(4,high.threads!!)
    }
    @Test fun otherVendorsUseDefaults() {
        listOf("Mali-G78" to HardwarePolicy.Family.MALI,"Immortalis-G720" to HardwarePolicy.Family.IMMORTALIS,"Xclipse 940" to HardwarePolicy.Family.XCLIPSE,"PowerVR GM9446" to HardwarePolicy.Family.POWERVR,"unknown" to HardwarePolicy.Family.UNKNOWN).forEach{(name,family)->
            val p=HardwarePolicy.select(name,8000,8,false)
            assertEquals(family,p.family);assertNull(p.threads)
        }
    }
    @Test fun lowMemoryAndCpuBudget() {
        assertEquals(2,HardwarePolicy.select("Adreno 830",3000,8,false).threads!!)
        assertEquals(1,HardwarePolicy.select("Adreno 740",8000,2,false).threads!!)
        assertNull(HardwarePolicy.select("Adreno 999",8000,8,false).threads)
        assertNull(HardwarePolicy.select("Adreno 740",8000,0,false).threads)
    }
    @Test fun diagnosticAdvice() {
        assertTrue(HardwarePolicy.advice(3.8,50,0).contains("Very low FPS"))
        assertTrue(HardwarePolicy.advice(60.0,50,3).contains("thermal"))
        assertTrue(HardwarePolicy.advice(3.8,1,0).contains("30 samples"))
    }
}
