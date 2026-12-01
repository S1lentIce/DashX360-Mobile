package com.zivvoz.dashx360
import org.junit.Assert.*
import org.junit.Test
class PerformanceTrialTest {
    private val base=PerformanceTrial.Result(0,150,10.0,1,"abc","Adreno","XenDroid","test","0.7.2")
    @Test fun validComparison(){assertTrue(PerformanceTrial.compare(base,base.copy(split=1300,fps=12.0)).contains("+20.0%"))}
    @Test fun rejectsUnmatched(){assertTrue(PerformanceTrial.compare(base,base.copy(split=650,baseline="different")).contains("Different"))}
    @Test fun rejectsShortAndHot(){assertTrue(PerformanceTrial.compare(base,base.copy(split=650,samples=119)).contains("120"));assertTrue(PerformanceTrial.compare(base,base.copy(split=650,thermal=3)).contains("Thermal"))}
    @Test fun rejectsSameAndInvalid(){assertTrue(PerformanceTrial.compare(base,base).contains("different"));assertTrue(PerformanceTrial.compare(base,base.copy(split=650,fps=Double.NaN)).contains("Invalid"))}
    @Test fun documentedTitles(){assertTrue(PerformanceTrial.guidance("544307d5").contains("Ninja"));assertTrue(PerformanceTrial.guidance("4D5307F1").contains("Fable"));assertTrue(PerformanceTrial.guidance("").contains("No verified"))}
}
