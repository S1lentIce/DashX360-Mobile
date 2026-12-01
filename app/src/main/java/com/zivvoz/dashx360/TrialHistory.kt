package com.zivvoz.dashx360

import android.content.Context
import org.json.JSONObject
import org.json.JSONArray
import java.io.File

/** Emulator writes history; dashboard writes approvals in its own process. */
class TrialHistory(private val context:Context,private val game:String){
    private val file=File(File(context.filesDir,"performance").apply{mkdirs()},game+".trials.json")
    private val approvals=context.getSharedPreferences("trial_reviews",0)
    fun reports():List<JSONObject> = runCatching{
        val a=JSONArray(file.readText());(0 until a.length()).mapNotNull{a.optJSONObject(it)}
    }.getOrDefault(emptyList())
    fun record(report:JSONObject){
        if(report.isNull("trialSplit")||report.optString("requestedDriverSha256")!="system")return
        val id=report.optLong("started",-1);if(id<=0)return
        val all=(listOf(report)+reports().filter{it.optLong("started")!=id}).take(32)
        val tmp=File(file.parentFile,file.name+".tmp")
        tmp.writeText(JSONArray(all).toString());require(tmp.renameTo(file))
    }
    private fun key(report:JSONObject)=game+":"+report.optLong("started")+":"+report.optInt("samples")+":"+report.optLong("time")
    fun approved(report:JSONObject)=approvals.getBoolean(key(report),false)
    fun review(report:JSONObject,valid:Boolean){approvals.edit().putBoolean(key(report),valid).apply()}
    fun samples()=reports().map{r->
        SmartPerformance.Sample(r.optLong("started").toString(),r.optInt("trialSplit",-1),r.optDouble("averageSampleFps"),r.optInt("samples"),r.optInt("thermalStatus",-1),cohort(r),approved(r))
    }
    companion object{
        fun cohort(hash:String,version:String,backend:String,gpu:String,device:String,api:Int):String {
            if(!hash.matches(Regex("[0-9a-f]{64}"))||version.isBlank()||gpu.isBlank()||gpu=="Unknown")return ""
            return listOf(hash,version,backend,gpu,device,api.toString()).joinToString("|")
        }
        fun cohort(r:JSONObject):String{
            if(r.optString("requestedDriverSha256")!="system")return ""
            return cohort(r.optString("baselineSha256"),r.optString("version"),r.optString("backend"),r.optString("gpu"),r.optString("device"),r.optInt("androidApi",-1))
        }
    }
}
