package org.swisseph.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** @param again worth another try without the user */
enum class DownloadProblem(val again: Boolean) {
    Network(true), Server(true), NotFound(false), NoSpace(false), Damaged(false), NotWritten(false)
}

class DownloadException(val problem: DownloadProblem, message: String) : IOException("$problem: $message")

/**
 * Downloads into [parts], beside the folder of ephemeris files, and moves a file there only when it is whole and
 * its sum is right. What has arrived stays after an interruption, and the next call asks only for the rest.
 */
class EpheDownloader(
    private val store: EpheStore,
    private val parts: File,
    private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
) {
    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun lock(path: String) = locks.getOrPut(path) { Mutex() }
    private fun part(path: String) = File(parts, path.replace('/', '+'))
    private fun tag(path: String) = File(parts, path.replace('/', '+') + ".etag")

    /** what has already arrived */
    fun arrived(path: String): Long = part(path).length()

    /** asks the server for a size the catalogue does not know */
    suspend fun sized(file: CatalogFile): CatalogFile = if (file.size > 0) file else withContext(Dispatchers.IO) {
        network {
            val c = open(file.url)
            try {
                c.requestMethod = "HEAD"
                check(c.responseCode, HttpURLConnection.HTTP_OK)
                val size = c.getHeaderFieldLong("Content-Length", -1)
                if (size <= 0) throw DownloadException(DownloadProblem.Server, "no size")
                file.copy(size = size)
            } finally {
                c.disconnect()
            }
        }
    }

    /** @param file with a known size */
    @Throws(IOException::class)
    suspend fun fetch(file: CatalogFile, onBytes: suspend (Long) -> Unit = {}) = lock(file.path).withLock {
        withContext(Dispatchers.IO) {
            val part = part(file.path)
            if (!parts.isDirectory && !parts.mkdirs() && !parts.isDirectory) throw refused("$parts")
            if (part.length() > file.size) forget(file.path)
            if (part.length() < file.size) receive(file, part, onBytes)
            if (!disk { whole(file, part) }) {
                forget(file.path)
                throw DownloadException(DownloadProblem.Damaged, file.path)
            }
            disk { store.place(part, file.path) }
            forget(file.path)
        }
    }

    /** the user gave up: waits until the running download has noticed it, then frees the space */
    suspend fun discard(path: String) = lock(path).withLock { withContext(Dispatchers.IO) { forget(path) } }

    /** remains of downloads nobody came back to */
    fun clean(olderThan: Long) {
        parts.listFiles()?.filter { it.lastModified() < olderThan }?.forEach { it.delete() }
    }

    private fun forget(path: String) {
        part(path).delete()
        tag(path).delete()
    }

    private fun open(url: String) = connect(url).apply {
        connectTimeout = TIMEOUT
        readTimeout = TIMEOUT
        // the file as it is, or neither its size nor a resumed part would fit
        setRequestProperty("Accept-Encoding", "identity")
        // the default one names the model of the device
        setRequestProperty("User-Agent", "SwissEph-CLI")
    }

    private fun check(code: Int, vararg good: Int) {
        if (code in good) return
        val missing = code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE
        throw DownloadException(if (missing) DownloadProblem.NotFound else DownloadProblem.Server, "HTTP $code")
    }

    private suspend fun receive(file: CatalogFile, part: File, onBytes: suspend (Long) -> Unit) {
        val tag = tag(file.path)
        val known = tag.takeIf { it.isFile }?.readText()
        // without a sum only the server can tell that the rest belongs to the same file
        if (file.sha1 == null && known == null) part.delete()
        val have = part.length()
        if (!store.fits(file.size - have)) throw DownloadException(DownloadProblem.NoSpace, "${file.size - have} bytes")
        network {
            val c = open(file.url)
            try {
                if (have > 0) {
                    c.setRequestProperty("Range", "bytes=$have-")
                    if (known != null) c.setRequestProperty("If-Range", known)
                }
                val code = c.responseCode
                if (code == HTTP_RANGE) forget(file.path)
                check(code, HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL)
                val resumed = code == HttpURLConnection.HTTP_PARTIAL
                if (resumed && c.getHeaderField("Content-Range")?.startsWith("bytes $have-") != true) {
                    forget(file.path)
                    throw DownloadException(DownloadProblem.Server, "Content-Range")
                }
                val left = c.getHeaderFieldLong("Content-Length", -1)
                val start = if (resumed) have else 0
                if (left >= 0 && start + left != file.size) {
                    forget(file.path)
                    throw DownloadException(DownloadProblem.Damaged, "${start + left} of ${file.size} bytes")
                }
                c.getHeaderField("ETag")?.takeUnless { it.startsWith("W/") }.let { if (it != null) disk { tag.writeText(it) } else tag.delete() }
                c.inputStream.use { copy(it, part, start, file.size, onBytes) }
            } finally {
                c.disconnect()
            }
        }
    }

    private suspend fun copy(input: InputStream, part: File, start: Long, size: Long, onBytes: suspend (Long) -> Unit) {
        var total = start
        onBytes(total)
        disk { FileOutputStream(part, start > 0) }.use { out ->
            val buffer = ByteArray(1 shl 16)
            while (total < size) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), size - total).toInt())
                if (n < 0) throw IOException("$total of $size bytes")
                disk {
                    out.write(buffer, 0, n)
                }
                total += n
                onBytes(total)
            }
            disk { out.fd.sync() }
        }
    }

    private inline fun <T> disk(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw refused(e.message ?: e.toString())
    }

    /** the storage said no: for want of space, if the system says so or little is left, else for a reason of its own */
    internal fun refused(message: String): DownloadException {
        val full = NO_SPACE.any { it in message } || !store.fits(0)
        return DownloadException(if (full) DownloadProblem.NoSpace else DownloadProblem.NotWritten, message)
    }

    private inline fun <T> network(block: () -> T): T = try {
        block()
    } catch (e: DownloadException) {
        throw e
    } catch (e: IOException) {
        throw DownloadException(DownloadProblem.Network, e.message ?: e.toString())
    }

    private fun whole(file: CatalogFile, part: File): Boolean {
        if (part.length() != file.size) return false
        if (file.sha1 == null) return headed(file.name, part)
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${file.size}\u0000".toByteArray())
        part.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == file.sha1
    }

    /** a file of Swiss Ephemeris says what it is and its own name in the first two lines */
    private fun headed(name: String, part: File): Boolean {
        val head = ByteArray(64)
        val n = part.inputStream().use { it.read(head) }
        val lines = String(head, 0, maxOf(n, 0), Charsets.ISO_8859_1).split('\n')
        return lines.size > 2 && lines[0].startsWith("SWISSEPH") && lines[1].trim() == name
    }

    private companion object {
        const val TIMEOUT = 20_000
        const val HTTP_RANGE = 416

        /** Android names the code (EDQUOT: the share of the app is used up), a JVM only says it in words */
        val NO_SPACE = listOf("ENOSPC", "EDQUOT", "No space left")
    }
}
