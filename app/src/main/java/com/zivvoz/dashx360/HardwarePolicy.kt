package com.zivvoz.dashx360

/** Conservative host-side heuristics, not benchmarks or a device allowlist. */
object HardwarePolicy {
    enum class Family { ADRENO, MALI, IMMORTALIS, XCLIPSE, POWERVR, UNKNOWN }
    enum class Tier { LITE, BALANCED, HIGH, UNCLASSIFIED }
    data class Profile(val family:Family,val tier:Tier,val threads:Int?,val rationale:String)
    fun family(name:String):Family {
        val n=name.lowercase(java.util.Locale.ROOT)
        return when {
            "adreno" in n -> Family.ADRENO
            "immortalis" in n -> Family.IMMORTALIS
            "mali" in n -> Family.MALI
            "xclipse" in n -> Family.XCLIPSE
            "powervr" in n || "power vr" in n -> Family.POWERVR
            else -> Family.UNKNOWN
        }
    }
    fun select(gpu:String,ramMiB:Long,cores:Int,lowRam:Boolean):Profile {
        val family=family(gpu)
        val adreno=Regex("adreno[^0-9]*([0-9]{3,4})",RegexOption.IGNORE_CASE).find(gpu)?.groupValues?.get(1)?.toIntOrNull()
        // Models alone are not reliable throughput measurements; distinguish only coarse Adreno generations.
        val tier=when {
            lowRam || (ramMiB in 1..4095) || cores in 1..4 -> Tier.LITE
            family!=Family.ADRENO || adreno==null -> Tier.UNCLASSIFIED
            adreno in 500..699 -> Tier.LITE
            adreno in 700..799 -> Tier.BALANCED
            adreno in 800..899 && ramMiB>=6144 && cores>=6 -> Tier.HIGH
            else -> Tier.UNCLASSIFIED
        }
        // The pinned upstream specifically targets Adreno. Other vendors inherit stock
        // settings until there is evidence of correctness; never choose a driver by name.
        val threads=if(family==Family.ADRENO&&cores>0&&tier!=Tier.UNCLASSIFIED)
            minOf(when(tier){Tier.LITE->2;Tier.BALANCED->3;else->4},(cores-2).coerceAtLeast(1))
            else null
        val reason=if(threads==null)"Core defaults; no validated vendor-specific tuning." else "Conservative shader compilation budget; compare with stock settings."
        return Profile(family,tier,threads,reason)
    }
    fun advice(fps:Double,samples:Int,thermal:Int):String=when {
        thermal>=3 -> "Severe thermal pressure: cool device before comparing."
        samples<30 || !fps.isFinite() -> "Collect at least 30 samples before tuning."
        fps<10 -> "Very low FPS: compare 1x baseline and warm shader cache."
        fps<25 -> "Below 25 FPS: compare one graphics setting at a time."
        else -> "Compare frame stability and visual correctness."
    }
}
