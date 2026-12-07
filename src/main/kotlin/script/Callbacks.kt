package org.lain.engine.script

import org.lain.engine.data.BoolVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.Variant

data class CallbackType<C : ScriptContext, R : Variant>(val id: String) {
    companion object {
        private val types = mutableListOf<CallbackType<*, *>>()
        val typeList: List<CallbackType<*, *>>
            get() = types

        val PLAYER_INSTANTIATE = voidType<ScriptContext.Player>("player_instantiate")
        val PLAYER_DESTROY = voidType<ScriptContext.Player>("player_destroy")
        val WORLD_TICK_20 = voidType<ScriptContext.World>("world_tick_20")
        val WORLD_TICK = voidType<ScriptContext.World>("world_tick")
        val PLACE_VOXEL = voidType<ScriptContext.VoxelAction>("place_voxel")
        val ENTITY_MATERIALIZATION = voidType<ScriptContext.EntityMaterialization>("entity_materialization")
        val PLAYER_INPUT_TICK = voidType<ScriptContext.PlayerInputTick>("player_input_tick")
        val CHAT_INPUT = type<ScriptContext.ChatInput, BoolVariant>("chat_input")

        fun <T : ScriptContext, R : Variant> type(id: String) = CallbackType<T, R>(id)
            .also { types += it }

        fun <T : ScriptContext> voidType(id: String) = CallbackType<T, Nil>(id)
            .also { types += it }
    }
}

class Callbacks(
    private val callbacks: Map<CallbackType<*, *>, Script<*, *>> = mapOf()
) {
    fun <C : ScriptContext, R : Variant> of(type: CallbackType<C, R>): Script<C, R>? {
        return callbacks[type] as? Script<C, R>
    }
}