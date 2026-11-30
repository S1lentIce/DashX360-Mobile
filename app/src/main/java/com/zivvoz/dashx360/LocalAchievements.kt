package com.zivvoz.dashx360

import android.content.Context
import org.json.JSONArray

/** Launcher-only achievements. Never impersonates Xbox Live or guest game achievements. */
class LocalAchievements(context:Context){
    data class Award(val id:String,val title:String,val description:String,val points:Int)
    val awards=listOf(
        Award("first_launch","First launch","Open an Android app from the dashboard",10),
        Award("explorer","Explorer","Open five different Android apps",25),
        Award("collector","Collector","Open ten different Android apps",50),
        Award("pinned","Pinned","Save an app to My Pins",10),
        Award("first_disc","Insert Disc","Import your first virtual disc",15),
        Award("disc_collection","Disc Collector","Import three different virtual discs",25),
        Award("custom_cover","Personal Touch","Customize a virtual disc cover",10),
        Award("first_eject","Open Tray","Eject an inserted virtual disc",5)
    )
    private val prefs=context.getSharedPreferences("local_achievements_v1",0)
    private val old=context.getSharedPreferences("upstream",0)
    private fun oldCount(key:String)=runCatching{JSONArray(old.getString(key,"[]")?:"[]").length()}.getOrDefault(0)
    fun refreshLegacy():List<Award>{
        val n=oldCount("played")
        return listOfNotNull(if(n>=1)"first_launch" else null,if(n>=5)"explorer" else null,if(n>=10)"collector" else null,if(oldCount("pins")>0)"pinned" else null).mapNotNull{unlock(it)}
    }
    fun unlock(id:String):Award?{
        val award=awards.firstOrNull{it.id==id}?:return null
        if(prefs.contains(id))return null
        prefs.edit().putLong(id,System.currentTimeMillis()).apply()
        return award
    }
    fun time(id:String)=prefs.getLong(id,0)
    fun score()=awards.filter{time(it.id)>0}.sumOf{it.points}
}
