package org.lain.engine.script.lua

import org.lain.engine.script.*
import org.luaj.vm2.LuaFunction
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import java.util.concurrent.CancellationException
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.typeOf

class LuaScript<C : ScriptContext, R> internal constructor(
    private val luaFunction: LuaFunction,
    private val writeArguments: (C) -> Varargs,
    private val readResult: (LuaValue) -> R,
) : Script<C, R> {
    override fun toString(): String {
        return luaFunction.toString()
    }

    override fun execute(context: C): ExecutionResult<R> {
        return try {
            val arguments = writeArguments(context)
            val result = luaFunction.invoke(arguments).arg1()
            ExecutionResult.Success(readResult(result))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleScriptException(this@LuaScript, e)
            ExecutionResult.Failure(e)
        }
    }
}

inline fun <reified C : ScriptContext, reified R> LuaScriptEngine.createScript(function: LuaFunction): Script<C, R> =
    createScript(function, C::class, typeOf<R>())

fun <C : ScriptContext, R> LuaScriptEngine.createScript(type: CallbackType<C, R>, function: LuaFunction): Script<C, R> =
    createScript(function, type.contextType, type.resultType)

@PublishedApi
internal fun <C : ScriptContext, R> LuaScriptEngine.createScript(
    function: LuaFunction,
    contextType: KClass<out ScriptContext>,
    resultType: KType,
): Script<C, R> = LuaScript(
    function,
    scriptSerialization.argumentWriter(contextType),
    scriptSerialization.resultReader(resultType),
)
