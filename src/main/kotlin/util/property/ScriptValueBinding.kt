package org.lain.engine.util.property

import org.lain.engine.data.ScalarVariant
import org.lain.engine.data.Variant

interface ScriptValueBinding {
    val identity: Any
        get() = this

    interface Primitive : ScriptValueBinding {
        val value: ScalarVariant
    }

    interface Table : ScriptValueBinding {
        val entries: kotlin.collections.List<Entry>

        data class Entry(
            val key: ScriptValueBinding,
            val value: ScriptValueBinding
        )

        fun replace(entry: Entry, value: Variant)
        fun set(key: Variant, value: Variant)
    }

    interface List : ScriptValueBinding {
        val values: kotlin.collections.List<ScriptValueBinding>

        fun set(index: Int, value: Variant)
        fun add(value: Variant)
    }

    interface Jvm : ScriptValueBinding {
        val value: Any
        override val identity: Any
            get() = value
    }
}
