package com.zivvoz.dashx360
import org.junit.Test
import org.junit.Assert.*
class RecompRequirementsTest{
    @Test fun allGuides(){RecompCatalog.entries.forEach{val g=RecompRequirements.forEntry(it);assertTrue(g.files.isNotBlank());assertTrue(g.setup.isNotBlank());assertTrue(g.storage.isNotBlank());assertTrue(g.optional.isNotBlank())}}
    @Test fun mostWanted(){val e=RecompCatalog.entries.first();val g=RecompRequirements.forEntry(e);assertTrue(g.files.contains("Black Edition USA"));assertTrue(g.files.contains("default.xbe"));assertTrue(g.storage.contains("4 GB"));assertTrue(RecompRequirements.stage(e).contains("not declared"))}
    @Test fun maturity(){val alpha=RecompCatalog.entries.first{it.stage=="Alpha"};assertEquals("Alpha",RecompRequirements.stage(alpha))}
}
