package com.zivvoz.dashx360

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/** Only app-created shader/cache roots are managed. Never touches guest cache0/cache1 or content. */
class GameCache(private val context:Context,private val game:String){
    init{require(game.matches(Regex("[a-fA-F0-9-]{36}\\.(iso|xex|zar)")))}
    private val settings=context.getSharedPreferences("emu_settings",0)
    private val root=File(context.filesDir.canonicalFile,"managed-core-cache").apply{mkdirs();require(canonicalFile==absoluteFile)}
    private val gameRoot=File(root,game).apply{mkdirs();require(canonicalFile==absoluteFile)}
    val enabled get()=settings.getBoolean(game+".isolatedCache",false)
    fun toggle(){settings.edit().putBoolean(game+".isolatedCache",!enabled).commit()}
    private fun directory(driver:String):File{
        require(driver=="system"||driver.matches(Regex("[a-f0-9]{64}")))
        val f=File(gameRoot,driver)
        require(f.canonicalFile.parentFile==gameRoot.canonicalFile)
        return f
    }
    fun selected(driver:String="system"):File?=
        if(driver=="system"&&!enabled)null else directory(driver)
    fun active()=directory("system")
    fun backup()=File(gameRoot,"system.backup")
    fun size(file:File):Long {
        if(!file.exists())return 0
        var bytes=0L
        var count=0
        val pending=java.util.ArrayDeque<File>();pending.add(file)
        while(pending.isNotEmpty()&&count<100000){
            val f=pending.removeLast();count++
            if(f.canonicalFile!=f.absoluteFile)continue
            if(f.isDirectory)f.listFiles()?.forEach{pending.add(it)} else if(f.isFile)bytes+=f.length()
        }
        return bytes
    }
    fun reset(){
        acquire(context).use{
            require(!backup().exists()){"Restore or remove the previous backup first"}
            if(active().exists())require(active().renameTo(backup())){"Unable to move cache"}
        }
    }
    fun restore(){
        acquire(context).use{
            require(backup().isDirectory){"No backup"}
            // Preserve newly generated cache instead of deleting it implicitly.
            val fresh=File(gameRoot,"system.after-reset")
            require(!fresh.exists()){"Remove the extra cache first"}
            val moved=active().exists()
            if(moved)require(active().renameTo(fresh))
            if(!backup().renameTo(active())){
                if(moved)fresh.renameTo(active())
                error("Unable to restore cache")
            }
        }
    }
    fun purgeBackup(){
        acquire(context).use{
            listOf(backup(),File(gameRoot,"system.after-reset")).forEach{f->
                require(f.canonicalFile.parentFile==gameRoot.canonicalFile)
                // Refuse symlinks, including nested ones, rather than following them.
                val stack=java.util.ArrayDeque<File>();if(f.exists())stack.add(f)
                val ordered=mutableListOf<File>()
                while(stack.isNotEmpty()){
                    val x=stack.removeLast();require(x.canonicalFile==x.absoluteFile);ordered.add(x)
                    require(ordered.size<=100000){"Too many cache files"}
                    if(x.isDirectory)x.listFiles()?.forEach{stack.add(it)}
                }
                ordered.asReversed().forEach{require(it.delete()){"Unable to remove cache file"}}
            }
        }
    }
    class Lease(private val file:RandomAccessFile,private val lock:java.nio.channels.FileLock):java.io.Closeable{
        override fun close(){try{lock.release()}finally{file.close()}}
    }
    companion object {
        fun acquire(context:Context):Lease{
            val f=RandomAccessFile(File(context.filesDir,"core-cache.lock"),"rw")
            try{return Lease(f,f.channel.tryLock()?:error("Close the running game first"))}
            catch(t:Throwable){f.close();throw t}
        }
    }
}
