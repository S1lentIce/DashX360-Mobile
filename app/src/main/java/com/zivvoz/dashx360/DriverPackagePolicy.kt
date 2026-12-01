package com.zivvoz.dashx360

object DriverPackagePolicy {
    const val MAX_ZIP=96L*1024*1024
    const val MAX_LIBRARY=128L*1024*1024
    fun safeLibrary(name:String)=name.length in 4..100&&name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*\\.so"))&&!name.contains("..")
    fun safeEntry(name:String)=name.length in 1..120&&name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*"))&&!name.contains("..")
    fun arm64SharedObject(h:ByteArray):Boolean {
        if(h.size<64)return false
        // ELF64 little endian, ET_DYN, EM_AARCH64.
        return h[0]==0x7f.toByte()&&h[1]==69.toByte()&&h[2]==76.toByte()&&h[3]==70.toByte()&&
            h[4]==2.toByte()&&h[5]==1.toByte()&&h[6]==1.toByte()&&h[16]==3.toByte()&&h[17]==0.toByte()&&h[18]==183.toByte()&&h[19]==0.toByte()
    }
    fun supported(gpu:String,api:Int,arm64:Boolean,vulkan:Boolean,minApi:Int)=
        HardwarePolicy.family(gpu)==HardwarePolicy.Family.ADRENO&&arm64&&vulkan&&api>=maxOf(29,minApi)
}
