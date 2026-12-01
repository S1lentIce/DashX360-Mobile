package com.zivvoz.dashx360
import org.junit.Test
import org.junit.Assert.*
class ExecutionPolicyTest{
    @Test fun explicitRoutes(){assertFalse(ExecutionPolicy.available(ExecutionPolicy.Backend.LOCAL_JIT,false,true));assertFalse(ExecutionPolicy.available(ExecutionPolicy.Backend.ORIGINAL_AOT_DEMO,true,false));assertTrue(ExecutionPolicy.available(ExecutionPolicy.Backend.CLOUD_CATALOG,false,false))}
}
