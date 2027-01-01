package de.gu471.yashelf

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class DataFolderTest {
    private val o = createTempDirectory("folder").toFile(); @AfterTest fun removed() { o.setWritable(true); o.deleteRecursively() }
    private fun file(p: String, t: String) = File(o, p).apply { parentFile.mkdirs(); writeText(t) }

    @Test fun detectTarget() { assertEquals(File(o, "new"), DataFolder.target(" ~/new ", o)); assertFailsWith<IOException> { DataFolder.target("new", o) }; assertFailsWith<IOException> { DataFolder.target(file("d", "x").path, o) }
        file("voll/brief.txt", "x"); assertEquals(File(o, "voll/YAShelf"), DataFolder.target("${o.path}/voll", o)); file("alt/packages/pc-1-2.jsonl", "x"); file("alt/brief.txt", "x"); assertEquals(File(o, "alt"), DataFolder.target("${o.path}/alt", o)); assertTrue(DataFolder.hasData(File(o, "alt"))) }

    @Test fun copyWithoutLoss() { file("a/packages/pc-1-2.jsonl", "eins"); file("a/cover/b-1.jpg", "bild"); file("a/packages/.pc-3-4.jsonl.tmp", "halb"); file("b/packages/handy-1-1.jsonl", "zwei"); val a = File(o, "a"); val b = File(o, "b")
        assertEquals(2, DataFolder.copyData(a, b)); assertEquals(setOf("pc-1-2.jsonl", "handy-1-1.jsonl"), File(b, "packages").list()!!.toSet()); assertEquals("bild", File(b, "cover/b-1.jpg").readText()); assertEquals("eins", File(a, "packages/pc-1-2.jsonl").readText()); assertEquals(0, DataFolder.copyData(a, b)); assertEquals(0, DataFolder.copyData(a, a)) }
    @Test fun foreignCollectionTypeStaysUntouched() { file("a/packages/pc-1-2.jsonl", "eins"); file("a/cover/b-1.jpg", "bild"); file("b/packages/pc-1-2.jsonl", "ganz anders"); assertFailsWith<IOException> { DataFolder.copyData(File(o, "a"), File(o, "b")) }; assertEquals("ganz anders", File(o, "b/packages/pc-1-2.jsonl").readText()); assertFalse(File(o, "b/cover/b-1.jpg").exists()) }
    @Test fun notWritable() { val z = File(o, "zu").apply { mkdirs(); setWritable(false) }; if (!z.canWrite()) assertFailsWith<IOException> { DataFolder.createEntry(z) }; z.setWritable(true) }

    @Test fun settingsPersist() { val f = File(o, "l/settings.tsv"); Settings(f).apply { assertNull(get("a")); assign("a" to "1", "b" to "x = y") }; Settings(f).apply { assertEquals("x = y", get("b")); assign("a" to "2") }; assertEquals("2", Settings(f)["a"]); assertEquals("x = y", Settings(f)["b"]) }
}
