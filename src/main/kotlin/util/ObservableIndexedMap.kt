package org.lain.engine.util

sealed interface IndexedMapChange<out K, out V> {
    data class Insert<K, V>(val index: Int, val key: K, val value: V) : IndexedMapChange<K, V>
    data class Remove<K, V>(val index: Int, val key: K, val value: V) : IndexedMapChange<K, V>
    data class Replace<K, V>(val index: Int, val key: K, val old: V, val new: V) : IndexedMapChange<K, V>
    data object Clear : IndexedMapChange<Nothing, Nothing>
}

class ObservableIndexedMap<K, V>(entries: Map<K, V> = emptyMap()) : AbstractMap<K, V>(), Signal<IndexedMapChange<K, V>> {
    private val lock = Any()
    private val items = IndexedMap(copyOf(entries))
    private val changed = SignalImpl<IndexedMapChange<K, V>>(lock)

    override val size: Int get() = synchronized(lock) { items.size }
    override val entries: Set<Map.Entry<K, V>> get() = synchronized(lock) { items.entries }
    override val keys: Set<K> get() = synchronized(lock) { items.keys }
    override val values: List<V> get() = synchronized(lock) { items.values }
    override fun get(key: K): V? = synchronized(lock) { items[key] }
    override fun containsKey(key: K): Boolean = synchronized(lock) { items.containsKey(key) }
    override fun containsValue(value: V): Boolean = synchronized(lock) { items.containsValue(value) }

    fun indexOfKey(key: K): Int = synchronized(lock) { items.indexOfKey(key) }
    fun keyAt(index: Int): K = synchronized(lock) { items.keyAt(index) }
    fun valueAt(index: Int): V = synchronized(lock) { items.valueAt(index) }
    fun entryAt(index: Int): Map.Entry<K, V> = synchronized(lock) { items.entryAt(index) }
    fun toMap(): Map<K, V> = synchronized(lock) { items.toMap() }
    fun toList(): List<V> = synchronized(lock) { items.toList() }

    override fun subscribe(listener: (IndexedMapChange<K, V>) -> Unit): Subscription = changed.subscribe(listener)

    operator fun plusAssign(entry: Pair<K, V>) {
        put(entry.first, entry.second)
    }

    operator fun plusAssign(entries: Map<K, V>) {
        putAll(entries)
    }

    operator fun minusAssign(key: K) {
        remove(key)
    }

    fun put(key: K, value: V): V? = synchronized(lock) {
        val change = changeFor(key, value)
        val old = items.put(key, value)
        changed.notifyObservers(change)
        old
    }

    operator fun set(key: K, value: V) { put(key, value) }

    fun putAll(entries: Map<K, V>) {
        val copy = copyOf(entries)
        synchronized(lock) {
            val changes = copy.map { (key, value) ->
                val change = changeFor(key, value)
                items.put(key, value)
                change
            }
            changed.notifyBatch(changes)
        }
    }

    fun insert(index: Int, key: K, value: V) = synchronized(lock) {
        items.insert(index, key, value)
        changed.notifyObservers(IndexedMapChange.Insert(index, key, value))
    }

    fun remove(key: K): V? = synchronized(lock) {
        val index = items.indexOfKey(key)
        if (index < 0) null else removeAt(index)
    }

    fun removeAt(index: Int): V = synchronized(lock) {
        val key = items.keyAt(index)
        val old = items.removeAt(index)
        changed.notifyObservers(IndexedMapChange.Remove(index, key, old))
        old
    }

    fun clear() = synchronized(lock) {
        if (items.isNotEmpty()) {
            items.clear()
            changed.notifyObservers(IndexedMapChange.Clear)
        }
    }

    private fun changeFor(key: K, value: V): IndexedMapChange<K, V> {
        val index = items.indexOfKey(key)
        return if (index < 0) IndexedMapChange.Insert(items.size, key, value)
        else IndexedMapChange.Replace(index, key, items.valueAt(index), value)
    }

    private fun copyOf(source: Map<K, V>): Map<K, V> = when (source) {
        is ObservableIndexedMap<K, V> -> source.toMap()
        is ObservableMap<K, V> -> source.toMap()
        else -> source.toMap()
    }
}
