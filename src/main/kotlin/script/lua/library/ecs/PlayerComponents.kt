package org.lain.engine.script.lua.library.ecs

import org.lain.engine.player.*
import org.lain.engine.player.interaction.PlayerInput
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.EngineId
import org.lain.engine.script.ScriptValue
import org.lain.engine.script.SNumber
import org.lain.engine.script.SVec2
import org.lain.engine.script.lua.*
import org.lain.engine.script.lua.library.ComponentBinding
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.setLuaScriptComponent
import org.lain.engine.script.lua.library.asEngineVec2
import org.lain.engine.world.World
import org.lain.engine.util.math.MutableVec2
import org.lain.engine.util.math.ImmutableVec2
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue.NIL

fun PlayerModeMetaTable() = LuaUserdataType<PlayerModeComponent> {
    indexSelf { self, key ->
        when(key.tojstring()) {
            "mode" -> when {
                self.isGameMaster -> "game_master"
                self.isSpectator -> "spectator"
                else -> "default"
            }.luaStr()
            "is_spectator" -> self.isSpectator.luaBool()
            "is_game_master" -> self.isGameMaster.luaBool()
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun PlayerPhysicsMetaTable() = LuaUserdataType<PlayerPhysics> {
    indexSelf { self, key ->
        when(key.tojstring()) {
            "no_clip" -> self.noClip.luaBool()
            "collides" -> self.collides.toLuaList { it.coerceToLua() }
            else -> NIL
        }
    }
    newIndexSelf { self, key, value ->
        when(key.tojstring()) {
            "no_clip" -> self.noClip = value.checkboolean()
        }
    }
}

fun PlayerInputMetaTable() = LuaUserdataType<PlayerInput>() {
    indexSelf { self, key ->
        when(key.tojstring()) {
            "is_sprinting" -> self.isSprinting.luaBool()
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun PlayerAttributesMetaTable(): LuaType<PlayerAttributes, LuaUserdata> {
    val coreAttributes = AttributeType.all
        .associateBy { it.id.local }

    val effective = LuaUserdataType<PlayerAttributes> {
        indexSelf { self, key ->
            val attributeType = coreAttributes[key.tojstring()] ?: return@indexSelf NIL
            self.getEffective(attributeType).toLuaValue()
        }
        newIndexSelf { _, _, _ ->
            throw LuaError("effective доступен только для чтения; изменяйте base или custom")
        }
    }

    val mutable = LuaUserdataType<MutableAttributeMap> {
        indexSelf { self, key ->
            val attributeType = coreAttributes[key.tojstring()] ?: return@indexSelf NIL
            self[attributeType.id]?.toLuaValue() ?: NIL
        }
        newIndexSelf { self, key, value ->
            val attributeType = coreAttributes[key.tojstring()]
                ?: throw LuaError("Неизвестный атрибут '${key.tojstring()}'")
            if (value.isnil()) {
                self.remove(attributeType.id)
            } else {
                self[attributeType.id] = value.toAttributeValue(attributeType)
            }
        }
    }

    return LuaUserdataType {
        indexSelf { self, key ->
            when (key.tojstring()) {
                "effective" -> effective.newInstance(self)
                "base" -> mutable.newInstance(self.base)
                "custom" -> mutable.newInstance(self.overrides)
                else -> NIL
            }
        }
        newIndexSelf { _, _, _ ->
            throw LuaError("Поля effective, base и custom нельзя заменять; изменяйте атрибуты внутри base или custom")
        }
    }
}

context(lua: LuaScriptEngine)
private fun LuaValue.toAttributeValue(type: AttributeType<*>): ScriptValue {
    val value = when (type.default) {
        is SNumber -> SNumber(checkdouble())
        is SVec2 -> SVec2(ImmutableVec2(copyVec2()))
        else -> toScriptValue()
    }
    if (value::class != type.default::class) {
        throw LuaError("Неверный тип значения атрибута '${type.id.local}'")
    }
    return value.copy()
}

private fun LuaValue.copyVec2(): MutableVec2 =
    if (istable()) MutableVec2(get("x").checknumber().tofloat(), get("y").checknumber().tofloat())
    else MutableVec2(asEngineVec2())

fun MovementStatusMetaTable() = LuaUserdataType<MovementStatus>() {
    indexSelf { self, key ->
        when(key.tojstring()) {
            "intention" -> self.intention.toDouble().luaNum()
            "stamina" -> self.stamina.toDouble().luaNum()
            else -> NIL
        }
    }
    newIndexSelf { self, key, value ->
        when(key.tojstring()) {
            "stamina" -> self.stamina = value.checknumber().tofloat()
        }
    }
}

fun PlayerAttributesBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/player/attributes"),
    componentClass = PlayerAttributes::class,
    cache = cache,
    toLuaValue = { _, _, component -> playerAttributesMetaTable.newInstance(component) },
)

fun MovementStatusBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/player/movement_status"),
    componentClass = MovementStatus::class,
    cache = cache,
    toLuaValue = { _, _, component -> playerMovementStatusMetaTable.newInstance(component) },
)

context(luaScriptEngine: LuaScriptEngine)
fun PlayerVelocityMetaTable() = LuaUserdataType<Velocity>() {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "motion" -> self.motion.coerceToLua()
            "previous" -> self.prev.coerceToLua()
            else -> NIL
        }
    }
}

fun ChatPipelineAvailabilityBinding() = ComponentBinding(
    id = EngineId("core/player/chat_pipelines"),
    cache = true,
    componentClass = ChatPipelineAvailability::class,
    toLuaValue = { _, _, component ->
        luaTable {
            "enabled"(
                component.pipelines.toLuaMutableMapUserdata(
                    keyToLua = { it.engineId.luaId() },
                    keyFromLua = { ChatPipelineId(it.asEngineId()) },
                    valueToLua = { state -> state.luaBool() },
                    valueFromLua = { state -> state.toboolean() }
                )
            )
        }
    }
)


context(luaScriptEngine: LuaScriptEngine)
private fun LuaPlayerComponent(player: EnginePlayer) = luaTable {
    "object"(player.coerceToLua())
}

context(world: World, lua: LuaScriptEngine)
fun EnginePlayer.setupLuaScriptComponents() {
    entity.setLuaScriptComponent(
        LuaPlayerComponent(this),
        CoreScriptComponents.PLAYER
    )
    entity.setLuaScriptComponent(
        LuaPlayerInventoryComponent(this),
        CoreScriptComponents.PLAYER_INVENTORY
    )
    entity.setLuaScriptComponent(
        lua.playerPhysicsMetaTable.newInstance(require()),
        CoreScriptComponents.PLAYER_PHYSICS
    )
    entity.setLuaScriptComponent(
        lua.playerModeMetaTable.newInstance(require()),
        CoreScriptComponents.PLAYER_MODE
    )
    entity.setLuaScriptComponent(
        lua.playerInputMetaTable.newInstance(require()),
        CoreScriptComponents.PLAYER_INPUT
    )
    entity.setLuaScriptComponent(
        lua.playerVelocityMetaTable.newInstance(require()),
        CoreScriptComponents.PLAYER_VELOCITY
    )
}
