package org.lain.engine.util

sealed interface MapChange<out K, out V> {
    data class Insert<K, V>(val key: K, val value: V) : MapChange<K, V>
    data class Remove<K, V>(val key: K, val value: V) : MapChange<K, V>
    data class Replace<K, V>(val key: K, val old: V, val new: V) : MapChange<K, V>
    data object Clear : MapChange<Nothing, Nothing>
}

class ObservableMap<K, V>(entries: Map<K, V> = emptyMap()) : AbstractMap<K, V>(), Signal<MapChange<K, V>> {
    constructor(vararg entries: Pair<K, V>) : this(mapOf(*entries))
    private val lock = Any()
    private val items = copyOf(entries).toMutableMap()
    private val changed = SignalImpl<MapChange<K, V>>(lock)

    override val size: Int get() = synchronized(lock) { items.size }
    override val keys: Set<K> get() = synchronized(lock) { items.keys.toSet() }
    override val values: Collection<V> get() = synchronized(lock) { items.values.toList() }
    override val entries: Set<Map.Entry<K, V>> get() = toMap().entries
    override fun isEmpty(): Boolean = synchronized(lock) { items.isEmpty() }
    override fun get(key: K): V? = synchronized(lock) { items[key] }
    override fun containsKey(key: K): Boolean = synchronized(lock) { items.containsKey(key) }
    override fun containsValue(value: V): Boolean = synchronized(lock) { items.containsValue(value) }

    fun toMap(): Map<K, V> = synchronized(lock) { items.toMap() }

    override fun subscribe(listener: (MapChange<K, V>) -> Unit): Subscription = changed.subscribe(listener)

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

    operator fun set(key: K, value: V) {
        put(key, value)
    }

    fun putAll(entries: Map<K, V>) {
        val copy = copyOf(entries)
        synchronized(lock) {
            val changes = copy.map { (key, value) ->
                val change = changeFor(key, value)
                items[key] = value
                change
            }
            changed.notifyBatch(changes)
        }
    }

    fun remove(key: K): V? = synchronized(lock) {
        if (!items.containsKey(key)) return@synchronized null
        val old = items.getValue(key)
        items.remove(key)
        changed.notifyObservers(MapChange.Remove(key, old))
        old
    }

    fun clear() = synchronized(lock) {
        if (items.isNotEmpty()) {
            items.clear()
            changed.notifyObservers(MapChange.Clear)
        }
    }

    private fun changeFor(key: K, value: V): MapChange<K, V> =
        if (items.containsKey(key)) MapChange.Replace(key, items.getValue(key), value)
        else MapChange.Insert(key, value)

    private fun copyOf(source: Map<K, V>): Map<K, V> =
        if (source is ObservableMap<K, V>) source.toMap() else source.toMap()
}

fun <K, V> LinkedObservableMap(entries: Map<K, V> = emptyMap()) = ObservableMap(LinkedHashMap(entries))
