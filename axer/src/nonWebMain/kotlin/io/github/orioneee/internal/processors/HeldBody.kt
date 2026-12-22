package io.github.orioneee.internal.processors

import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal expect val heldBodiesLimit: Long

private const val SMALL_BODY = 64L * 1024

@OptIn(ExperimentalAtomicApi::class)
private val heldInTotal = AtomicLong(0)

@OptIn(ExperimentalAtomicApi::class)
internal class HeldBody {
    private val held = AtomicLong(0)

    fun fits(size: Long, expected: Long = 0): Boolean {
        val own = held.load()
        val more = maxOf(size, expected) - own
        if (size <= own) return true
        val limit = if (own + more <= SMALL_BODY) heldBodiesLimit * 5 / 4 else heldBodiesLimit
        while (true) {
            val total = heldInTotal.load()
            if (total - own >= limit) return false
            if (heldInTotal.compareAndSet(total, total + more)) break
        }
        held.addAndFetch(more)
        return true
    }

    fun release() {
        heldInTotal.addAndFetch(-held.exchange(0))
    }
}
