package org.lain.engine.script.lua

import org.lain.engine.data.Variant
import org.lain.engine.script.ScriptContext
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.withNullability
import kotlin.reflect.typeOf

class LuaScriptSerializerRegistry(private val engine: LuaScriptEngine) {
    private val argumentWriters = linkedMapOf<KClass<out ScriptContext>, (ScriptContext) -> Varargs>()
    private val resultReaders = mutableMapOf<KType, (LuaValue) -> Any?>()

    init {
        registerResult<Unit> { }
        registerResult<Boolean> { it.checkboolean() }
        registerResult<String> { it.checkjstring() }
        registerResult<Int> { it.checkint() }
        registerResult<Variant> { with(engine) { it.toDynamicSnapshot() } }
        registerCommonArguments(engine)
    }

    inline fun <reified C : ScriptContext> registerArguments(noinline write: (C) -> Varargs) {
        registerArguments(C::class) { write(it as C) }
    }

    inline fun <reified R> registerResult(noinline read: (LuaValue) -> R) {
        registerResult(typeOf<R>(), read)
    }

    inline fun <reified R> readResult(value: LuaValue): R = resultReader<R>(typeOf<R>())(value)

    @PublishedApi
    internal fun registerArguments(type: KClass<out ScriptContext>, write: (ScriptContext) -> Varargs) {
        argumentWriters[type] = write
    }

    @PublishedApi
    internal fun registerResult(type: KType, read: (LuaValue) -> Any?) {
        resultReaders[type] = read
    }

    internal fun argumentWriter(type: KClass<out ScriptContext>): (ScriptContext) -> Varargs = argumentWriters[type] ?: { context ->
        val runtimeType = context::class
        val write = argumentWriters[runtimeType] ?: error("No Lua argument serializer for $runtimeType (declared as $type)")
        write(context)
    }

    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal fun <R> resultReader(type: KType): (LuaValue) -> R = resolveResult(type) as (LuaValue) -> R

    private fun resolveResult(type: KType): (LuaValue) -> Any? {
        resultReaders[type]?.let { return it }
        if (type.isMarkedNullable) {
            val read = resolveResult(type.withNullability(false))
            return { value -> if (value.isnil()) null else read(value) }
        }
        if (type.classifier == List::class) {
            val elementType = type.arguments.single().type
                ?: error("Lua list result must specify its element type: $type")
            val read = resolveResult(elementType)
            return { value -> value.checktable().toList(read) }
        }
        error("No Lua result deserializer registered for $type")
    }
}
