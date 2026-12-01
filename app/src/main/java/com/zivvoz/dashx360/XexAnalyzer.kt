package com.zivvoz.dashx360
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
/** Bounded read-only XEX2 metadata, not executable or signature validation. */
object XexAnalyzer {
    data class Info(val headerBytes:Long,val optionalCount:Int,val titleId:Long?,val mediaId:Long?,val entryPoint:Long?,val imageBase:Long?,val encryption:Int?,val compression:Int?,val importBytes:Long?,val importNames:Long?)
    fun hex(v:Long?)=v?.let{String.format(Locale.ROOT,"%08X",it)}?:"Unknown"
    fun inspect(file:File):Info=RandomAccessFile(file,"r").use{f->
        fun u32()=f.readInt().toLong() and 0xffffffffL
        require(f.length()>=24&&f.readInt()==0x58455832){"Not an XEX2 file"}
        u32();val header=u32();u32();u32();val count=u32()
        val end=24+count*8
        require(count<=4096&&header in end..minOf(f.length(),16L*1024*1024)){"Invalid XEX header"}
        val fields=linkedMapOf<Long,Long>()
        repeat(count.toInt()){val key=u32();val value=u32();require(fields.put(key,value)==null){"Duplicate optional header"}}
        fun check(off:Long,size:Long){require(off>=end&&size>=0&&off<=header&&size<=header-off){"Optional header outside bounds"}}
        fun variable(key:Long,min:Long):Pair<Long,Long>?{
            val off=fields[key]?:return null
            check(off,4);f.seek(off);val size=u32();require(size>=min);check(off,size);return off to size
        }
        var title:Long?=null;var media:Long?=null
        fields[0x00040006L]?.let{off->check(off,24);f.seek(off);media=u32();u32();u32();title=u32()}
        var enc:Int?=null;var comp:Int?=null
        variable(0x000003FF,8)?.let{(off,_)->f.seek(off+4);enc=f.readUnsignedShort();comp=f.readUnsignedShort()}
        var importBytes:Long?=null;var names:Long?=null
        variable(0x000103FF,12)?.let{(off,size)->
            f.seek(off+4);val strings=u32();val n=u32()
            require(strings<=size-12&&n<=strings){"Invalid import string table"}
            importBytes=size;names=n
        }
        Info(header,count.toInt(),title,media,fields[0x00010100],fields[0x00010201],enc,comp,importBytes,names)
    }
}
