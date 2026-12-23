package org.swisseph.data

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The downloads against a small server of its own, which can cut the line, lie and lose files. */
class EpheDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir by lazy { File(folder.root, "ephe") }
    private val parts by lazy { File(folder.root, "parts") }
    private val store by lazy {
        EpheStore(dir, object : BundledFiles {
            override fun names() = listOf("sepl_18.se1")
            override fun open(name: String): InputStream = ByteArrayInputStream(byteArrayOf(1))
        }, "1")
    }
    private val server = Server()
    private val loader by lazy { EpheDownloader(store, parts) { URL(it).openConnection() as HttpURLConnection } }

    private val data = ByteArray(300_000) { (it * 31 % 251).toByte() }

    private fun sum(b: ByteArray) = MessageDigest.getInstance("SHA-1").digest("blob ${b.size}\u0000".toByteArray() + b)
        .joinToString("") { "%02x".format(it) }

    private fun file(size: Long = data.size.toLong(), sha1: String? = sum(data), path: String = "sat/sepm9401.se1") =
        CatalogFile(path, size, sha1, "http://127.0.0.1:${server.port}/x")

    private fun problem(f: CatalogFile): DownloadProblem = try {
        runBlocking { loader.fetch(f) }
        throw AssertionError("no failure")
    } catch (e: DownloadException) {
        e.problem
    }

    private fun left() = parts.listFiles().orEmpty().map { it.name }.sorted()

    @After
    fun stop() = server.close()

    @Test
    fun `a file arrives under its path and leaves nothing behind`() = runBlocking {
        server.body = data
        var seen = -1L
        loader.fetch(file()) { seen = it }
        assertArrayEquals(data, File(dir, "sat/sepm9401.se1").readBytes())
        assertEquals(data.size.toLong(), seen)
        assertEquals(emptyList<String>(), left())
        assertTrue(server.requests.single().let { "identity" in it && "SwissEph-CLI" in it })
    }

    @Test
    fun `a cut line leaves the part, the next call asks only for the rest`() = runBlocking {
        server.body = data
        server.cutAt = 100_000
        assertEquals(DownloadProblem.Network, problem(file()))
        assertFalse(File(dir, "sat/sepm9401.se1").exists())
        val have = loader.arrived("sat/sepm9401.se1")
        assertTrue("$have", have in 1..100_000)
        server.cutAt = null
        loader.fetch(file())
        assertTrue(server.requests.last().contains("Range: bytes=$have-"))
        assertTrue(server.requests.last().contains("If-Range: \"1\""))
        assertArrayEquals(data, File(dir, "sat/sepm9401.se1").readBytes())
    }

    @Test
    fun `a file that has changed on the server meanwhile starts anew`() = runBlocking {
        val old = "SWISSEPH  3\nse00433s.se1\nold\n".toByteArray() + data
        val new = "SWISSEPH  3\nse00433s.se1\nnew\n".toByteArray() + data.reversedArray()
        val eros = file(old.size.toLong(), null, "ast0/se00433s.se1")
        server.body = old
        server.cutAt = 50_000
        assertEquals(DownloadProblem.Network, problem(eros))
        server.body = new
        server.etag = "\"2\""
        server.cutAt = null
        loader.fetch(eros)
        assertArrayEquals(new, File(dir, "ast0/se00433s.se1").readBytes())
    }

    @Test
    fun `a wrong sum, size or header never reaches the folder`() {
        server.body = data
        assertEquals(DownloadProblem.Damaged, problem(file(sha1 = sum(data.reversedArray()))))
        assertEquals(DownloadProblem.Damaged, problem(file(size = data.size + 1L)))
        // no sum: the header must name the file
        assertEquals(DownloadProblem.Damaged, problem(file(sha1 = null, path = "ast0/se00433s.se1")))
        server.body = "SWISSEPH  3\nse00434s.se1\nx\n".toByteArray()
        assertEquals(DownloadProblem.Damaged, problem(file(server.body.size.toLong(), null, "ast0/se00433s.se1")))
        assertEquals(emptyList<EpheFile>(), store.list())
        assertEquals(emptyList<String>(), left())
    }

    @Test
    fun `no file, a broken server, no network, no space`() {
        server.code = 404
        assertEquals(DownloadProblem.NotFound, problem(file()))
        server.code = 503
        assertEquals(DownloadProblem.Server, problem(file()))
        server.code = 200
        dir.mkdirs()
        val asked = server.requests.size
        assertEquals(DownloadProblem.NoSpace, problem(file(size = Long.MAX_VALUE / 4)))
        assertEquals("the space is checked before the server is asked", asked, server.requests.size)
        val gone = file()
        server.close()
        assertEquals(DownloadProblem.Network, problem(gone))
    }

    /** 23.12.2026: every refusal of the storage was "not enough free space", or even "no connection" */
    @Test
    fun `a file that cannot be written is not a lack of space or of a network`() {
        server.body = data
        // a folder stands where the file has to go, then where its part has to go
        File(dir, "sat/sepm9401.se1/x").mkdirs()
        assertEquals(DownloadProblem.NotWritten, problem(file()))
        File(dir, "sat").deleteRecursively()
        parts.deleteRecursively()
        File(parts, "sat+sepm9401.se1/x").mkdirs()
        assertEquals(DownloadProblem.NotWritten, problem(file()))
        // a file instead of the folder of the parts
        parts.deleteRecursively()
        parts.writeText("x")
        assertEquals(DownloadProblem.NotWritten, problem(file()))
        // the network is not blamed on the storage, a full storage is still told from the rest
        assertEquals(DownloadProblem.NoSpace, loader.refused("write failed: ENOSPC (No space left on device)").problem)
        assertEquals(DownloadProblem.NotWritten, loader.refused("write failed: EIO (I/O error)").problem)
    }

    @Test
    fun `a cancelled download stops, its part goes when the user gives up`() = runBlocking {
        server.body = data
        server.slow = true
        val started = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.IO) { loader.fetch(file()) { if (it > 0) started.complete(Unit) } }
        started.await()
        job.cancelAndJoin()
        assertTrue(loader.arrived("sat/sepm9401.se1") in 1 until data.size)
        assertEquals(emptyList<EpheFile>(), store.list())
        loader.discard("sat/sepm9401.se1")
        assertEquals(emptyList<String>(), left())
    }

    @Test
    fun `the size of an asteroid comes from the server`() = runBlocking {
        server.body = data
        assertEquals(data.size.toLong(), loader.sized(file(size = -1)).size)
        assertTrue(server.requests.single().startsWith("HEAD "))
    }

    @Test
    fun `only added files can be deleted`() = runBlocking {
        store.unpack()
        server.body = data
        loader.fetch(file())
        store.delete("sat/sepm9401.se1")
        assertEquals(listOf("sepl_18.se1"), store.list().map { it.path })
        for (bad in listOf("sepl_18.se1", "../parts", ".bundled", "none")) {
            try {
                store.delete(bad)
                fail(bad)
            } catch (_: java.io.IOException) {
            }
        }
    }

    @Test
    fun `the catalogue names what the rules ask for`() {
        assertEquals(161, EpheCatalog.files.size)
        assertEquals(EpheCatalog.files.size, EpheCatalog.files.map { it.name }.toSet().size)
        EpheCatalog.files.forEach {
            assertTrue(it.path, it.size > 800 && it.sha1!!.length == 40 && it.url.startsWith("https://"))
        }
        assertEquals(
            listOf("seas_12.se1", "semo_12.se1", "sepl_12.se1"),
            EpheCatalog.blocks.single { it.start == 1200 }.files.map { it.name }.sorted(),
        )
        assertEquals(-13200, EpheCatalog.blocks.first().start)
        assertEquals(17399, EpheCatalog.blocks.last().end)
        assertEquals("sat/sepm9401.se1", EpheCatalog.find("sepm9401.se1")!!.path)
        assertEquals("https://ephe.scryr.io/ephe/ast0/se00433s.se1", EpheCatalog.find("se00433s.se1")!!.url)
        assertEquals("ast136/s136199.se1", EpheCatalog.find("s136199.se1")!!.path)
        assertNotNull(EpheCatalog.find("de440.eph"))
        for (no in listOf("de441.eph", "se433s.se1", "sepl_18.se1", "se136199s.se1", "../x")) assertNull(no, EpheCatalog.find(no))
    }

    private class Server : AutoCloseable {
        private val socket = ServerSocket(0)
        val port get() = socket.localPort
        val requests = java.util.concurrent.CopyOnWriteArrayList<String>()
        @Volatile var body = ByteArray(0)
        @Volatile var etag = "\"1\""
        @Volatile var code = 200
        @Volatile var cutAt: Int? = null
        @Volatile var slow = false

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) runCatching { socket.accept().use(::answer) }
            }
        }

        private fun answer(s: Socket) {
            val input = s.getInputStream().bufferedReader()
            val request = generateSequence { input.readLine()?.takeIf { it.isNotEmpty() } }.joinToString("\n")
            requests += request
            val out = s.getOutputStream()
            if (code != 200) {
                out.write("HTTP/1.1 $code X\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                return
            }
            val from = Regex("Range: bytes=(\\d+)-").find(request)?.groupValues?.get(1)?.toInt()
                ?.takeIf { "If-Range" !in request || "If-Range: $etag" in request }
            val start = from ?: 0
            val status = if (from == null) "200 OK" else "206 Partial"
            val range = if (from == null) "" else "Content-Range: bytes $from-${body.size - 1}/${body.size}\r\n"
            out.write(
                "HTTP/1.1 $status\r\nContent-Length: ${body.size - start}\r\nETag: $etag\r\n${range}Connection: close\r\n\r\n".toByteArray(),
            )
            if (request.startsWith("HEAD")) return
            val end = cutAt ?: body.size
            if (!slow) out.write(body, start, end - start) else {
                for (i in start until end step 10_000) {
                    out.write(body, i, minOf(10_000, end - i))
                    out.flush()
                    Thread.sleep(50)
                }
            }
            out.flush()
        }

        override fun close() = socket.close()
    }
}
