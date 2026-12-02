package com.zivvoz.dashx360
import org.junit.Test
import org.junit.Assert.*
class BackupPolicyTest{
    @Test fun paths(){
        listOf("local/profile-picture.img","local/covers/game.img","local/sona-avatar.manifest","external/compose/content/0000000000000000/title/save","external/virtual-discs/00000000-0000-0000-0000-000000000000.iso").forEach{assertTrue(it,BackupPolicy.allowedPath(it))}
        listOf("../x","local/../x","local/covers/../../x","local/covers//x","/local/profile-picture.img","local/covers/a\\b","local/sona-licence.json","external/compose/cache/shader","external/compose/xenia-canary.config.toml","external/virtual-discs/app.apk","external/virtual-discs/a/b.iso").forEach{assertFalse(it,BackupPolicy.allowedPath(it))}
    }
    @Test fun settings(){
        assertTrue(BackupPolicy.allowedKey("upstream","gamertag"))
        assertFalse(BackupPolicy.allowedKey("upstream","startup_pending"))
        assertFalse(BackupPolicy.allowedKey("xbox_auth_config","client_id"))
        assertFalse(BackupPolicy.allowedKey("upstream","access_token"))
        assertFalse(BackupPolicy.discId("../game.iso"))
        assertEquals("i",BackupPolicy.typeFor("emu_settings","00000000-0000-0000-0000-000000000000.iso.limit"))
        assertNull(BackupPolicy.typeFor("upstream","unknown"))
    }
}
