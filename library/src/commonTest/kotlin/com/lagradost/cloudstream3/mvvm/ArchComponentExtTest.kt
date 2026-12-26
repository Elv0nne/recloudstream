package com.lagradost.cloudstream3.mvvm

import com.lagradost.cloudstream3.runAllAsync
import com.lagradost.cloudstream3.utils.Coroutines.ioWorkSafe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArchComponentExtTest {

    @Test
    fun getStackTracePrettyStripsFullyQualifiedClassNames() {
        val throwable = try {
            throw IllegalStateException("Exception")
        } catch (t: Throwable) {
            t
        }

        val pretty = throwable.getStackTracePretty()

        // Should not contain the fully qualified package/class prefix
        assertFalse(
            pretty.contains("com.lagradost.cloudstream3.mvvm.ArchComponentExtTest"),
            "Expected no fully qualified class names, got:\n$pretty"
        )

        // Should still reference the source file itself
        assertTrue(
            pretty.contains("ArchComponentExtTest.kt"),
            "Expected pretty stack trace to reference a .kt file, got:\n$pretty"
        )
    }

    @Test
    fun safeAsyncRethrowsCancellationException() = runTest {
        assertFailsWith<CancellationException> {
            safeAsync { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun safeAsyncReturnsNullOnNonCancellationException() = runTest {
        val result = safeAsync<String> { throw IllegalStateException("boom") }
        assertNull(result)
    }

    @Test
    fun ioWorkSafeRethrowsCancellationException() = runTest {
        assertFailsWith<CancellationException> {
            Unit.ioWorkSafe { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun ioWorkSafeReturnsNullOnNonCancellationException() = runTest {
        val result = Unit.ioWorkSafe<String, Unit> { throw IllegalStateException("boom") }
        assertNull(result)
    }

    @Test
    fun launchSafePropagatesCancellationWithoutSwallowing() = runTest {
        val cancelledJob = launchSafe {
            throw CancellationException("self-cancel")
        }
        cancelledJob.join()
        assertTrue(cancelledJob.isCancelled, "Expected launchSafe job to end cancelled")

        val failedJob = launchSafe {
            throw IllegalStateException("boom")
        }
        failedJob.join()
        assertFalse(failedJob.isCancelled, "Expected non-cancellation exception to be caught by launchSafe")
    }

    @Test
    fun runAllAsyncRethrowsCancellationException() = runTest {
        assertFailsWith<CancellationException> {
            runAllAsync<String>({ throw CancellationException("cancelled") })
        }
    }

    @Test
    fun runAllAsyncReturnsNullForFailingBranchWithoutCancellingSiblings() = runTest {
        val results = runAllAsync(
            { throw IllegalStateException("boom") },
            { "ok" },
        )
        assertEquals(listOf(null, "ok"), results)
    }
}
