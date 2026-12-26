package org.lain.engine.util

sealed interface ListChange<out T> {
    data class Insert<T>(val index: Int, val item: T) : ListChange<T>
    data class Remove<T>(val index: Int, val item: T) : ListChange<T>
    data class Replace<T>(val index: Int, val old: T, val new: T) : ListChange<T>
    data object Clear : ListChange<Nothing>
}

//TODO: спросить у нейронки всё ли нормально с локами
class ObservableList<T>(items: Iterable<T> = emptyList()): MutableList<T>, Signal<ListChange<T>> {
    constructor(vararg items: T): this(items.toList())

    private val lock = Any()
    private val items = items.toMutableList()
    private val changed = SignalImpl<ListChange<T>>(lock)

    override val size: Int get() = synchronized(lock) { items.size }
    override fun isEmpty(): Boolean = size == 0

    override operator fun get(index: Int): T = synchronized(lock) { items[index] }
    override fun contains(element: T): Boolean = synchronized(lock) { items.contains(element) }

    override fun iterator(): MutableIterator<T> = synchronized(lock) { items.iterator() }
    override fun listIterator(): MutableListIterator<T> = synchronized(lock) { items.listIterator() }
    override fun listIterator(index: Int): MutableListIterator<T> = synchronized(lock) { items.listIterator(index) }

    override fun containsAll(elements: Collection<T>): Boolean {
        val copy = elements.toList()
        return synchronized(lock) { items.containsAll(copy) }
    }

    override fun indexOf(element: T): Int = synchronized(lock) { items.indexOf(element) }
    override fun lastIndexOf(element: T): Int = synchronized(lock) { items.lastIndexOf(element) }
    override fun subList(fromIndex: Int, toIndex: Int): MutableList<T> = synchronized(lock) { items.subList(fromIndex, toIndex) }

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

    override fun add(element: T): Boolean = synchronized(lock) {
        val index = items.size
        items.add(element)
        changed.notifyObservers(ListChange.Insert(index, element))
        true
    }

    override fun add(index: Int, element: T) = synchronized(lock) {
        items.add(index, element)
        changed.notifyObservers(ListChange.Insert(index, element))
    }

    fun addAll(elements: Iterable<T>): Boolean {
        val copy = elements.toList()
        return synchronized(lock) { insertAll(items.size, copy) }
    }

    fun addAll(index: Int, elements: Iterable<T>): Boolean {
        val copy = elements.toList()
        return synchronized(lock) { insertAll(index, copy) }
    }

    override operator fun set(index: Int, element: T): T = synchronized(lock) {
        val old = items.set(index, element)
        changed.notifyObservers(ListChange.Replace(index, old, element))
        old
    }

    override fun removeAt(index: Int): T = synchronized(lock) {
        val old = items.removeAt(index)
        changed.notifyObservers(ListChange.Remove(index, old))
        old
    }

    override fun remove(element: T): Boolean = synchronized(lock) {
        val index = items.indexOf(element)
        if (index < 0) return@synchronized false
        removeAt(index)
        true
    }

    override fun addAll(elements: Collection<T>): Boolean {
        TODO("Not yet implemented")
    }

    override fun addAll(index: Int, elements: Collection<T>): Boolean {
        TODO("Not yet implemented")
    }

    override fun removeAll(elements: Collection<T>): Boolean {
        TODO("Not yet implemented")
    }

    override fun retainAll(elements: Collection<T>): Boolean {
        TODO("Not yet implemented")
    }

    fun removeFirst() = synchronized(lock) { items.removeFirst() }

    override fun clear() = synchronized(lock) {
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
