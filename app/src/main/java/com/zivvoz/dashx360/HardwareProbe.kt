package com.zivvoz.dashx360

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.File

/** The actual Vulkan device is provided only by the isolated native host. */
object HardwareProbe {
    data class Device(val gpu:String,val soc:String,val ramMiB:Long,val availableMiB:Long,val cores:Int,val lowRam:Boolean,val arm64:Boolean,val vulkan:Boolean){
        val profile get()=HardwarePolicy.select(gpu,ramMiB,cores,lowRam)
        fun json()=JSONObject().put("gpu",gpu).put("soc",soc).put("ramMiB",ramMiB).put("availableMiB",availableMiB)
            .put("cores",cores).put("lowRam",lowRam).put("arm64",arm64).put("vulkan",vulkan).put("androidApi",Build.VERSION.SDK_INT)
            .put("family",profile.family.name).put("tier",profile.tier.name).put("recommendedPipelineThreads",profile.threads?:JSONObject.NULL)
    }
    private fun file(context:Context)=File(context.filesDir,"hardware-vulkan.json")
    fun inspect(context:Context,actualGpu:String?=null):Device{
        val am=context.getSystemService(ActivityManager::class.java)
        val mem=ActivityManager.MemoryInfo();am.getMemoryInfo(mem)
        val gpu=actualGpu?:runCatching{JSONObject(file(context).readText()).optString("gpu","Unknown")}.getOrDefault("Unknown")
        val soc=if(Build.VERSION.SDK_INT>=31)(Build.SOC_MANUFACTURER+" "+Build.SOC_MODEL).trim() else Build.HARDWARE
        return Device(gpu.take(160),soc.take(160),mem.totalMem/1048576L,mem.availMem/1048576L,Runtime.getRuntime().availableProcessors(),am.isLowRamDevice,Build.SUPPORTED_ABIS.contains("arm64-v8a"),context.packageManager.hasSystemFeature("android.hardware.vulkan.version"))
    }
    fun remember(context:Context,device:Device){
        runCatching{val target=file(context);val tmp=File(target.parentFile,target.name+".tmp");tmp.writeText(device.json().toString());require(tmp.renameTo(target))}
    }
}
