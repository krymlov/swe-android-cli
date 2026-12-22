package org.swisseph.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** why a file was not taken, for the words of the screen */
enum class StoreProblem { BadName, BuiltIn, NoSpace, Empty, Cut, NotOpened, NotWritten, NotDeleted }

class StoreException(val problem: StoreProblem, message: String) : IOException(message)

/** the files that come with the app */
interface BundledFiles {
    fun names(): List<String>
    fun open(name: String): InputStream
}

class EpheFile(val path: String, val size: Long, val modified: Long, val bundled: Boolean)

/**
 * The folder of ephemeris files. A file appears under its name only when it is complete: it is written to
 * `*.part`, synced and renamed. [swap] runs the rename; the app does it while no `swetest` is running.
 *
 * @param stamp changes with every update of the app: the bundled files are then written again
 */
class EpheStore(
    val dir: File,
    private val bundled: BundledFiles,
    private val stamp: String,
    private val swap: suspend (() -> Unit) -> Unit = { it() },
) {
    private val marker = File(dir, MARKER)
    private val bundledNames by lazy { bundled.names().toSet() }

    /** Puts the bundled files in place. @return true if they had to be written */
    @Throws(IOException::class)
    suspend fun unpack(): Boolean {
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw StoreException(StoreProblem.NotWritten, "Cannot create $dir")
        dir.walkTopDown().filter { it.isFile && it.name.endsWith(PART) }.forEach { it.delete() }
        if (bundledNames.isEmpty()) throw IOException("No ephemeris files in the app")
        if (marker.isFile && marker.readText() == manifest()) return false

        marker.delete()
        for (name in bundledNames) bundled.open(name).use { write(name, it) {} }
        val text = manifest()
        text.byteInputStream().use { write(MARKER, it) {} }
        return true
    }

    /** stamp + the real sizes on disk: a missing or a cut file does not match the marker */
    private fun manifest(): String =
        bundledNames.sorted().joinToString("\n", prefix = "$stamp\n") { "$it ${File(dir, it).length()}" }

    /**
     * Versions up to 20 kept the files in [legacy], on the external storage. What the user has imported there
     * moves here; the old copies of the bundled files go away. An existing file is never replaced.
     *
     * @return what could not be moved, as messages; it stays where it was
     */
    suspend fun adopt(legacy: File?, describe: (IOException) -> String = { it.message ?: it.toString() }, onFile: (String) -> Unit = {}): List<String> {
        val files = legacy?.takeIf { it.isDirectory }?.walkTopDown()?.filter { it.isFile }?.toList().orEmpty()
        val problems = mutableListOf<String>()
        for (file in files) {
            val path = file.relativeTo(legacy!!).invariantSeparatorsPath
            val target = File(dir, path)
            try {
                when {
                    file.length() == 0L || path in bundledNames -> file.delete()
                    target.exists() -> if (target.length() == file.length()) file.delete()
                    else -> {
                        onFile(path)
                        requireSpace(file.length())
                        file.inputStream().use { write(path, it) {} }
                        if (target.length() == file.length()) file.delete()
                    }
                }
            } catch (e: IOException) {
                problems += "$path: ${describe(e)}"
            }
        }
        return problems
    }

    /** Adds a file of the user, replacing an imported one of the same name. @param size -1 if unknown */
    @Throws(IOException::class)
    suspend fun import(displayName: String, size: Long, input: InputStream, onBytes: (Long) -> Unit = {}): String {
        val name = safeName(displayName) ?: throw StoreException(StoreProblem.BadName, "Bad file name: $displayName")
        if (name in bundledNames) throw StoreException(StoreProblem.BuiltIn, "$name is built into the app")
        if (size > 0) requireSpace(size)
        write(name, input, size, onBytes)
        return name
    }

    /** Takes a finished, checked file of the same file system into the folder. */
    @Throws(IOException::class)
    suspend fun place(file: File, path: String) {
        if (path in bundledNames) throw StoreException(StoreProblem.BuiltIn, "$path is built into the app")
        val target = File(dir, path)
        target.parentFile?.mkdirs()
        swap { if (!file.renameTo(target)) throw StoreException(StoreProblem.NotWritten, "Cannot write $target") }
    }

    /** Only what the user has added can go. */
    @Throws(IOException::class)
    suspend fun delete(path: String) {
        if (list().none { it.path == path && !it.bundled }) throw StoreException(StoreProblem.NotDeleted, "Cannot delete $path")
        swap { if (!File(dir, path).delete()) throw StoreException(StoreProblem.NotDeleted, "Cannot delete $path") }
    }

    /** a folder that does not exist yet has no space of its own */
    val free: Long get() = generateSequence(dir) { it.parentFile }.first { it.exists() }.usableSpace

    fun fits(bytes: Long): Boolean = free >= bytes + SPARE_BYTES

    fun list(): List<EpheFile> = dir.walkTopDown()
        .filter { it.isFile && it.name != MARKER && !it.name.endsWith(PART) }
        .map {
            val path = it.relativeTo(dir).invariantSeparatorsPath
            EpheFile(path, it.length(), it.lastModified(), path in bundledNames)
        }
        .sortedBy { it.path }
        .toList()

    private fun requireSpace(bytes: Long) {
        if (!fits(bytes)) throw StoreException(StoreProblem.NoSpace, "Not enough free space")
    }

    private suspend fun write(path: String, input: InputStream, size: Long = -1, onBytes: (Long) -> Unit) {
        val target = File(dir, path)
        val part = File(dir, path + PART)
        part.parentFile?.mkdirs()
        try {
            var total = 0L
            FileOutputStream(part).use { out ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    total += n
                    onBytes(total)
                }
                out.fd.sync()
            }
            if (total == 0L) throw StoreException(StoreProblem.Empty, "$path is empty")
            if (size > 0 && total != size) throw StoreException(StoreProblem.Cut, "$path: $total of $size bytes")
            swap { if (!part.renameTo(target)) throw StoreException(StoreProblem.NotWritten, "Cannot write $target") }
        } finally {
            part.delete()
        }
    }

    companion object {
        private const val MARKER = ".bundled"
        private const val PART = ".part"
        private const val SPARE_BYTES = 8L * 1024 * 1024

        /** the name comes from another app: only its last part, and nothing hidden */
        fun safeName(displayName: String): String? = displayName
            .substringAfterLast('/').substringAfterLast('\\').trim()
            .takeUnless { it.isEmpty() || it.startsWith(".") || it.endsWith(PART) || it.any(Char::isISOControl) }
    }
}
