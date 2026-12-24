package org.lain.engine.script.lua.library.ecs

import org.lain.cyberia.ecs.iterate
import org.lain.engine.player.AttributeMap
import org.lain.engine.player.AttributeType
import org.lain.engine.player.Attributes
import org.lain.engine.player.MutableAttributeMap
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.lua.LuaScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.castedLuaValue
import org.lain.engine.script.lua.library.checkVec3
import org.lain.engine.script.lua.library.checkVec2
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.Vec2
import org.lain.engine.world.World
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

context(lua: LuaScriptEngine)
fun World.pushAttributesLua() {
    val type = CoreScriptComponents.PLAYER_ATTRIBUTES
    val components = componentWorld.getComponentArray(type)
    iterate<Attributes> { entity, component ->
        val table = components.getOrSet(entity) {
            LuaScriptComponent(LuaTable(), type, lua)
        }.castedLuaValue.checktable()
        AttributeType.all.values.forEach { attribute ->
            val value = component.effective[attribute.id] ?: attribute.default
            table.rawset(attribute.id.local, value.toLuaValue())
        }
    }
}

fun World.pullAttributesLua() {
    projectLuaComponent<Attributes>(CoreScriptComponents.PLAYER_ATTRIBUTES) { value, current ->
        val effective = value.checktable().readAttributes(current?.effective.orEmpty())
        current?.copy(effective = effective) ?: Attributes(effective)
    }
}

private fun LuaTable.readAttributes(current: AttributeMap): MutableAttributeMap =
    current.toMutableMap().also { attributes ->
        AttributeType.all.values.forEach { type ->
            val value = rawget(type.id.local)
            if (value.isnil()) {
                attributes.remove(type.id)
            } else {
                attributes[type.id] = value.readAttribute(type)
            }
        }
    }

private fun LuaValue.readAttribute(type: AttributeType<*>): Any = when (val default = type.default) {
    is Float -> checknumber().tofloat()
    is Double -> checkdouble()
    is Int -> checkint()
    is Boolean -> checkboolean()
    is String -> checkjstring()
    is Vec2 -> ImmutableVec2(checkVec2())
    is EVec3 -> ImmutableEVec3(checkVec3())
    else -> checkuserdata().also { value ->
        if (!default::class.isInstance(value)) {
            throw LuaError("Неверный тип значения атрибута '${type.id.local}'")
        }
    }
}
