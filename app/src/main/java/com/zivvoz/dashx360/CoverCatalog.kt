package com.zivvoz.dashx360

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.net.HttpURLConnection
import java.text.Normalizer
import java.util.Locale

/** Public Xbox 360 metadata archive; only game titles/artwork, no executable downloads. */
class CoverCatalog(context:Context){
    private val index=File(context.cacheDir,"x360db-index.json")
    private val base="https://raw.githubusercontent.com/xenia-manager/x360db/main/"
    private var entries:List<JSONObject>?=null
    private fun fetch(url:String,limit:Int):ByteArray{
        val c=URL(url).openConnection() as HttpURLConnection
        c.connectTimeout=12000;c.readTimeout=25000;c.instanceFollowRedirects=false
        try{
            require(c.responseCode==200){"HTTP "+c.responseCode}
            return c.inputStream.use{input->val out=java.io.ByteArrayOutputStream();val buf=ByteArray(32768);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=limit);out.write(buf,0,n)};out.toByteArray()}
        }finally{c.disconnect()}
    }
    private fun parse(bytes:ByteArray):List<JSONObject>{val a=JSONArray(String(bytes,Charsets.UTF_8));return (0 until a.length()).mapNotNull{a.optJSONObject(it)}.filter{it.optString("id").matches(Regex("[0-9A-Fa-f]{8}"))}}
    fun all():List<JSONObject>{
        entries?.let{return it}
        if(index.isFile&&index.length()<=16L*1024*1024&&System.currentTimeMillis()-index.lastModified()<7L*86400000){
            runCatching{parse(index.readBytes())}.getOrNull()?.let{entries=it;return it}
        }
        val result=runCatching{val bytes=fetch(base+"games.json",16*1024*1024);val parsed=parse(bytes);require(parsed.isNotEmpty());val tmp=File(index.parentFile,index.name+".tmp");tmp.writeBytes(bytes);tmp.renameTo(index);parsed}.getOrElse{if(index.isFile&&index.length()<=16L*1024*1024)parse(index.readBytes())else throw it}
        entries=result;return result
    }
    private fun normalize(s:String):String=Normalizer.normalize(s,Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"").lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"),"")
    private fun clean(s:String)=s.replace(Regex("\\s*\\((?:USA|Europe|Japan|World|Brazil|PAL|NTSC|Disc\\s*\\d+)[^)]*\\)",RegexOption.IGNORE_CASE),"").replace(Regex("\\s*\\[(?:USA|Europe|Japan|World|PAL|NTSC)[^]]*\\]",RegexOption.IGNORE_CASE),"").trim()
    /** XEX2 execution info: bounded, big-endian header reads; no guest code executed. */
    fun xexTitleId(file:File):String?=runCatching{
        if(!file.extension.equals("xex",true))return@runCatching null
        java.io.RandomAccessFile(file,"r").use{f->
            if(f.length()<24||f.readInt()!=0x58455832)return@use null
            f.seek(8);val headerSize=f.readInt().toLong() and 0xffffffffL
            f.seek(20);val count=f.readInt()
            if(count !in 1..4096||24L+count*8L>f.length()||headerSize>f.length())return@use null
            repeat(count){
                val key=f.readInt();val offset=f.readInt().toLong() and 0xffffffffL
                if(key==0x00040006){
                    if(offset<24L+count*8L||offset+24>headerSize)return@use null
                    f.seek(offset+12);return@use String.format(Locale.ROOT,"%08X",f.readInt())
                }
            }
            null
        }
    }.getOrNull()
    fun exact(name:String,explicitId:String=""):JSONObject?{
        val list=all()
        val id=explicitId.takeIf{it.matches(Regex("[0-9A-Fa-f]{8}"))}
            ?:Regex("(?i)(?<![0-9a-f])[0-9a-f]{8}(?![0-9a-f])").find(name)?.value
        if(id!=null){return list.firstOrNull{it.optString("id").equals(id,true)}?:list.firstOrNull{entry->val ids=entry.optJSONArray("alternative_id");ids!=null&&(0 until ids.length()).any{ids.optString(it).equals(id,true)}}}
        val q=normalize(clean(name));if(q.length<3)return null
        val matches=list.filter{normalize(it.optString("title"))==q}
        if(matches.size==1)return matches.first()
        // If distinct editions share a name, require a unique original box-art URL.
        val withArt=matches.filter{!it.isNull("boxart")&&it.optString("boxart").isNotBlank()}
        return if(withArt.isNotEmpty()&&withArt.map{it.optString("boxart")}.distinct().size==1)withArt.first()else null
    }
    fun search(name:String):List<JSONObject>{
        val q=normalize(clean(name));if(q.length<2)return emptyList()
        return all().filter{it.optString("id").equals(name,true)||normalize(it.optString("title")).contains(q)}.sortedBy{if(normalize(it.optString("title"))==q)0 else 1}.take(40)
    }
    fun download(entry:JSONObject,dest:File):Boolean{
        val id=entry.optString("id").uppercase(Locale.ROOT);require(id.matches(Regex("[0-9A-F]{8}")))
        val path="titles/"+id+"/artwork/boxart.jpg"
        val raw=runCatching{fetch("https://xenia-manager.github.io/x360db/"+path,8*1024*1024)}.getOrElse{fetch(base+path,8*1024*1024)}
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(raw,0,raw.size,bounds)
        require(bounds.outWidth>0&&bounds.outHeight>0)
        var n=1;while(bounds.outWidth/n>768||bounds.outHeight/n>1024)n*=2
        val bmp=BitmapFactory.decodeByteArray(raw,0,raw.size,BitmapFactory.Options().apply{inSampleSize=n})?:return false
        val tmp=File(dest.parentFile,dest.name+".download")
        return try{tmp.outputStream().use{require(bmp.compress(Bitmap.CompressFormat.JPEG,88,it))};tmp.renameTo(dest)}finally{bmp.recycle();tmp.delete()}
    }
}
