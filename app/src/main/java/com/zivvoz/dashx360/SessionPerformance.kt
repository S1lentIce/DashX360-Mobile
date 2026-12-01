package com.zivvoz.dashx360

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** One-second sampled data, not a per-frame benchmark. No network transmission. */
class SessionPerformance(private val context:Context,id:String){
    private val dir=File(context.filesDir,"performance").apply{mkdirs()}
    private val file=File(dir,id+".json")
    private val prior=File(dir,id+".previous.json")
    private var previousSaved=false
    private var count=0
    private var fpsSum=0.0
    private var msSum=0.0
    private var msCount=0
    private var lowest=Double.POSITIVE_INFINITY
    private var highestThermal=-1
    private var gpu="Unknown"
    private var configHash="Unknown"
    private var hardware:JSONObject?=null
    private var graphicsProfile="Unknown"
    private var trialSplit:Int?=null
    private var baselineHash="Unknown"
    private var requestedDriver="System"
    private var driverHash="system"
    private var warmupSamples=0
    private val backend=if(context.packageName.endsWith(".corelab"))"Xendroid+ lab" else "XenDroid"
    private val started=System.currentTimeMillis()
    fun configure(gpuName:String,config:File,device:HardwareProbe.Device,profile:String,trial:Int?=null,baseline:String="Unknown",driver:String="System",driverSha:String="system"){
        hardware=device.json();graphicsProfile=profile;trialSplit=trial;baselineHash=baseline;requestedDriver=driver;driverHash=driverSha
        gpu=gpuName.take(160)
        configHash=runCatching{
            MessageDigest.getInstance("SHA-256").digest(config.readBytes()).joinToString(""){"%02x".format(it)}
        }.getOrDefault("Unknown")
    }
    fun sample(fps:Double,ms:Double,thermal:Int){
        highestThermal=maxOf(highestThermal,thermal)
        if(!fps.isFinite()||fps<=0||fps>1000)return
        if(trialSplit!=null&&warmupSamples<30){warmupSamples++;return}
        count++;fpsSum+=fps;lowest=minOf(lowest,fps)
        if(ms.isFinite()&&ms>0&&ms<10000){msSum+=ms;msCount++}
    }
    private fun write(target:File,data:String){
        val tmp=File(dir,target.name+".tmp")
        tmp.writeText(data)
        require(tmp.renameTo(target))
    }
    fun save(){
        if(count==0)return
        runCatching{
            if(!previousSaved){
                if(file.isFile){val old=JSONObject(file.readText());if(old.optInt("samples")>0)write(prior,old.toString())}
                previousSaved=true
            }
            val version=context.packageManager.getPackageInfo(context.packageName,0).versionName
            val data=JSONObject().put("samples",count).put("averageSampleFps",fpsSum/count).put("lowestSampleFps",lowest)
                .put("averageSampleFrameMs",if(msCount>0)msSum/msCount else JSONObject.NULL).put("thermalStatus",highestThermal)
                .put("time",System.currentTimeMillis()).put("started",started)
                .put("backend",backend).put("version",version).put("gpu",gpu).put("device",Build.MANUFACTURER+" "+Build.MODEL)
                .put("androidApi",Build.VERSION.SDK_INT).put("hardware",hardware?:JSONObject.NULL).put("graphicsProfile",graphicsProfile).put("configSha256",configHash).put("fpsMethod","native sliding-window average sampled once per second")
                .put("trialSplit",trialSplit?:JSONObject.NULL).put("baselineSha256",baselineHash).put("warmupSamples",warmupSamples).put("requestedDriver",requestedDriver).put("requestedDriverSha256",driverHash)
            write(file,data.toString())
            if(trialSplit!=null)TrialHistory(context,file.name.removeSuffix(".json")).record(data)
        }
    }
    companion object {
        fun hash(file:File):String=runCatching{MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString(""){"%02x".format(it)}}.getOrDefault("Unknown")
        fun trial(report:JSONObject?):PerformanceTrial.Result?{
            if(report==null||report.isNull("trialSplit"))return null
            return PerformanceTrial.Result(report.optInt("trialSplit",-1),report.optInt("samples"),report.optDouble("averageSampleFps"),report.optInt("thermalStatus",-1),report.optString("baselineSha256"),report.optString("gpu"),report.optString("backend"),report.optString("device"),report.optString("version"))
        }
        fun read(context:Context,id:String,previous:Boolean=false):JSONObject?=runCatching{
            JSONObject(File(File(context.filesDir,"performance"),id+(if(previous)".previous.json" else ".json")).readText())
        }.getOrNull()
    }
}
