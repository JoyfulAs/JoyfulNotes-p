package app.inkpdf

import app.inkpdf.pdf.Priority
import app.inkpdf.pdf.PriorityLock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class PriorityLockTest {
    @Test fun urgentWorkGoesFirstAndCancelledWorkIsSkipped() = runBlocking {
        val lock = PriorityLock()
        val order = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        val first = launch { lock.withLock(Priority.VISIBLE) { gate.await() } }
        yield()
        val thumbnail = launch { lock.withLock(Priority.THUMBNAIL) { order += "thumbnail" } }
        val gone = launch { lock.withLock(Priority.VISIBLE) { order += "gone" } }
        val visible = launch { lock.withLock(Priority.VISIBLE) { order += "visible" } }
        yield()
        gone.cancel()
        gate.complete(Unit)
        listOf(first, thumbnail, gone, visible).forEach { it.join() }
        assertEquals(listOf("visible", "thumbnail"), order)
    }
}
