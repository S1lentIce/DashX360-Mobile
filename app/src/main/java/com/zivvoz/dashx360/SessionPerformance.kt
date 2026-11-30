package com.zivvoz.dashx360

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Low frequency local telemetry. Sample averages are not frame-by-frame benchmarks. */
class SessionPerformance(context:Context,id:String){
    private val dir=File(context.filesDir,"performance").apply{mkdirs()}
    private val file=File(dir,id+".json")
    private var count=0
    private var fpsSum=0.0
    private var msSum=0.0
    private var msCount=0
    private var lowest=Double.POSITIVE_INFINITY
    private var highestThermal=-1
    fun sample(fps:Double,ms:Double,thermal:Int){
        if(!fps.isFinite()||fps<=0||fps>1000)return
        count++;fpsSum+=fps;lowest=minOf(lowest,fps)
        if(ms.isFinite()&&ms>0&&ms<10000){msSum+=ms;msCount++}
        highestThermal=maxOf(highestThermal,thermal)
    }
    fun save(){
        if(count==0)return
        runCatching{
            val data=JSONObject().put("samples",count).put("averageSampleFps",fpsSum/count).put("lowestSampleFps",lowest)
                .put("averageSampleFrameMs",if(msCount>0)msSum/msCount else JSONObject.NULL).put("thermalStatus",highestThermal).put("time",System.currentTimeMillis())
            val tmp=File(dir,file.name+".tmp");tmp.writeText(data.toString());tmp.renameTo(file)
        }
    }
    companion object {
        fun read(context:Context,id:String):JSONObject?=runCatching{JSONObject(File(File(context.filesDir,"performance"),id+".json").readText())}.getOrNull()
    }
}
