package org.lain.engine.util

import kotlinx.serialization.Serializable
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.collections.ArrayList

class IdCollisionException(id: Any) : RuntimeException("Object with id $id already contained")

open class Storage<K : Any, T : Any> : Iterable<T> {
    protected open val map = mutableMapOf<K, T>()

    val values
        get() = map.values

    fun get(key: K): T? {
        return map[key]
    }

    fun add(key: K, obj: T): T {
        if (map.putIfAbsent(key, obj) != null) {
            throw IdCollisionException(key)
        }
        return obj
    }

    fun remove(key: K): T? = map.remove(key)

    fun getAll(): List<T> = map.values.toList()

    fun putIfAbsent(key: K, lazyObj: () -> T): T? {
        return map[key] ?: add(key, lazyObj())
    }

    fun clear() {
        map.clear()
    }

    override fun iterator(): Iterator<T> = getAll().iterator()
    override fun spliterator(): Spliterator<T> = getAll().spliterator()
}

class ConcurrentStorage<K : Any, T : Any> : Storage<K, T>() {
    override val map = ConcurrentHashMap<K, T>()
}


class LRUCache<K, V>(private val capacity: Int) : LinkedHashMap<K, V>(capacity, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean {
        return size > capacity
    }
}

interface TypedKey<V>

class TypedHashMap {
    private val map = HashMap<TypedKey<*>, Any?>()

    operator fun <V> set(key: TypedKey<V>, value: V) {
        map[key] = value
    }

    @Suppress("UNCHECKED_CAST")
    operator fun <V> get(key: TypedKey<V>): V? {
        return map[key] as V?
    }

    @Suppress("UNCHECKED_CAST")
    fun <V> remove(key: TypedKey<V>): V? {
        return map.remove(key) as V?
    }

    operator fun contains(key: TypedKey<*>): Boolean =
        map.containsKey(key)

    fun clear() = map.clear()

    val size: Int get() = map.size
}


fun <K, V> Map<out K, V>.toMutableList(): MutableList<Pair<K, V>> {
    if (size == 0)
        return mutableListOf()
    val iterator = entries.iterator()
    if (!iterator.hasNext())
        return mutableListOf()
    val first = iterator.next()
    if (!iterator.hasNext())
        return mutableListOf(first.toPair())
    val result = ArrayList<Pair<K, V>>(size)
    result.add(first.toPair())
    do {
        result.add(iterator.next().toPair())
    } while (iterator.hasNext())
    return result
}