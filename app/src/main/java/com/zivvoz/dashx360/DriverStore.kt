package com.zivvoz.dashx360

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

/** User-provided native code. Format validation is not a malware or compatibility audit. */
class DriverStore(private val context:Context){
    private val root=File(context.filesDir,"vulkan-drivers").apply{mkdirs()}
    data class Driver(val id:String,val name:String,val version:String,val minApi:Int,val library:File,val sha256:String)
    private fun copy(input:InputStream,out:File,max:Long){
        out.outputStream().use{dest->
            val buf=ByteArray(65536);var total=0L
            while(true){if(Thread.currentThread().isInterrupted)error("Cancelled");val n=input.read(buf);if(n<0)break;total+=n;require(total<=max){"Package size limit exceeded"};dest.write(buf,0,n)}
        }
    }
    private fun hash(file:File):String{
        val md=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{input->val buf=ByteArray(65536);while(true){val n=input.read(buf);if(n<0)break;md.update(buf,0,n)}}
        return md.digest().joinToString(""){"%02x".format(it)}
    }
    private fun read(dir:File):Driver?=runCatching{
        require(dir.name.matches(Regex("[0-9a-f]{64}")))
        val meta=JSONObject(File(dir,"manifest.json").readText())
        val lib=meta.getString("library");require(DriverPackagePolicy.safeLibrary(lib))
        val file=File(dir,lib);require(file.isFile&&file.length() in 64..DriverPackagePolicy.MAX_LIBRARY)
        Driver(dir.name,meta.getString("name"),meta.getString("version"),meta.getInt("minApi"),file,meta.getString("sha256"))
    }.getOrNull()
    fun list()=root.listFiles().orEmpty().filter{it.isDirectory}.mapNotNull{read(it)}.sortedBy{it.name}
    fun importZip(input:InputStream):Driver{
        require(root.usableSpace>DriverPackagePolicy.MAX_ZIP+DriverPackagePolicy.MAX_LIBRARY){"Insufficient storage"}
        val tmp=File(root,"tmp-"+UUID.randomUUID()).apply{mkdir()}
        try{
            val zip=File(tmp,"package.zip")
            copy(input,zip,DriverPackagePolicy.MAX_ZIP)
            val id=hash(zip);val target=File(root,id)
            read(target)?.let{return it}
            require(list().size<4){"Remove an installed driver first (limit 4)"}
            ZipFile(zip).use{archive->
                val entries=archive.entries().toList()
                require(entries.size in 2..32&&entries.all{!it.isDirectory&&DriverPackagePolicy.safeEntry(it.name)}&&entries.map{it.name}.distinct().size==entries.size){"Expected a flat AdrenoTools ZIP"}
                val metaEntry=archive.getEntry("meta.json")?:error("meta.json missing")
                val metaFile=File(tmp,"meta.json")
                archive.getInputStream(metaEntry).use{copy(it,metaFile,65536)}
                val meta=JSONObject(metaFile.readText())
                val lib=meta.getString("libraryName")
                require(DriverPackagePolicy.safeLibrary(lib)){"Invalid library name"}
                require(entries.count{it.name.endsWith(".so")}==1){"Only single-library driver packages are supported"}
                val minApi=meta.getInt("minApi")
                require(minApi in 21..Build.VERSION.SDK_INT){"Driver requires a newer Android version"}
                val name=meta.getString("name").trim().take(80);require(name.isNotBlank())
                val version=meta.optString("driverVersion","Unknown").take(64)
                val entry=archive.getEntry(lib)?:error("Driver library missing")
                val out=File(tmp,lib)
                archive.getInputStream(entry).use{copy(it,out,DriverPackagePolicy.MAX_LIBRARY)}
                val header=ByteArray(64);java.io.RandomAccessFile(out,"r").use{it.readFully(header)}
                require(DriverPackagePolicy.arm64SharedObject(header)){"Not an ARM64 shared library"}
                val sha=hash(out)
                require(out.setReadOnly()){"Unable to protect driver file"}
                File(tmp,"manifest.json").writeText(JSONObject().put("name",name).put("version",version).put("minApi",minApi).put("library",lib).put("sha256",sha).toString())
                metaFile.delete()
            }
            zip.delete()
            require(tmp.renameTo(target)){"Unable to install driver"}
            return read(target)?:error("Driver metadata invalid")
        }finally{tmp.deleteRecursively()}
    }
    fun resolve(id:String,gpu:String):Driver{
        require(id.matches(Regex("[0-9a-f]{64}"))){"Invalid driver ID"}
        val d=read(File(root,id))?:error("Driver no longer installed")
        val hw=HardwareProbe.inspect(context,gpu)
        require(DriverPackagePolicy.supported(gpu,Build.VERSION.SDK_INT,hw.arm64,hw.vulkan,d.minApi)){"Custom driver requires compatible Adreno / Android / ARM64"}
        require(hash(d.library)==d.sha256){"Driver integrity check failed"}
        require(listOf("libhook_impl.so","libmain_hook.so").all{File(context.applicationInfo.nativeLibraryDir,it).isFile}){"Native driver loader hooks not installed"}
        return d
    }
    fun remove(id:String):Boolean{
        require(id.matches(Regex("[0-9a-f]{64}")))
        return File(root,id).deleteRecursively()
    }
}
