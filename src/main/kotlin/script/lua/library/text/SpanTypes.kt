package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaTableBuilder
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.library.checkColor
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextSpan
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import kotlin.reflect.KClass

class SpanType<T : TextSpan>(
    val name: String,
    val type: KClass<T>,
    val create: (LuaValue) -> T,
    private val fields: LuaTableBuilder.(LuaScriptEngine, T) -> Unit = { _, _ -> },
) {
    context(lua: LuaScriptEngine)
    fun writeFields(builder: LuaTableBuilder, span: TextSpan) {
        fields(builder, lua, type.java.cast(span))
    }
}

object SpanTypes {
    val entries: List<SpanType<out TextSpan>> = listOf(
        type("bold", { TextSpan.Bold() }),
        type("italic", { TextSpan.Italic() }),
        type("underlined", { TextSpan.Underlined() }),
        type("strikethrough", { TextSpan.Strikethrough() }),
        type("obfuscated", { TextSpan.Obfuscated() }),
        type(
            "colored",
            { TextSpan.Colored(it.checkColor()) }) { lua, span ->
            with(lua) { "value"(span.value.toLuaUserdata()) }
        },
        type(
            "clickable",
            { TextSpan.Clickable(it.checkUserdata<ClickEvent>()) }) { lua, span ->
            with(lua) { "value"(span.value.toLuaUserdata()) }
        },
        type(
            "hoverable",
            { TextSpan.Hoverable(it.checkUserdata<HoverEvent>()) }) { lua, span ->
            with(lua) { "value"(span.value.toLuaUserdata()) }
        },
        type("insertion", { TextSpan.Insertion(it.checkjstring()) }) { _, span ->
            "value"(span.value)
        },
        type("shake", { TextSpan.Shake(it.checkdouble().toFloat()) }) { _, span ->
            "factor"(span.factor)
        },
    )

    private val byName = entries.associateBy { it.name }
    private val byClass = entries.associateBy { it.type }

    fun get(name: String): SpanType<out TextSpan> =
        byName[name] ?: throw LuaError("Unknown span type: $name")

    fun get(span: TextSpan): SpanType<out TextSpan> =
        byClass[span::class] ?: throw LuaError("Unknown span class: ${span::class}")

    inline fun <reified T : TextSpan> type(
        name: String,
        noinline create: (LuaValue) -> T,
        noinline fields: LuaTableBuilder.(LuaScriptEngine, T) -> Unit = { _, _ -> },
    ) = SpanType(name, T::class, create, fields)
}
