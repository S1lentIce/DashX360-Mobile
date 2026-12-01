package com.zivvoz.dashx360
import org.junit.Assert.*
import org.junit.Test
class SmartPerformanceTest {
    private fun group(split:Int,fps:Double,cohort:String="match")=(1..3).map{SmartPerformance.Sample("$split-$it",split,fps+it*.1,130,1,cohort,true)}
    @Test fun recommendsRepeatableGain(){
        val r=SmartPerformance.recommend(group(1300,10.0)+group(650,12.0),"match",1300)
        assertEquals(650,r!!.winner.split);assertTrue(r.improvement>=10)
    }
    @Test fun rejectsInsufficientOrSmallGain(){
        assertNull(SmartPerformance.recommend(group(1300,10.0)+group(650,12.0).take(2),"match",1300))
        assertNull(SmartPerformance.recommend(group(1300,10.0)+group(650,10.5),"match",1300))
    }
    @Test fun excludesBadRuns(){
        val a=group(1300,10.0);val b=group(650,12.0)
        for(bad in listOf(b.map{it.copy(reviewed=false)},b.map{it.copy(thermal=3)},b.map{it.copy(count=119)},b.map{it.copy(cohort="different")},b.map{it.copy(id="duplicate")})){
            assertNull(SmartPerformance.recommend(a+bad,"match",1300))
        }
        assertNull(SmartPerformance.recommend(a+b.mapIndexed{i,s->if(i==0)s.copy(fps=30.0)else s},"match",1300))
    }
}
