package org.lain.engine.script.lua

import org.lain.engine.data.EntityPersistenceData
import org.lain.engine.player.extendArm
import org.lain.engine.player.interaction.InputAction
import org.lain.engine.player.interaction.SOCIAL_INTERACTION_DISTANCE
import org.lain.engine.player.isSpectating
import org.lain.engine.script.InputValue
import org.lain.engine.script.OperationSelection
import org.lain.engine.script.OperationTarget
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.lua.library.LuaComponentAccess
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.luaId
import org.lain.engine.script.lua.library.luaEntity
import org.lain.engine.script.lua.library.luaWorld
import org.lain.engine.script.lua.library.toLua
import org.lain.engine.util.math.toMutableVec3
import org.lain.engine.util.text.asString
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

internal fun LuaScriptSerializerRegistry.registerCommonArguments(lua: LuaScriptEngine) = with(lua) {
    registerArguments<ScriptContext.Player> { context ->
        context.player.coerceToLua()
    }
    registerArguments<ScriptContext.World> { context ->
        context.world.luaWorld()
    }
    registerArguments<ScriptContext.VoxelAction> { (player, world, pos, meta) ->
        luaTableOf(
            luaValue("player"), player?.coerceToLua() ?: LuaValue.NIL,
            luaValue("world"), world.luaWorld(),
            luaValue("voxel_pos"), pos.toLuaValue(),
            luaValue("voxel_meta"), meta.coerceToLua(),
        )
    }
    registerArguments<ScriptContext.OperationExecution> { (actor, target, inputs, behaviour) ->
        val world = actor.player.world
        luaTableOf(
            luaValue("world"), world.luaWorld(),
            luaValue("actor"), luaTableOf(
                luaValue("type"), actor.type.name.lowercase().luaStr(),
                luaValue("player"), actor.player.coerceToLua(),
                luaValue("entity"), with(world) { actor.entity.luaEntity() },
            ),
            luaValue("target"), target?.toLuaValue() ?: LuaValue.NIL,
            luaValue("inputs"), inputs.toLuaTable(),
            luaValue("gen_target"), zeroArgFunction { behaviour.generateTarget().toLuaValue() },
            luaValue("gen_selection"), zeroArgFunction { behaviour.generateSelection()?.toLuaValue() ?: LuaValue.NIL },
            luaValue("feedback"), oneArgFunction {
                behaviour.feedback(it.tojstring())
                LuaValue.NIL
            }
        )
    }
    registerArguments<ScriptContext.OperationInputResolution> { (actor, operationId, inputId, inputs) ->
        val world = actor.player.world
        luaTableOf(
            luaValue("world"), world.luaWorld(),
            luaValue("actor"), luaTableOf(
                luaValue("type"), actor.type.name.lowercase().luaStr(),
                luaValue("player"), actor.player.coerceToLua(),
                luaValue("entity"), with(world) { actor.entity.luaEntity() },
            ),
            luaValue("operation_id"), operationId.toString().luaStr(),
            luaValue("input_id"), inputId.luaStr(),
            luaValue("inputs"), inputs.toLuaTable(),
        )
    }

    registerArguments<ScriptContext.EntityMaterialization> { (entity, world, persistentId, persistentData) ->
        luaTableOf(
            luaValue("entity"), with(world) { entity.luaEntity() },
            luaValue("world"), world.luaWorld(),
            luaValue("persistent_id"), persistentId.toString().luaStr(),
            luaValue("item"), (persistentData as? EntityPersistenceData.Item)?.let {
                luaTableOf(
                    luaValue("prefab_id"), it.prefabId.parse().luaId(),
                    luaValue("count"), it.count.luaNum(),
                    luaValue("max_count"), it.maxCount.luaNum()
                )
            } ?: NIL,
        )
    }

    registerArguments<ScriptContext.PlayerInputTick> { (player, input) ->
        luaTable {
            "player"(player.coerceToLua())
            "actions"(input.actions.toLuaList { it.toLuaTable() })
            "last_actions"(input.lastActions.toLuaList { it.toLuaTable() })
            "is_spectating"(player.isSpectating)
            "social_interaction_distance"(SOCIAL_INTERACTION_DISTANCE)
            "extend_arm"(player.extendArm)
        }
    }

    registerArguments<ScriptContext.ComponentMigration> { context -> context.component.toLuaValue() }

    registerArguments<ScriptContext.ChatInput> { (player, text, pipeline) ->
        luaTable {
            "player"(player.coerceToLua())
            "text"(text.asString())
            "pipeline"(pipeline.coerceToLua())
        }
    }

    registerArguments<ScriptContext.ServerEndpointHandler> { (player, message) ->
        luaTable {
            "player"(player.coerceToLua())
            "message"(message.toLuaValue())
        }
    }

    registerArguments<ScriptContext.ClientEndpointHandler> { context ->
        luaTable { "message"(context.message.toLuaValue()) }
    }

    registerArguments<ScriptContext.SystemEntityHandle> { context ->
        val arguments = Array<LuaValue>(context.components.size + 2) { NIL }
        arguments[0] = context.world.luaWorld()
        arguments[1] = with(context.world) { context.entity.luaEntity() }
        context.components.forEachIndexed { index, component ->
            val access = context.componentAccesses[index] as? LuaComponentAccess
                ?: error("Script system component access is not a Lua component access")
            arguments[index + 2] = access.toLua(context.world, context.entity, component)
        }
        LuaValue.varargsOf(arguments)
    }
}

context(lua: LuaScriptEngine)
fun InputAction.toLuaTable() = when (this) {
    InputAction.Attack -> luaTable { "type"("attack") }
    InputAction.Base -> luaTable { "type"("base") }
    InputAction.TakeOff -> luaTable { "type"("take_off") }
}

context(ctx: LuaScriptEngine)
fun OperationTarget.toLuaValue(): LuaTable = luaTableOf(
    luaValue("player"), player?.coerceToLua() ?: LuaValue.NIL,
    luaValue("voxel_pos"), voxelPos.toLuaValue(),
    luaValue("pos"), pos.toMutableVec3().coerceToLua(),
)

fun OperationSelection.toLuaValue() = luaTableOf(
    luaValue("pos1"), pos1.toLuaValue(),
    luaValue("pos2"), pos2.toLuaValue(),
)

context(ctx: LuaScriptEngine)
fun List<InputValue>.toLuaTable(): LuaTable {
    val table = LuaTable()
    forEach { table.set(luaValue(it.id), it.value.toLuaValue()) }
    return table
}
