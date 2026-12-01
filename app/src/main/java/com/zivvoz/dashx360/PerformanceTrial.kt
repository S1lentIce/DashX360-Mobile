package com.zivvoz.dashx360

/** One-variable experiment. No automatic setting changes or speed claims. */
object PerformanceTrial {
    val splits=listOf(0,650,1300,2000)
    data class Result(val split:Int,val samples:Int,val fps:Double,val thermal:Int,val baseline:String,val gpu:String,val backend:String,val device:String,val version:String)
    fun compare(a:Result,b:Result):String {
        if(a.split !in splits||b.split !in splits||a.split==b.split)return "Choose two different draw-split values."
        if(a.baseline.isBlank()||a.baseline=="Unknown"||a.baseline!=b.baseline||a.gpu!=b.gpu||a.backend!=b.backend||a.device!=b.device||a.version!=b.version)return "Different configuration or hardware: repeat matched runs."
        if(a.samples<120||b.samples<120)return "Collect at least 120 valid samples per run."
        if(a.thermal !in 0..2||b.thermal !in 0..2)return "Thermal state unavailable or severe: repeat after cooling."
        if(!a.fps.isFinite()||!b.fps.isFinite()||a.fps<=0||b.fps<=0)return "Invalid FPS samples."
        val delta=(b.fps/a.fps-1)*100
        return String.format(java.util.Locale.US,"%d vs %d draws: %+.1f%% sampled FPS (verify with repeated runs).",a.split,b.split,delta)
    }
    fun guidance(titleId:String):String=when(titleId.uppercase(java.util.Locale.ROOT)){
        "544307D5"->"Ninja Gaiden 2: upstream documents GPU page-state and depth fixes; may cost FPS."
        "4D5307F1"->"Fable II: upstream documents depth and streaming fixes; terrain issue remains."
        else->"No verified title-specific fix in this database. Test one setting at a time."
    }
}
