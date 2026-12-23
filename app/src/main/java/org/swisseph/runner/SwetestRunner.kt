package org.swisseph.runner

import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import swisseph.SwissephTest

class SwetestResult(val exitCode: Int, val text: String, val millis: Long)

/** Runs `swetest`. An interface, so that a separate process can take over later (ARCHITECTURE, 5.3). */
interface SwetestRunner {
    /** @param args the options, without the program name; calls wait for each other in a queue */
    suspend fun run(args: List<String>): SwetestResult

    /** runs [block] when no `swetest` is running: the library holds no ephemeris file open then */
    suspend fun <T> exclusive(block: () -> T): T
}

/**
 * All calls go through ONE thread that lives as long as the process: the state of the Swiss Ephemeris belongs
 * to the thread and the buffers of the bridge are global. `limitedParallelism(1)` would keep the order, but
 * not the thread.
 */
class InProcessSwetestRunner(
    private val native: (Array<String>) -> ByteArray = { SwissephTest.run(it) },
) : SwetestRunner {

    private val dispatcher = Executors.newSingleThreadExecutor { task ->
        // the C code was written for a main thread: give it the same 8 MB of stack
        Thread(null, task, "swetest", STACK_BYTES).apply { isDaemon = true }
    }.asCoroutineDispatcher()

    override suspend fun run(args: List<String>): SwetestResult = withContext(dispatcher) {
        val start = System.nanoTime()
        folderOf(args)?.let(native)
        val bytes = native(args.toTypedArray())
        SwetestResult(
            exitCode = bytes[0].toInt(),
            text = String(bytes, 1, bytes.size - 1, Charsets.UTF_8),
            millis = (System.nanoTime() - start) / 1_000_000,
        )
    }

    override suspend fun <T> exclusive(block: () -> T): T = withContext(dispatcher) { block() }

    /**
     * `swetest -emos` does not tell the library the folder of the files, and the library keeps the one of the command
     * before: asteroids, moons and most stars were computed after a command with `-eswe` and were an error without it.
     * The table of delta T is even read only once, by the first command. This short command sets the folder, so that
     * the result does not depend on what was run before.
     */
    private fun folderOf(args: List<String>): Array<String>? =
        args.lastOrNull { it.startsWith("-edir") }?.takeIf { "-emos" in args }?.let { arrayOf("-eswe", it, "-b1.1.2000", "-p0", "-head") }

    private companion object {
        const val STACK_BYTES = 8L * 1024 * 1024
    }
}
