package org.lain.engine.util

import kotlin.reflect.KProperty

interface Subscription {
    fun close()
}

interface Signal<T> {
    fun subscribe(listener: (T) -> Unit): Subscription
}

class SignalImpl<T>(private val lock: Any = Any()) : Signal<T> {
    private val observers = mutableListOf<Observer>()
    private val notifications = ArrayDeque<Notification>()
    private var dispatching = false

    override fun subscribe(listener: (T) -> Unit): Subscription = synchronized(lock) {
        Observer(listener).also { observers.add(it) }
    }

    fun notifyObservers(value: T) = notifyBatch(listOf(value))

    fun notifyBatch(values: Iterable<T>) {
        val copy = values.toList()
        synchronized(lock) {
            if (observers.isNotEmpty()) {
                val recipients = observers.toList()
                copy.forEach { notifications.addLast(Notification(it, recipients)) }
            }
            drain()
        }
    }

    private fun drain() {
        if (dispatching) return
        dispatching = true
        var failure: Throwable? = null
        try {
            while (notifications.isNotEmpty()) {
                val notification = notifications.removeFirst()
                notification.recipients.forEach { observer ->
                    if (!observer.closed) {
                        try {
                            observer.listener(notification.value)
                        } catch (error: Throwable) {
                            val first = failure
                            if (first == null) failure = error else if (first !== error) first.addSuppressed(error)
                        }
                    }
                }
            }
        } finally {
            dispatching = false
        }
        failure?.let { throw it }
    }

    private inner class Notification(val value: T, val recipients: List<Observer>)

    private inner class Observer(val listener: (T) -> Unit) : Subscription {
        var closed = false
            private set

        override fun close() = synchronized(lock) {
            if (!closed) {
                closed = true
                observers.remove(this)
            }
        }
    }
}

class AtomicObservableValue<T>(
    value: T,
    private val changed: SignalImpl<T> = SignalImpl()
) : Signal<T> {
    private val lock = Any()
    var value = value
        private set

    override fun subscribe(listener: (T) -> Unit): Subscription =
        synchronized(lock) { changed.subscribe(listener) }

    operator fun getValue(thisRef: Any?, property: KProperty<*>): T =
        synchronized(lock) { value }

    operator fun setValue(
        thisRef: Any?,
        property: KProperty<*>,
        value: T
    ) {
        synchronized(lock) {
            this.value = value
            changed.notifyObservers(value)
        }
    }
}

fun <T> atomicObservable(value: T) = AtomicObservableValue(value)
