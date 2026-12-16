package org.lain.engine.script

import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.typeOf

// Экземпляр ключа определяет сигнатуру; одинаковое имя не делает разные типы результата совместимыми.
class CallbackType<C : ScriptContext, R> @PublishedApi internal constructor(
    val id: String,
    val contextType: KClass<C>,
    val resultType: KType,
) {
    companion object {
        private val types = mutableListOf<CallbackType<*, *>>()
        val typeList: List<CallbackType<*, *>>
            get() = types

        val PLAYER_INSTANTIATE = voidType<ScriptContext.Player>("player_instantiate")
        val PLAYER_DESTROY = voidType<ScriptContext.Player>("player_destroy")
        val CHARACTER_LOAD = voidType<ScriptContext.Player>("character_load")
        val WORLD_TICK_20 = voidType<ScriptContext.World>("world_tick_20")
        val WORLD_TICK = voidType<ScriptContext.World>("world_tick")
        val PLACE_VOXEL = voidType<ScriptContext.VoxelAction>("place_voxel")
        val ENTITY_MATERIALIZATION = voidType<ScriptContext.EntityMaterialization>("entity_materialization")
        val PLAYER_INPUT_TICK = voidType<ScriptContext.PlayerInputTick>("player_input_tick")
        val CHAT_INPUT = voidType<ScriptContext.ChatInput>("chat_input")

        inline fun <reified T : ScriptContext, reified R> type(id: String) = register(CallbackType<T, R>(id))

        inline fun <reified T : ScriptContext> voidType(id: String) = type<T, Unit>(id)

        @PublishedApi
        internal fun <T : ScriptContext, R> register(type: CallbackType<T, R>): CallbackType<T, R> =
            type.also { types += it }
    }
}

inline fun <reified C : ScriptContext, reified R> CallbackType(id: String): CallbackType<C, R> =
    CallbackType(id, C::class, typeOf<R>())

class Callbacks(
    private val callbacks: Map<CallbackType<*, *>, Script<*, *>> = mapOf()
) {
    @Suppress("UNCHECKED_CAST")
    fun <C : ScriptContext, R> of(type: CallbackType<C, R>): Script<C, R>? {
        return callbacks[type] as? Script<C, R>
    }
}
