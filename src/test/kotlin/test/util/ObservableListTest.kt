package org.lain.engine.test.util

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.engine.util.ListChange
import org.lain.engine.util.ObservableList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ObservableListTest {
    @Test
    fun `changes describe indices and old values`() {
        val list = ObservableList<Int>()
        val events = mutableListOf<ListChange<Int>>()
        list.subscribe { events += it }
        list.addAll(listOf(1, 2))
        list.add(1, 3)
        assertEquals(3, list.set(1, 4))
        assertEquals(2, list.removeAt(2))
        assertFalse(list.remove(99))
        list.clear()
        list.clear()
        assertEquals(listOf(ListChange.Insert(0, 1), ListChange.Insert(1, 2),
            ListChange.Insert(1, 3), ListChange.Replace(1, 3, 4), ListChange.Remove(2, 2), ListChange.Clear), events)
    }

    @Test
    fun `nested edits are delivered in the same order to all subscribers`() {
        val list = ObservableList<Int>()
        val first = mutableListOf<ListChange<Int>>()
        val second = mutableListOf<ListChange<Int>>()
        list.subscribe { event -> first += event; if (event == ListChange.Insert(0, 1)) list.add(3) }
        list.subscribe { second += it }
        list.addAll(listOf(1, 2))
        assertEquals(first, second)
        assertEquals(listOf(ListChange.Insert(0, 1), ListChange.Insert(1, 2), ListChange.Insert(2, 3)), second)
    }

    @Test
    fun `subscription changes and exceptions do not lose other notifications`() {
        val list = ObservableList<Int>()
        val seen = mutableListOf<ListChange<Int>>()
        val broken = list.subscribe { throw IllegalStateException("listener") }
        val observer = list.subscribe { seen += it }
        assertThrows(IllegalStateException::class.java) { list.add(1) }
        assertEquals(listOf(ListChange.Insert(0, 1)), seen)
        broken.close()
        observer.close()
        observer.close()
        list.add(2)
        assertEquals(1, seen.size)
        assertEquals(listOf(1, 2), list.toList())
    }

    @Test
    fun `concurrent writers can replay events and iteration uses a snapshot`() {
        val list = ObservableList<Int>()
        val replay = mutableListOf<Int>()
        list.subscribe { change ->
            when (change) {
                is ListChange.Insert -> replay.add(change.index, change.item)
                is ListChange.Remove -> assertEquals(change.item, replay.removeAt(change.index))
                is ListChange.Replace -> assertEquals(change.old, replay.set(change.index, change.new))
                ListChange.Clear -> replay.clear()
            }
        }
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val jobs = (0 until 4).map { worker -> pool.submit {
                check(start.await(5, TimeUnit.SECONDS))
                repeat(250) { list.add(worker * 250 + it) }
            } }
            start.countDown()
            jobs.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(1000, list.size)
            assertEquals(list.toList(), replay)
            val iterator = list.iterator()
            list.clear()
            assertEquals(1000, iterator.asSequence().count())
            assertTrue(replay.isEmpty())
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
        }
    }
}
