package org.swisseph.data

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpheStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir by lazy { File(folder.root, "ephe") }
    private val old by lazy { folder.newFolder("old") }

    private class Files(val files: Map<String, String>) : BundledFiles {
        override fun names() = files.keys.toList()
        override fun open(name: String): InputStream = files.getValue(name).byteInputStream()
    }

    private fun store(stamp: String = "1", planets: String = "planets") =
        EpheStore(dir, Files(mapOf("sepl_18.se1" to planets, "sefstars.txt" to "stars")), stamp)

    private fun text(name: String) = File(dir, name).readText()

    private fun names() = dir.walkTopDown().filter { it.isFile }.map { it.name }.toSet()

    @Test
    fun `unpacks once`() = runBlocking {
        assertTrue(store().unpack())
        assertEquals("planets", text("sepl_18.se1"))
        assertFalse(store().unpack())
        assertEquals(listOf("sefstars.txt", "sepl_18.se1"), store().list().map { it.path })
        assertTrue(store().list().all { it.bundled })
    }

    @Test
    fun `a cut, a lost or an outdated file is written again`() = runBlocking {
        store().unpack()
        File(dir, "sepl_18.se1").writeText("pla")
        assertTrue(store().unpack())
        assertEquals("planets", text("sepl_18.se1"))
        File(dir, "sefstars.txt").delete()
        assertTrue(store().unpack())
        assertEquals("stars", text("sefstars.txt"))
        assertTrue(store(stamp = "2", planets = "newer").unpack())
        assertEquals("newer", text("sepl_18.se1"))
    }

    @Test
    fun `an interrupted unpacking leaves no half file`() = runBlocking {
        dir.mkdirs()
        File(dir, "sepl_18.se1.part").writeText("pl")
        store().unpack()
        assertEquals(setOf("sepl_18.se1", "sefstars.txt", ".bundled"), names())

        val broken = object : InputStream() {
            var left = 3
            override fun read(): Int = if (left-- > 0) 1 else throw IOException("cable")
        }
        try {
            store().import("se00433s.se1", -1, broken)
            fail()
        } catch (e: IOException) {
            assertEquals(setOf("sepl_18.se1", "sefstars.txt", ".bundled"), names())
        }
    }

    @Test
    fun `the files of the older versions move, the user loses nothing`() = runBlocking {
        store().unpack()
        File(old, "sepl_18.se1").writeText("old copy")
        File(old, "seas_18.se1").writeText("")
        File(old, "de441.eph").writeText("jpl")
        File(old, "ast0").mkdir()
        File(old, "ast0/se00433s.se1").writeText("eros")
        File(old, "mine.txt").writeText("longer than the new one")
        File(dir, "mine.txt").writeText("new")

        assertEquals(emptyList<String>(), store().adopt(old))

        assertEquals("planets", text("sepl_18.se1"))
        assertEquals("jpl", text("de441.eph"))
        assertEquals("eros", text("ast0/se00433s.se1"))
        assertEquals("new", text("mine.txt"))
        assertEquals(listOf("mine.txt"), old.walkTopDown().filter { it.isFile }.map { it.name }.toList())
        assertEquals(emptyList<String>(), store().adopt(null))
    }

    @Test
    fun `an import replaces an imported file but never a built-in one`() = runBlocking {
        store().unpack()
        val put = { name: String, data: String, size: Long ->
            runBlocking { store().import(name, size, ByteArrayInputStream(data.toByteArray())) }
        }
        assertEquals("a.se1", put("a.se1", "one", 3))
        put("a.se1", "two!", -1)
        assertEquals("two!", text("a.se1"))
        for (bad in listOf(Triple("sepl_18.se1", "x", 1L), Triple("b.se1", "cut", 9L), Triple("c.se1", "", -1L))) {
            try {
                put(bad.first, bad.second, bad.third)
                fail(bad.first)
            } catch (_: IOException) {
            }
        }
        assertEquals("planets", text("sepl_18.se1"))
        assertEquals(setOf("sepl_18.se1", "sefstars.txt", ".bundled", "a.se1"), names())
    }

    @Test
    fun `a name from another app cannot leave the folder`() {
        assertEquals("de441.eph", EpheStore.safeName("../../x/de441.eph"))
        assertEquals("b.se1", EpheStore.safeName("C:\\x\\b.se1"))
        for (bad in listOf("", "..", "x/", ".bundled", "a.part", "a\u0000b")) assertNull(bad, EpheStore.safeName(bad))
    }
}
