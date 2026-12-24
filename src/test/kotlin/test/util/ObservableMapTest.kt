package org.lain.engine.test.util

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.engine.util.MapChange
import org.lain.engine.util.ObservableMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ObservableMapTest {
    @Test
    fun `changes distinguish absent keys from null values`() {
        val map = ObservableMap<String?, Int?>()
        val events = mutableListOf<MapChange<String?, Int?>>()
        map.subscribe { events += it }
        assertNull(map.put(null, null))
        map[null] = 2
        assertEquals(2, map.put(null, null))
        assertNull(map.remove(null))
        assertNull(map.remove("missing"))
        map["a"] = 1
        map.clear()
        map.clear()
        assertEquals(listOf(MapChange.Insert(null, null), MapChange.Replace(null, null, 2),
            MapChange.Replace(null, 2, null), MapChange.Remove(null, null),
            MapChange.Insert("a", 1), MapChange.Clear), events)
    }

    @Test
    fun `batch events precede nested mutations for every subscriber`() {
        val map = ObservableMap<String, Int>()
        val first = mutableListOf<MapChange<String, Int>>()
        val second = mutableListOf<MapChange<String, Int>>()
        map.subscribe { first += it; if (it == MapChange.Insert("a", 1)) map["c"] = 3 }
        map.subscribe { second += it }
        map.putAll(linkedMapOf("a" to 1, "b" to 2))
        assertEquals(listOf(MapChange.Insert("a", 1), MapChange.Insert("b", 2), MapChange.Insert("c", 3)), first)
        assertEquals(first, second)
    }

    @Test
    fun `snapshots are detached and self putAll is supported`() {
        val source = mutableMapOf("a" to 1)
        val map = ObservableMap(source)
        source["a"] = 9
        val entries = map.entries
        val keys = map.keys
        val values = map.values
        val snapshot = map.toMap()
        map.putAll(map)
        map["a"] = 2
        map["b"] = 3
        assertEquals(mapOf("a" to 1), snapshot)
        assertEquals(setOf("a"), keys)
        assertEquals(listOf(1), values)
        assertEquals(1, entries.single().value)
        assertEquals(mapOf("a" to 2, "b" to 3), map)
    }

    @Test
    fun `unsubscribe and listener failures preserve other notifications`() {
        val map = ObservableMap<String, Int>()
        val events = mutableListOf<MapChange<String, Int>>()
        val failing = map.subscribe { throw IllegalStateException("listener") }
        val observer = map.subscribe { events += it }
        assertThrows(IllegalStateException::class.java) { map["a"] = 1 }
        assertEquals(listOf(MapChange.Insert("a", 1)), events)
        failing.close()
        observer.close()
        observer.close()
        map["b"] = 2
        assertEquals(1, events.size)
    }

    @Test
    fun `concurrent writers produce a replayable event sequence`() {
        val map = ObservableMap<Int, Int>()
        val replay = mutableMapOf<Int, Int>()
        map.subscribe { change ->
            when (change) {
                is MapChange.Insert -> { assertFalse(replay.containsKey(change.key)); replay[change.key] = change.value }
                is MapChange.Replace -> { assertEquals(change.old, replay.put(change.key, change.new)) }
                is MapChange.Remove -> { assertEquals(change.value, replay.remove(change.key)) }
                MapChange.Clear -> replay.clear()
            }
        }
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val jobs = (0 until 4).map { worker -> pool.submit {
                check(start.await(5, TimeUnit.SECONDS))
                repeat(250) { offset ->
                    val key = worker * 250 + offset
                    map[key] = offset
                    map[key] = -offset
                    if (offset % 2 == 0) map.remove(key)
                }
            } }
            start.countDown()
            jobs.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(500, map.size)
            assertEquals(map.toMap(), replay)
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
        }
    }
}
