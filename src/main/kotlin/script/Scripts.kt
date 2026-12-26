package org.lain.engine.script

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.data.EntityPersistenceData
import org.lain.engine.data.PersistentId
import org.lain.engine.data.Variant
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.interaction.PlayerInput
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextNode
import org.lain.engine.world.VoxelMeta
import org.lain.engine.world.VoxelPos
import org.lain.engine.world.World as EngineWorld

interface OperationBehaviour {
    fun generateTarget(): OperationTarget
    fun generateSelection(): OperationSelection?
    fun feedback(string: String)
}

interface ScriptContext {
    data class Player(val player: EnginePlayer) : ScriptContext
    data class World(val world: EngineWorld) : ScriptContext
    data class EntityMaterialization(
        val entity: EntityId,
        val world: EngineWorld,
        val persistentId: PersistentId,
        val persistentData: EntityPersistenceData?,
    ) : ScriptContext
    data class PlayerInputTick(val player: EnginePlayer, val input: PlayerInput) : ScriptContext
    data class VoxelAction(
        val player: EnginePlayer?,
        val world: EngineWorld,
        val pos: VoxelPos,
        val meta: VoxelMeta
    ) : ScriptContext
    data class OperationExecution(
        val actor: OperationActor,
        val target: OperationTarget? = null,
        val inputValues: List<InputValue>,
        val behaviour: OperationBehaviour
    ) : ScriptContext
    data class OperationInputResolution(
        val actor: OperationActor,
        val operationId: OperationId,
        val inputId: String,
        val inputValues: List<InputValue>,
    ) : ScriptContext
    interface SystemEntityHandle : ScriptContext {
        val componentAccesses: List<ScriptSystemComponentAccess>
        val components: Collection<Component>
        val world: EngineWorld
        val entity: EntityId
    }
    data class ComponentMigration(val component: Variant) : ScriptContext
    data class ChatInput(val player: EnginePlayer, val text: SpannedText, val pipeline: ChatPipeline) : ScriptContext

    data class ServerEndpointHandler(val player: EnginePlayer, val message: Variant) : ScriptContext
    data class ClientEndpointHandler(val message: Variant) : ScriptContext
}

val EnginePlayer.scriptContext: ScriptContext.Player
    get() = ScriptContext.Player(this)

sealed class ExecutionResult<out R> {
    fun getOrNull(): R? = when (this) {
        is Success -> value
        is Failure -> null
    }
    data class Success<R>(val value: R) : ExecutionResult<R>()
    data class Failure(val error: Throwable) : ExecutionResult<Nothing>()
}

interface Script<in C : ScriptContext, out R> {
    fun execute(context: C) : ExecutionResult<R>
}

typealias VoidScript<C> = Script<C, Unit>

@JvmInline
@Serializable
value class ScriptId(val value: EngineId) : Identifiable {
    override val engineId: EngineId get() = value
    override fun toString(): String = value.toString()
}

fun EngineId.toScriptId(): ScriptId = ScriptId(this)

fun CompiledContentsAccess.getScript(id: ScriptId): Script<ScriptContext, Variant>? {
    return scripts[id]
}

fun <C : ScriptContext> CompiledContentsAccess.getVoidScript(id: ScriptId): VoidScript<C>? {
    val script = getScript(id) ?: return null
    return object : VoidScript<C> {
        override fun execute(context: C): ExecutionResult<Unit> = when (val result = script.execute(context)) {
            is ExecutionResult.Success -> ExecutionResult.Success(Unit)
            is ExecutionResult.Failure -> result
        }
    }
}
