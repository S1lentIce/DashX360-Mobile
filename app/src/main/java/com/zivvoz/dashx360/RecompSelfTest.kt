package com.zivvoz.dashx360

/** Executes only the built-in synthetic fixture. No user files or downloaded code. */
object RecompSelfTest {
    private external fun runNative():Int
    fun execute():String=runCatching{
        require(android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")){"ARM64 required"}
        System.loadLibrary("dash_recomp_test")
        val status=runNative()
        if(status==0)"PASS: PPC loop, memory, endian and execution bounds" else "FAIL: native test status "+status
    }.getOrElse{"Unavailable: "+(it.message?:"Native test unavailable")}
}
