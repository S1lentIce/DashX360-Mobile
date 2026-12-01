package com.zivvoz.dashx360
/** Explicit routes, no implicit cloud entitlement or unverified native port. */
object ExecutionPolicy{
    enum class Backend{LOCAL_JIT,ORIGINAL_AOT_DEMO,CLOUD_CATALOG}
    fun available(b:Backend,local:Boolean,demo:Boolean)=when(b){Backend.LOCAL_JIT->local;Backend.ORIGINAL_AOT_DEMO->demo;Backend.CLOUD_CATALOG->true}
}
