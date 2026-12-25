package org.lain.engine.util

sealed interface ListChange<out T> {
    data class Insert<T>(val index: Int, val item: T) : ListChange<T>
    data class Remove<T>(val index: Int, val item: T) : ListChange<T>
    data class Replace<T>(val index: Int, val old: T, val new: T) : ListChange<T>
    data object Clear : ListChange<Nothing>
}

class ObservableList<T>(items: Iterable<T> = emptyList()): Collection<T>, Signal<ListChange<T>> {
    constructor(vararg items: T): this(items.toList())

    private val lock = Any()
    private val items = items.toMutableList()
    private val changed = SignalImpl<ListChange<T>>(lock)

    override val size: Int get() = synchronized(lock) { items.size }
    override fun isEmpty(): Boolean = size == 0

    operator fun get(index: Int): T = synchronized(lock) { items[index] }
    override fun contains(element: T): Boolean = synchronized(lock) { items.contains(element) }
    override fun iterator(): Iterator<T> = synchronized(lock) { toList().iterator() }

    override fun containsAll(elements: Collection<T>): Boolean {
        val copy = elements.toList()
        return synchronized(lock) { items.containsAll(copy) }
    }
    fun indexOf(element: T): Int = synchronized(lock) { items.indexOf(element) }
    fun lastIndexOf(element: T): Int = synchronized(lock) { items.lastIndexOf(element) }
    fun subList(fromIndex: Int, toIndex: Int): List<T> = toList().subList(fromIndex, toIndex)

    fun toList(): List<T> = synchronized(lock) { items.toList() }

    override fun subscribe(listener: (ListChange<T>) -> Unit): Subscription = changed.subscribe(listener)

    operator fun plusAssign(item: T) {
        add(item)
    }

    operator fun plusAssign(elements: Iterable<T>) {
        addAll(elements)
    }

    operator fun minusAssign(item: T) {
        remove(item)
    }

    fun add(item: T): Boolean = synchronized(lock) {
        val index = items.size
        items.add(item)
        changed.notifyObservers(ListChange.Insert(index, item))
        true
    }

    fun add(index: Int, item: T) = synchronized(lock) {
        items.add(index, item)
        changed.notifyObservers(ListChange.Insert(index, item))
    }

    fun addAll(elements: Iterable<T>): Boolean {
        val copy = elements.toList()
        return synchronized(lock) { insertAll(items.size, copy) }
    }

    fun addAll(index: Int, elements: Iterable<T>): Boolean {
        val copy = elements.toList()
        return synchronized(lock) { insertAll(index, copy) }
    }

    operator fun set(index: Int, item: T): T = synchronized(lock) {
        val old = items.set(index, item)
        changed.notifyObservers(ListChange.Replace(index, old, item))
        old
    }

    fun removeAt(index: Int): T = synchronized(lock) {
        val old = items.removeAt(index)
        changed.notifyObservers(ListChange.Remove(index, old))
        old
    }

    fun remove(item: T): Boolean = synchronized(lock) {
        val index = items.indexOf(item)
        if (index < 0) return@synchronized false
        removeAt(index)
        true
    }

    fun removeFirst() = synchronized(lock) { items.removeFirst() }

    fun clear() = synchronized(lock) {
        if (items.isNotEmpty()) {
            items.clear()
            changed.notifyObservers(ListChange.Clear)
        }
    }

    private fun insertAll(index: Int, copy: List<T>): Boolean {
        items.addAll(index, copy)
        changed.notifyBatch(copy.mapIndexed { offset, item -> ListChange.Insert(index + offset, item) })
        return copy.isNotEmpty()
    }
}
