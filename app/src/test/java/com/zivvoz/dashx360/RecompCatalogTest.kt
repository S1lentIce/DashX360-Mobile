package com.zivvoz.dashx360
import org.junit.Test
import org.junit.Assert.*
class RecompCatalogTest{
    @Test fun pinnedCatalog(){
        val all=RecompCatalog.entries
        assertEquals(13,all.size)
        assertEquals(all.size,all.map{it.repo}.distinct().size)
        all.forEach{e->assertTrue(e.sha.matches(Regex("[a-f0-9]{64}")));assertTrue(e.bytes in 1..250_000_000);assertTrue(e.apk.endsWith(".apk"));assertTrue(e.url.startsWith("https://github.com/"));assertTrue(e.minApi>=29)}
        assertEquals("Xbox",all.first().platform)
        assertTrue(all.first().assets.contains("not Xbox 360"))
    }
    @Test fun filtering(){
        assertTrue(RecompCatalog.filter(platform="Xbox").all{it.platform=="Xbox"})
        assertTrue(RecompCatalog.filter(genre="Racing").size>=2)
        assertEquals(1,RecompCatalog.filter(query="Zandatsu").size)
        assertTrue(RecompCatalog.filter(platform="PS4").isEmpty())
    }
}
