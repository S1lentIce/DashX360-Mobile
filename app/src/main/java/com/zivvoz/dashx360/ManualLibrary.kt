package com.zivvoz.dashx360
import android.content.Context
/** Empty by default; never auto-add Android games or marketplace installations. */
object ManualLibrary{
    private const val KEY="manual_game_packages_v1"
    fun selected(c:Context):Set<String> = c.getSharedPreferences("upstream",0).getStringSet(KEY,emptySet()).orEmpty().toSet()
    fun contains(c:Context,pkg:String)=pkg in selected(c)
    fun toggle(c:Context,pkg:String):Boolean{
        require(pkg.isNotBlank()&&!pkg.startsWith("dash:"))
        val next=selected(c).toMutableSet()
        if(!next.add(pkg))next.remove(pkg)
        c.getSharedPreferences("upstream",0).edit().putStringSet(KEY,next).apply()
        return pkg in next
    }
}
