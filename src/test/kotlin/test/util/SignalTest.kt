package org.lain.engine.test.util

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.engine.util.SignalImpl

class SignalTest {
    @Test
    fun `nested notifications follow the complete batch`() {
        val signal = SignalImpl<Int>()
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        signal.subscribe { first += it; if (it == 1) signal.notifyObservers(3) }
        signal.subscribe { second += it }
        signal.notifyBatch(listOf(1, 2))
        assertEquals(listOf(1, 2, 3), first)
        assertEquals(first, second)
    }

    @Test
    fun `new subscribers do not receive events already queued`() {
        val signal = SignalImpl<Int>()
        val seen = mutableListOf<Int>()
        signal.subscribe { if (it == 1) signal.subscribe { value -> seen += value } }
        signal.notifyBatch(listOf(1, 2))
        signal.notifyObservers(3)
        assertEquals(listOf(3), seen)
    }

    @Test
    fun `closing a subscription prevents its remaining callbacks`() {
        val signal = SignalImpl<Int>()
        val seen = mutableListOf<Int>()
        lateinit var close: () -> Unit
        signal.subscribe { close() }
        val subscription = signal.subscribe { seen += it }
        close = { subscription.close() }
        signal.notifyBatch(listOf(1, 2))
        subscription.close()
        assertTrue(seen.isEmpty())
    }

    @Test
    fun `listener failures are reported after all queued notifications`() {
        val signal = SignalImpl<Int>()
        val seen = mutableListOf<Int>()
        signal.subscribe { throw IllegalStateException("$it") }
        signal.subscribe { seen += it }
        val failure = assertThrows(IllegalStateException::class.java) { signal.notifyBatch(listOf(1, 2)) }
        assertEquals(listOf(1, 2), seen)
        assertEquals("1", failure.message)
        assertEquals("2", failure.suppressed.single().message)
    }
}
