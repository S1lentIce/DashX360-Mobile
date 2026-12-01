package com.zivvoz.dashx360

import android.content.SharedPreferences
import java.io.File

/** Whitelisted settings backed by the pinned XenDroid configuration schema.
 * Values apply on the next game launch. The original global config is never overwritten.
 */
class GameGraphics(private val prefs:SharedPreferences,private val id:String){
    private fun value(key:String,valid:List<Int>,default:Int)=prefs.getInt(id+"."+key,default).let{if(it in valid)it else default}
    val scale get()=value("scale",listOf(1,2,3),1)
    val fps get()=value("limit",listOf(0,30,45,60,90,120),0)
    val display get()=value("display",listOf(8,16,0),8)
    val async get()=prefs.getBoolean(id+".async",true)
    val vsync get()=prefs.getBoolean(id+".vsync",true)
    val shaders get()=prefs.getBoolean(id+".shaders",true)
    val threads get()=value("pipelineThreads",listOf(1,2,3,4,5),4)
    val audioFrames get()=value("audioFrames",listOf(8,16,24,32),8)
    val quietLogging get()=prefs.getBoolean(id+".quietLogging",false)
    fun toggleQuietLogging(){prefs.edit().putBoolean(id+".quietLogging",!quietLogging).apply()}
    val dynamicPipeline get()=prefs.getBoolean(id+".dynamicPipeline",true)
    val avoidGeometry get()=prefs.getBoolean(id+".avoidGeometry",true)
    val dedicatedAudio get()=prefs.getBoolean(id+".dedicatedAudio",true)
    fun toggleNative(key:String){val old=when(key){"dynamicPipeline"->dynamicPipeline;"avoidGeometry"->avoidGeometry;"dedicatedAudio"->dedicatedAudio;else->return};prefs.edit().putBoolean(id+"."+key,!old).apply()}
    fun resetNative(){prefs.edit().remove(id+".dynamicPipeline").remove(id+".avoidGeometry").remove(id+".dedicatedAudio").apply()}
    val splitDraws get()=value("splitDraws",listOf(0,650,1300,2000),1300)
    fun cycleThreads(){prefs.edit().putInt(id+".pipelineThreads",cycle(threads,listOf(1,2,3,4,5))).putString(id+".preset","Custom").apply()}
    fun cycleAudio(){prefs.edit().putInt(id+".audioFrames",cycle(audioFrames,listOf(8,16,24,32))).putString(id+".preset","Custom").apply()}
    fun cycleSplit(){prefs.edit().remove(id+".smartUndo").putInt(id+".splitDraws",cycle(splitDraws,listOf(0,650,1300,2000))).putString(id+".preset","Custom").apply()}
    private val keys=listOf("scale","limit","display","async","vsync","shaders","pipelineThreads","audioFrames","splitDraws")
    val profile get()=prefs.getString(id+".preset",null)?:if(keys.any{prefs.contains(id+"."+it)})"Custom" else "Auto"
    private fun cycle(current:Int,valid:List<Int>)=valid[(valid.indexOf(current)+1).coerceAtLeast(0)%valid.size]
    fun cycleScale(){prefs.edit().putInt(id+".scale",cycle(scale,listOf(1,2,3))).putString(id+".preset","Custom").apply()}
    fun cycleFps(){prefs.edit().putInt(id+".limit",cycle(fps,listOf(0,30,45,60,90,120))).putString(id+".preset","Custom").apply()}
    fun cycleDisplay(){prefs.edit().putInt(id+".display",cycle(display,listOf(8,16,0))).putString(id+".preset","Custom").apply()}
    fun toggle(key:String){val old=when(key){"async"->async;"vsync"->vsync;"shaders"->shaders;else->return};prefs.edit().putBoolean(id+"."+key,!old).putString(id+".preset","Custom").apply()}
    fun preset(name:String){
        val e=prefs.edit().remove(id+".smartUndo")
        listOf("pipelineThreads","audioFrames","splitDraws").forEach{e.remove(id+"."+it)}
        when(name){
            "Auto","Default"->{keys.forEach{e.remove(id+"."+it)};e.putString(id+".preset",name).apply();return}
            "Performance"->{e.putInt(id+".scale",1).putInt(id+".limit",30).putInt(id+".display",8).putBoolean(id+".async",true).putBoolean(id+".vsync",true).putBoolean(id+".shaders",true)}
            "Quality"->{e.putInt(id+".scale",1).putInt(id+".limit",60).putInt(id+".display",8).putBoolean(id+".async",true).putBoolean(id+".vsync",true).putBoolean(id+".shaders",true)}
            "Compatibility"->{e.putInt(id+".scale",1).putInt(id+".limit",30).putInt(id+".display",8).putBoolean(id+".async",false).putBoolean(id+".vsync",true).putBoolean(id+".shaders",true)}
            else->{listOf("scale","limit","display","async","vsync","shaders","preset").forEach{e.remove(id+"."+it)};e.apply();return}
        };e.putString(id+".preset",name).apply()
    }
    fun applyMeasuredSplit(split:Int){
        require(split in PerformanceTrial.splits)
        val original=if(prefs.contains(id+".splitDraws"))splitDraws else -1
        prefs.edit().putInt(id+".smartUndo",prefs.getInt(id+".smartUndo",original)).putInt(id+".splitDraws",split).commit()
    }
    fun canUndoSplit()=prefs.contains(id+".smartUndo")
    fun undoMeasuredSplit(){
        if(!canUndoSplit())return
        val old=prefs.getInt(id+".smartUndo",-1)
        val e=prefs.edit().remove(id+".smartUndo")
        if(old in PerformanceTrial.splits)e.putInt(id+".splitDraws",old)else e.remove(id+".splitDraws")
        e.commit()
    }
    fun effectiveSplit(base:File):Int?{
        if(prefs.contains(id+".splitDraws"))return splitDraws
        var section=""
        for(line in base.readLines()){
            val t=line.trim()
            if(t.startsWith("[")&&t.endsWith("]"))section=t
            if(section=="[GPU]"&&t.substringBefore('=').trim()=="vulkan_mid_frame_submission_draws")
                return t.substringAfter('=').substringBefore('#').trim().toIntOrNull()?.takeIf{it in PerformanceTrial.splits}
        }
        return null
    }
    fun displayName()=when(display){0->"640 x 480";16->"1920 x 1080";else->"1280 x 720"}
    fun fpsName()=if(fps==0)"Unlimited" else "$fps FPS"
    fun writeSession(base:File,dest:File,device:HardwarePolicy.Profile?=null,trialSplit:Int?=null,driverPath:String?=null,cachePath:String?=null){
        val overrides=linkedMapOf<String,String>()
        fun add(section:String,key:String,value:Any){overrides["$section.$key"]=value.toString()}
        // Normal launches explicitly use the system loader; never persist an experimental driver.
        val driver=driverPath.orEmpty()
        require(driver.none{it=='"'||it=='\\'||it.isISOControl()}){"Invalid driver path"}
        add("Vulkan","vulkan_lib_path","\""+driver+"\"")
        add("Vulkan","adrenotools_force_max_clocks",false)
        if(cachePath!=null){
            require(cachePath.none{it=='"'||it=='\\'||it.isISOControl()})
            add("Storage","cache_root","\""+cachePath+"\"")
        }
        if(quietLogging){add("Logging","log_level",1);add("Logging","log_high_frequency_kernel_calls",false);add("Logging","log_string_format_kernel_calls",false)}
        if(prefs.contains(id+".dynamicPipeline"))add("Vulkan","vulkan_dynamic_pipeline_state",dynamicPipeline)
        if(prefs.contains(id+".avoidGeometry"))add("Vulkan","vulkan_avoid_geometry_shaders",avoidGeometry)
        if(prefs.contains(id+".dedicatedAudio"))add("APU","use_dedicated_xma_thread",dedicatedAudio)
        // Auto is conservative, and explicitly stored settings always take precedence.
        if(profile=="Auto"&&device?.threads!=null){
            add("GPU","draw_resolution_scale_x",1);add("GPU","draw_resolution_scale_y",1)
            add("Vulkan","vulkan_pipeline_creation_threads",device.threads)
            add("GPU","store_shaders",true)
        }
        // Only explicitly changed preferences override the inherited config.
        if(prefs.contains(id+".scale")){add("GPU","draw_resolution_scale_x",scale);add("GPU","draw_resolution_scale_y",scale)}
        if(prefs.contains(id+".limit"))add("GPU","framerate_limit",fps)
        if(prefs.contains(id+".display"))add("Console","internal_display_resolution",display)
        if(prefs.contains(id+".async"))add("Vulkan","vulkan_async_skip_draws",async)
        if(prefs.contains(id+".vsync"))add("GPU","guest_display_refresh_cap",vsync)
        if(prefs.contains(id+".shaders"))add("GPU","store_shaders",shaders)
        if(prefs.contains(id+".pipelineThreads"))add("Vulkan","vulkan_pipeline_creation_threads",threads)
        if(prefs.contains(id+".audioFrames"))add("APU","apu_max_queued_frames",audioFrames)
        if(prefs.contains(id+".splitDraws"))add("GPU","vulkan_mid_frame_submission_draws",splitDraws)
        if(trialSplit!=null){require(trialSplit in PerformanceTrial.splits);add("GPU","vulkan_mid_frame_submission_draws",trialSplit)}
        // UMA readback requires unscaled rendering on the pinned mobile core.
        // Never silently select a different readback mode for a title.
        if(prefs.contains(id+".scale")&&scale>1){
            val line=base.readLines().firstOrNull{it.trim().startsWith("readback_resolve =")}
            if(line?.substringAfter("=")?.trim()?.startsWith("\"uma\"")==true)throw IllegalArgumentException("UMA readback requires 1x rendering. Choose 1x for this mobile configuration.")
        }
        val seen=mutableSetOf<String>()
        var section=""
        val result=base.readLines().map{line->
            val trimmed=line.trim()
            if(trimmed.startsWith("[")&&trimmed.endsWith("]"))section=trimmed.substring(1,trimmed.length-1)
            val key=trimmed.substringBefore('=').trim()
            val full="$section.$key"
            val v=overrides[full]
            if(v!=null&&'=' in line){seen.add(full);"$key = $v"}else line
        }.toMutableList()
        // Config versions can omit a key. Insert it in its existing section, not a duplicate table.
        for((full,v) in overrides){if(full in seen)continue
            val table=full.substringBefore('.');val key=full.substringAfter('.')
            val header=result.indexOfFirst{it.trim()=="[$table]"}
            if(header<0){result.add("");result.add("[$table]");result.add("$key = $v")}
            else{val next=(header+1 until result.size).firstOrNull{result[it].trim().startsWith("[")}?:result.size;result.add(next,"$key = $v")}
        }
        dest.parentFile?.mkdirs()
        val temp=File(dest.parentFile,dest.name+".tmp");temp.writeText(result.joinToString("\n",postfix="\n"))
        require(temp.renameTo(dest)){"Unable to save game configuration"}
    }
}
