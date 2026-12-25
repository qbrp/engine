package org.lain.engine.script.lua

import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.lain.engine.util.ObservableMap
import org.lain.engine.util.ObservableIndexedMap
import java.util.Queue

abstract class SharedLuaMap<K : Any, V : Any>(
    private val values: Map<K, V>,
    private val keyToLua: (K) -> LuaValue,
    private val keyFromLua: (LuaValue) -> K,
    private val valueToLua: (V) -> LuaValue,
    private val valueFromLua: (K, LuaValue) -> V,
    private val onChanged: () -> Unit,
) : LuaMutableMapAccess {
    protected abstract fun putValue(key: K, value: V): V?
    protected abstract fun removeValue(key: K): V?
    protected abstract fun clearValues()

    override val size: Int
        get() = values.size

    override fun get(key: LuaValue): LuaValue =
        values[keyFromLua(key)]?.let(valueToLua) ?: LuaValue.NIL

    override fun containsKey(key: LuaValue): Boolean = values.containsKey(keyFromLua(key))

    override fun set(key: LuaValue, value: LuaValue) {
        val decodedKey = keyFromLua(key)
        if (value.isnil()) {
            if (removeValue(decodedKey) != null) {
                onChanged()
            }
        } else {
            putValue(decodedKey, valueFromLua(decodedKey, value))
            onChanged()
        }
    }

    override fun remove(key: LuaValue): LuaValue {
        val removed = removeValue(keyFromLua(key)) ?: return LuaValue.NIL
        onChanged()
        return valueToLua(removed)
    }

    override fun clear() {
        if (values.isEmpty()) return
        clearValues()
        onChanged()
    }

    override fun toTable(): LuaTable = LuaTable().also { table ->
        values.forEach { (key, value) ->
            table[keyToLua(key)] = valueToLua(value)
        }
    }

}

class SharedLuaMutableMap<K : Any, V : Any>(
    private val values: MutableMap<K, V>,
    keyToLua: (K) -> LuaValue,
    keyFromLua: (LuaValue) -> K,
    valueToLua: (V) -> LuaValue,
    valueFromLua: (LuaValue) -> V,
    onChanged: () -> Unit = {},
) : SharedLuaMap<K, V>(
    values, keyToLua, keyFromLua, valueToLua, { _, value -> valueFromLua(value) }, onChanged,
) {
    override fun putValue(key: K, value: V) = values.put(key, value)
    override fun removeValue(key: K) = values.remove(key)
    override fun clearValues() = values.clear()
}

class SharedLuaObservableMap<K : Any, V : Any>(
    private val values: ObservableMap<K, V>,
    keyToLua: (K) -> LuaValue,
    keyFromLua: (LuaValue) -> K,
    valueToLua: (V) -> LuaValue,
    valueFromLua: (K, LuaValue) -> V,
    onChanged: () -> Unit = {},
) : SharedLuaMap<K, V>(values, keyToLua, keyFromLua, valueToLua, valueFromLua, onChanged) {
    override fun putValue(key: K, value: V) = values.put(key, value)
    override fun removeValue(key: K) = values.remove(key)
    override fun clearValues() = values.clear()
}

class SharedLustList<T>(
    private val values: List<T>,
    private val valueToLua: (T) -> LuaValue,
) : LuaListAccess {
    override val size: Int
        get() = values.size

    override fun get(key: LuaValue): LuaValue {
        val kotlinIndex = key.luaListIndexOrNull() ?: return LuaValue.NIL
        return values.getOrNull(kotlinIndex)?.let(valueToLua) ?: LuaValue.NIL
    }

    override fun toTable(): LuaTable = values.toLuaTable(valueToLua)

}

class SharedLuaMutableList<T> internal constructor(
    private val sizeProvider: () -> Int,
    private val getValue: (Int) -> T,
    private val setValue: (Int, T) -> Unit,
    private val addValue: (T) -> Unit,
    private val removeValue: (Int) -> T,
    private val clearValues: () -> Unit,
    private val valueToLua: (T) -> LuaValue,
    private val valueFromLua: (LuaValue) -> T,
    private val onChanged: () -> Unit,
) : LuaMutableListAccess {
    constructor(
        values: MutableList<T>,
        valueToLua: (T) -> LuaValue,
        valueFromLua: (LuaValue) -> T,
        onChanged: () -> Unit,
    ) : this({ values.size }, values::get, { index, value -> values[index] = value },
        { values.add(it) }, values::removeAt, values::clear, valueToLua, valueFromLua, onChanged)

    override val size: Int
        get() = sizeProvider()

    override fun get(key: LuaValue): LuaValue {
        val kotlinIndex = key.luaListIndexOrNull() ?: return LuaValue.NIL
        return if (kotlinIndex < size) valueToLua(getValue(kotlinIndex)) else LuaValue.NIL
    }

    override fun set(index: LuaValue, value: LuaValue) {
        val kotlinIndex = index.requireLuaListIndex()
        when {
            value.isnil() && kotlinIndex in 0 until size -> {
                removeValue(kotlinIndex)
                onChanged()
            }

            kotlinIndex in 0 until size -> {
                setValue(kotlinIndex, valueFromLua(value))
                onChanged()
            }

            kotlinIndex == size && !value.isnil() -> {
                addValue(valueFromLua(value))
                onChanged()
            }

            else -> error("List index ${kotlinIndex + 1} is outside list bounds")
        }
    }

    override fun add(value: LuaValue) {
        addValue(valueFromLua(value))
        onChanged()
    }

    override fun removeAt(index: LuaValue): LuaValue {
        val kotlinIndex = index.requireLuaListIndex()
        require(kotlinIndex in 0 until size) {
            "List index ${kotlinIndex + 1} is outside list bounds"
        }
        val removed = removeValue(kotlinIndex)
        onChanged()
        return valueToLua(removed)
    }

    override fun clear() {
        if (size == 0) return
        clearValues()
        onChanged()
    }

    override fun toTable(): LuaTable = List(size, getValue).toLuaTable(valueToLua)

}

class SharedLuaQueue<T : Any>(
    private val values: Queue<T>,
    private val valueToLua: (T) -> LuaValue,
    private val valueFromLua: (LuaValue) -> T,
    private val onChanged: () -> Unit,
) : LuaQueueAccess {
    override val size: Int
        get() = values.size

    override fun get(key: LuaValue): LuaValue {
        val kotlinIndex = key.luaListIndexOrNull() ?: return LuaValue.NIL
        return values.elementAtOrNull(kotlinIndex)?.let(valueToLua) ?: LuaValue.NIL
    }

    override fun peek(): LuaValue = values.peek()?.let(valueToLua) ?: LuaValue.NIL

    override fun poll(): LuaValue {
        val value = values.poll() ?: return LuaValue.NIL
        onChanged()
        return valueToLua(value)
    }

    override fun add(value: LuaValue) {
        values.add(valueFromLua(value))
        onChanged()
    }

    override fun clear() {
        if (values.isEmpty()) return
        values.clear()
        onChanged()
    }

    override fun toTable(): LuaTable = values.toLuaTable(valueToLua)

}

context(lua: LuaScriptEngine)
fun <K : Any, V : Any> MutableMap<K, V>.toSharedLuaMutableMap(
    keyToLua: (K) -> LuaValue,
    keyFromLua: (LuaValue) -> K,
    valueToLua: (V) -> LuaValue,
    valueFromLua: (LuaValue) -> V,
    onChanged: () -> Unit = {},
): LuaUserdata = SharedLuaMutableMap(
    this,
    keyToLua,
    keyFromLua,
    valueToLua,
    valueFromLua,
    onChanged,
).toLuaValue()

context(lua: LuaScriptEngine)
fun <K : Any, V : Any> ObservableMap<K, V>.toSharedLuaObservableMap(
    keyToLua: (K) -> LuaValue,
    keyFromLua: (LuaValue) -> K,
    valueToLua: (V) -> LuaValue,
    valueFromLua: (K, LuaValue) -> V,
    onChanged: () -> Unit = {},
): LuaUserdata = SharedLuaObservableMap(
    this, keyToLua, keyFromLua, valueToLua, valueFromLua, onChanged,
).toLuaValue()

context(lua: LuaScriptEngine)
fun <T> List<T>.toSharedLustList(
    valueToLua: (T) -> LuaValue,
): LuaUserdata = SharedLustList(this, valueToLua).toLuaValue()

context(lua: LuaScriptEngine)
fun <T> MutableList<T>.toSharedLuaMutableList(
    valueToLua: (T) -> LuaValue,
    valueFromLua: (LuaValue) -> T,
    onChanged: () -> Unit = {},
): LuaUserdata = SharedLuaMutableList(
    this,
    valueToLua,
    valueFromLua,
    onChanged,
).toLuaValue()

context(lua: LuaScriptEngine)
fun <K, T> ObservableIndexedMap<K, T>.toSharedLuaMutableList(
    keyOf: (T) -> K,
    valueToLua: (T) -> LuaValue,
    valueFromLua: (LuaValue) -> T,
    onChanged: () -> Unit = {},
): LuaUserdata = SharedLuaMutableList(
    sizeProvider = { size },
    getValue = this::valueAt,
    setValue = { index, value ->
        val previousKey = keyAt(index)
        val key = keyOf(value)
        require(key == previousKey || !containsKey(key)) { "Duplicate list key $key" }
        if (key == previousKey) put(key, value) else {
            removeAt(index)
            insert(index, key, value)
        }
    },
    addValue = { value ->
        val key = keyOf(value)
        require(!containsKey(key)) { "Duplicate list key $key" }
        insert(size, key, value)
    },
    removeValue = this::removeAt,
    clearValues = this::clear,
    valueToLua = valueToLua,
    valueFromLua = valueFromLua,
    onChanged = onChanged,
).toLuaValue()

context(lua: LuaScriptEngine)
fun <T : Any> Queue<T>.toSharedLuaQueue(
    valueToLua: (T) -> LuaValue,
    valueFromLua: (LuaValue) -> T,
    onChanged: () -> Unit = {},
): LuaUserdata = SharedLuaQueue(
    this,
    valueToLua,
    valueFromLua,
    onChanged,
).toLuaValue()

private fun LuaValue.luaListIndexOrNull(): Int? {
    if (!isint()) return null
    return toint().minus(1).takeIf { it >= 0 }
}

private fun LuaValue.requireLuaListIndex(): Int {
    return luaListIndexOrNull() ?: error("List index must be a positive integer")
}
