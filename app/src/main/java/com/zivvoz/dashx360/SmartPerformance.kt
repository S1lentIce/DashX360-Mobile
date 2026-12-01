package com.zivvoz.dashx360

/** Conservative recommendation from manually reviewed, matched, local trials. */
object SmartPerformance {
    data class Sample(val id:String,val split:Int,val fps:Double,val count:Int,val thermal:Int,val cohort:String,val reviewed:Boolean)
    data class Choice(val split:Int,val median:Double,val count:Int)
    data class Recommendation(val reference:Choice,val winner:Choice,val improvement:Double)
    private fun median(v:List<Double>):Double {
        val s=v.sorted();val m=s.size/2
        return if(s.size%2==0)(s[m-1]+s[m])/2 else s[m]
    }
    fun eligible(s:Sample,cohort:String)=cohort.isNotBlank()&&s.cohort==cohort&&s.reviewed&&s.split in PerformanceTrial.splits&&s.count>=120&&s.thermal in 0..2&&s.fps.isFinite()&&s.fps>0&&s.fps<=1000
    fun choices(samples:List<Sample>,cohort:String):List<Choice>{
        return samples.filter{eligible(it,cohort)}.distinctBy{it.id}.groupBy{it.split}.mapNotNull{(split,runs)->
            if(runs.size<3)return@mapNotNull null
            // Use the latest three approved trials. Reject noisy groups.
            val fps=runs.take(3).map{it.fps};val m=median(fps)
            if((fps.maxOrNull()!!-fps.minOrNull()!!)/m>.15)return@mapNotNull null
            Choice(split,m,3)
        }.sortedByDescending{it.median}
    }
    fun recommend(samples:List<Sample>,cohort:String,current:Int):Recommendation?{
        val choices=choices(samples,cohort)
        val baseline=choices.firstOrNull{it.split==current}?:return null
        val winner=choices.firstOrNull()?:return null
        val gain=winner.median/baseline.median-1.0
        return if(winner.split!=current&&gain>=.10)Recommendation(baseline,winner,gain*100)else null
    }
}
