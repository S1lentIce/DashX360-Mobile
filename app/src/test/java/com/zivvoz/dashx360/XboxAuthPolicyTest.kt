package com.zivvoz.dashx360
import org.junit.Test
import org.junit.Assert.*
class XboxAuthPolicyTest {
    @Test fun clientId(){assertTrue(XboxAuthPolicy.clientId("00001111-aaaa-2222-bbbb-3333cccc4444"));assertFalse(XboxAuthPolicy.clientId("secret"));assertFalse(XboxAuthPolicy.clientId("00001111-aaaa-2222-bbbb-3333cccc4444?x=1"))}
    @Test fun safeErrors(){assertEquals("invalid_client",XboxAuthPolicy.errorCode("invalid_client"));assertEquals("request_failed",XboxAuthPolicy.errorCode("token: secret"));assertTrue(XboxAuthPolicy.pending("authorization_pending"));assertTrue(XboxAuthPolicy.pending("slow_down"));assertFalse(XboxAuthPolicy.pending("authorization_declined"))}
}
