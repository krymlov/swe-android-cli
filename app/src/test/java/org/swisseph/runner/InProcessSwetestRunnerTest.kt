package org.swisseph.runner

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InProcessSwetestRunnerTest {

    @Test
    fun `every call runs alone, on one thread, also after a failure`() = runBlocking {
        val threads = CopyOnWriteArrayList<Thread>()
        val inside = AtomicInteger()
        val runner = InProcessSwetestRunner { args ->
            threads += Thread.currentThread()
            assertEquals(1, inside.incrementAndGet())
            Thread.sleep(5)
            inside.decrementAndGet()
            if (args[0] == "bad") throw IllegalStateException("bad")
            byteArrayOf(0)
        }
        val failures = (1..20).map {
            async { runCatching { runner.run(listOf(if (it % 5 == 0) "bad" else "ok")) }.isFailure }
        }.awaitAll().count { it }
        runner.exclusive { threads += Thread.currentThread() }

        assertEquals(4, failures)
        assertEquals(21, threads.size)
        assertEquals(1, threads.toSet().size)
        assertEquals("swetest", threads.first().name)
    }

    @Test
    fun `the first byte is the exit code, the rest is UTF-8`() = runBlocking {
        val result = InProcessSwetestRunner { byteArrayOf(1) + "Δ°".toByteArray() }.run(emptyList())
        assertEquals(1, result.exitCode)
        assertEquals("Δ°", result.text)
        assertTrue(result.millis >= 0)
    }
}
