package org.lain.engine.util

class IndexedMap<K, V>(entries: Map<K, V> = emptyMap()) : AbstractMap<K, V>() {
    private val items = ArrayList<Entry<K, V>>()
    private val indices = HashMap<K, Int>()

    init { putAll(entries) }

    override val size: Int get() = items.size
    override val entries: Set<Map.Entry<K, V>> get() = items.toSet()
    override val keys: Set<K> get() = items.mapTo(LinkedHashSet()) { it.key }
    override val values: List<V> get() = items.map { it.value }
    override fun containsKey(key: K): Boolean = indices.containsKey(key)
    override fun containsValue(value: V): Boolean = items.any { it.value == value }
    override fun get(key: K): V? = indices[key]?.let { items[it].value }

    fun indexOfKey(key: K): Int = indices[key] ?: -1
    fun keyAt(index: Int): K = items[index].key
    fun valueAt(index: Int): V = items[index].value
    fun entryAt(index: Int): Map.Entry<K, V> = items[index]
    fun toMap(): Map<K, V> = items.associateTo(LinkedHashMap()) { it.key to it.value }
    fun toList(): List<V> = values

    fun put(key: K, value: V): V? {
        val index = indices[key]
        if (index == null) {
            indices[key] = items.size
            items.add(Entry(key, value))
            return null
        }
        return items.set(index, Entry(key, value)).value
    }

    operator fun set(key: K, value: V) { put(key, value) }

    fun putAll(entries: Map<K, V>) {
        // Снимок позволяет передавать эту же карту и её представления.
        entries.entries.map { it.key to it.value }.forEach { (key, value) -> put(key, value) }
    }

    fun insert(index: Int, key: K, value: V) {
        require(!indices.containsKey(key)) { "Key already exists: $key" }
        items.add(index, Entry(key, value))
        reindex(index)
    }

    fun remove(key: K): V? = indices[key]?.let { removeAt(it) }

    fun removeAt(index: Int): V {
        val entry = items.removeAt(index)
        indices.remove(entry.key)
        reindex(index)
        return entry.value
    }

    fun clear() {
        items.clear()
        indices.clear()
    }

    private fun reindex(start: Int) {
        for (index in start until items.size) indices[items[index].key] = index
    }

    private data class Entry<K, V>(override val key: K, override val value: V) : Map.Entry<K, V> {
        override fun equals(other: Any?): Boolean = other is Map.Entry<*, *> && key == other.key && value == other.value
        override fun hashCode(): Int = (key?.hashCode() ?: 0) xor (value?.hashCode() ?: 0)
    }
}
