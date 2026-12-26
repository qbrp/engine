package org.lain.engine.client.render.ui.modern

import icyllis.modernui.core.Core
import icyllis.modernui.graphics.drawable.ShapeDrawable
import icyllis.modernui.view.View
import icyllis.modernui.widget.LinearLayout
import org.lain.engine.util.*
import java.util.function.IntFunction

fun LinearLayoutParams(width: Int, height: Int): LinearLayout.LayoutParams {
    return LinearLayout.LayoutParams(width, height)
}

fun <T> AtomicObservableValue<T>.subscribeUi(listener: (T) -> Unit) {
    subscribe {
        Core.getUiHandler().post {
            listener(it)
        }
    }
}

fun ShapeDrawable.setColor(color: Color) = setColor(color.integer)

class ListProjection<T, V>(
    val baseList: ObservableList<T>,
    val projectionList: MutableList<V> = mutableListOf<V>(),
    private val mapper: T.() -> V
): MutableList<V> by projectionList {
    private val subscription = baseList.subscribe {
        when(it) {
            ListChange.Clear -> projectionList.clear()
            is ListChange.Insert<T> -> projectionList.add(it.index + 1, mapper.invoke(it.item))
            is ListChange.Remove<T> -> projectionList.removeAt(it.index + 1)
            is ListChange.Replace<T> -> projectionList[it.index + 1] = mapper.invoke(it.new)
        }
    }

    fun close() = subscription.close()

    @Deprecated("Deprecated")
    override fun <T> toArray(generator: IntFunction<Array<out T?>?>): Array<out T?>? {
        TODO()
    }
}

fun <T> View.bind(
    signal: Signal<T>,
    listener: (T) -> Unit,
) {
    Core.checkUiThread()

    val lifecycle = object : View.OnAttachStateChangeListener {
        private var subscription: Subscription? = null
        private var generation: Any? = null

        fun attach() {
            if (subscription != null) return

            val token = Any()
            generation = token
            subscription = signal.subscribe { value ->
                post {
                    if (generation === token) {
                        listener(value)
                    }
                }
            }
        }

        override fun onViewAttachedToWindow(view: View) {
            attach()
        }

        override fun onViewDetachedFromWindow(view: View) {
            generation = null
            subscription?.close()
            subscription = null
        }
    }

    addOnAttachStateChangeListener(lifecycle)
    if (isAttachedToWindow) {
        lifecycle.attach()
    }
}