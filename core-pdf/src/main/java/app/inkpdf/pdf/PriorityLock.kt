package app.inkpdf.pdf

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred

/** Order of rendering work: what is on screen goes before everything else. */
enum class Priority { VISIBLE, NEARBY, THUMBNAIL }

/**
 * A lock that hands itself to the most urgent waiter. Cancelling a waiting job removes it from the
 * queue, so pages that scrolled away are never rendered.
 */
class PriorityLock {
    private var held = false
    private val waiting = List(Priority.entries.size) { ArrayDeque<CompletableDeferred<Unit>>() }

    suspend fun <T> withLock(priority: Priority, block: suspend () -> T): T {
        acquire(priority)
        try {
            return block()
        } finally {
            release()
        }
    }

    private suspend fun acquire(priority: Priority) {
        val queue = waiting[priority.ordinal]
        val turn = synchronized(this) {
            if (!held) {
                held = true
                return
            }
            CompletableDeferred<Unit>().also { queue.addLast(it) }
        }
        try {
            turn.await()
        } catch (e: CancellationException) {
            // If it is no longer queued, the lock was already handed over: pass it on.
            val queued = synchronized(this) { queue.remove(turn) }
            if (!queued) release()
            throw e
        }
    }

    private fun release() {
        synchronized(this) {
            val next = waiting.firstNotNullOfOrNull { it.removeFirstOrNull() }
            if (next == null) held = false else next.complete(Unit)
        }
    }
}
