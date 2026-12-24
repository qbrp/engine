package org.lain.engine.test.util

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.engine.util.IndexedMap
import org.lain.engine.util.ObservableIndexedMap
import org.lain.engine.util.IndexedMapChange
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class IndexedMapTest {
    @Test
    fun `replacement preserves position and integer keys are independent of indices`() {
        val map = IndexedMap(linkedMapOf(42 to "a", 7 to "b"))
        assertEquals("a", map[42])
        assertEquals("a", map.valueAt(0))
        assertEquals("a", map.put(42, "new"))
        assertEquals(0, map.indexOfKey(42))
        assertEquals(listOf("new", "b"), map.toList())
        assertEquals(mapOf(42 to "new", 7 to "b"), map)
        assertEquals(map.toMap().entries, map.entries)
        assertEquals(map.toMap().hashCode(), map.hashCode())
    }

    @Test
    fun `insertion and removal maintain dense indices and reject duplicates`() {
        val map = IndexedMap(linkedMapOf("a" to 1, "c" to 3))
        map.insert(1, "b", 2)
        assertEquals(listOf("a", "b", "c"), map.keys.toList())
        assertThrows(IllegalArgumentException::class.java) { map.insert(0, "b", 9) }
        assertThrows(IndexOutOfBoundsException::class.java) { map.insert(9, "d", 4) }
        assertEquals(-1, map.indexOfKey("d"))
        assertEquals(2, map.remove("b"))
        assertEquals(1, map.indexOfKey("c"))
        assertEquals(1, map.removeAt(0))
        assertEquals("c", map.keyAt(0))
        assertEquals(-1, map.indexOfKey("a"))
        map.clear()
        map["new"] = 5
        assertEquals(0, map.indexOfKey("new"))
    }

    @Test
    fun `null keys and values and detached snapshots are supported`() {
        val map = ObservableIndexedMap<String?, Int?>(linkedMapOf(null to null))
        val oldEntry = map.entryAt(0)
        val entries = map.entries
        val values = map.toList()
        map.putAll(map)
        map[null] = 3
        assertNull(oldEntry.value)
        assertNull(entries.single().value)
        assertEquals(listOf<Int?>(null), values)
        assertEquals(3, map.remove(null))
        assertEquals(-1, map.indexOfKey(null))
    }

    @Test
    fun `events include the index at the time of each change and preserve nested ordering`() {
        val map = ObservableIndexedMap<String, Int>()
        val first = mutableListOf<IndexedMapChange<String, Int>>()
        val second = mutableListOf<IndexedMapChange<String, Int>>()
        map.subscribe { first += it; if (it == IndexedMapChange.Insert(0, "a", 1)) map["c"] = 3 }
        map.subscribe { second += it }
        map.putAll(linkedMapOf("a" to 1, "b" to 2))
        map["a"] = 4
        map.removeAt(1)
        map.clear()
        map.clear()
        assertEquals(listOf(IndexedMapChange.Insert(0, "a", 1), IndexedMapChange.Insert(1, "b", 2),
            IndexedMapChange.Insert(2, "c", 3), IndexedMapChange.Replace(0, "a", 1, 4),
            IndexedMapChange.Remove(1, "b", 2), IndexedMapChange.Clear), first)
        assertEquals(first, second)
    }

    @Test
    fun `concurrent changes are replayable by index and key`() {
        val map = ObservableIndexedMap<Int, Int>()
        val replay = IndexedMap<Int, Int>()
        map.subscribe { event ->
            when (event) {
                is IndexedMapChange.Insert -> replay.insert(event.index, event.key, event.value)
                is IndexedMapChange.Replace -> {
                    assertEquals(event.index, replay.indexOfKey(event.key))
                    assertEquals(event.old, replay.put(event.key, event.new))
                }
                is IndexedMapChange.Remove -> {
                    assertEquals(event.key, replay.keyAt(event.index))
                    assertEquals(event.value, replay.removeAt(event.index))
                }
                IndexedMapChange.Clear -> replay.clear()
            }
        }
        val pool = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        try {
            val jobs = (0 until 4).map { worker -> pool.submit {
                check(start.await(5, TimeUnit.SECONDS))
                repeat(100) { offset ->
                    val key = worker * 100 + offset
                    map[key] = offset
                    map[key] = -offset
                    if (offset % 2 == 0) map.remove(key)
                }
            } }
            start.countDown()
            jobs.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(200, map.size)
            assertEquals(map.toMap(), replay.toMap())
            assertEquals(map.toList(), replay.toList())
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
        }
    }
}
