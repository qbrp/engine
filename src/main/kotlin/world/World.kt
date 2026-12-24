package org.lain.engine.world

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.*
import org.lain.engine.EngineSimulation
import org.lain.engine.render.scene.RenderSceneAccess
import org.lain.engine.item.Item
import org.lain.engine.item.ItemStorage
import org.lain.engine.player.EnginePlayer
import org.lain.engine.script.CallbackType
import org.lain.engine.script.Callbacks
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.CompiledContentsAccess
import org.lain.engine.script.ScriptContext
import org.lain.engine.server.EngineServer
import org.lain.engine.data.ComponentReviveSettings
import org.lain.engine.data.PersistentId
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.data.persistentId
import org.lain.engine.util.ecs.ComponentWorld
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.server.replication.Networked
import org.lain.engine.data.loadWorldComponents
import org.lain.engine.util.ObservableList
import org.lain.engine.util.ecs.ComponentWorldAccess
import org.lain.engine.util.ecs.getKotlinComponentTypeEntries
import org.lain.engine.util.math.Pos
import java.util.concurrent.ConcurrentHashMap

@Serializable
object Event : Component

object WorldEntity : Component

fun ComponentWorld.addWorldStateEntity(): EntityId {
    val e = addEntity()
    e.setComponent(WorldEntity)
    return e
}

/** @see org.lain.engine.script.lua.library.WorldUserdataType использование players */
class World(
    val id: WorldId,
    val simulation: EngineSimulation,
    val persistentIdToEntity: ConcurrentHashMap<PersistentId, EntityId> = ConcurrentHashMap(),
    val itemStorage: ItemStorage = ItemStorage(),
    registerEngineKotlinComponents: Boolean = true,
    override val componentWorld: ComponentWorld = ComponentWorld(
        simulation.thread,
        registerEngineKotlinComponents
    ),
    val players: ObservableList<EnginePlayer> = ObservableList(),
    val playersWatchingChunkProvider: EnginePlayersWatchingChunkProvider? = null,
    val server: EngineServer? = null,
    val renderScene: RenderSceneAccess? = null
) : ComponentWorldAccess, MutableComponentAccess by componentWorld, IterationComponentAccess by componentWorld {
    init {
        setupComponentIndexes()
    }

    val isClient = simulation.isClient
    val state: EntityId = componentWorld.addWorldStateEntity()
    val componentReviveSettings = ComponentReviveSettings(simulation.namespacedStorage, simulation.scriptEngine)

    private val scriptContext = ScriptContext.World(this)
    val chunkStorage: ChunkStorage = ChunkStorage(this, server)

    private fun setupComponentIndexes() {
        // Индексы принадлежат игровому миру; обработчики сохраняются при повторной регистрации массивов.
        val ids = componentWorld.getComponentArray<PersistentIdComponent>()
        ids.onSet = { component, entity -> persistentIdToEntity[component.id] = entity }
        ids.onRemoved = { component, entity -> persistentIdToEntity.remove(component.id, entity) }

        val items = componentWorld.getComponentArray<Item>()
        items.onSet = { component, entity ->
            if (itemStorage.get(component.uuid) != entity) {
                itemStorage.remove(component.uuid)
                itemStorage.add(component.uuid, entity)
            }
        }
        items.onRemoved = { component, entity ->
            if (itemStorage.get(component.uuid) == entity) {
                itemStorage.remove(component.uuid)
            }
        }
    }

    fun loadPersistentState(server: EngineServer) {
        state.copyState(server.loadWorldComponents(this))
    }

    fun tickCallbacks(callbacks: Callbacks) {
        callbacks.of(CallbackType.WORLD_TICK)?.execute(scriptContext)
        if (simulation.ticks % 20 == 0L) {
            callbacks.of(CallbackType.WORLD_TICK_20)?.execute(scriptContext)
        }
    }

    /**
     * Создает сущность с компонентами `event` и Event. Следует использовать как альтернативу очередям событий.
     * Последний сигнализирует о том, что сущность нужно уничтожить в конце тика
     */
    inline fun <reified T : Component> emitEvent(
        event: T,
        type: ComponentType<T>,
        networked: Boolean = false,
        position: Pos? = null,
        write: WriteComponentAccess = this,
        crossinline builder: context(WriteComponentAccess) EntityId.() -> Unit = {},
    ): EntityId = with(write) {
        return write.addEntity {
            setComponent(event, type)
            setComponent(Event)
            if (networked) {
                position?.let { setComponent(Location(it)) }
                setComponent(Networked)
                setComponent(
                    PersistentIdComponent(
                        persistentId("event-${System.identityHashCode(event)}")
                    )
                )
                this.builder()
            }
        }
    }

    fun registerComponentTypes(namespacesStorage: CompiledContentsAccess) {
        val kotlinTypeEntries = getKotlinComponentTypeEntries()
        val builtinLuaTypes = CoreScriptComponents.getAll()
        val namespaceLuaTypes = namespacesStorage.components.values.toList()
        val luaTypeEntries = (namespaceLuaTypes + builtinLuaTypes).map { it to it.meta }.toList()
        componentWorld.registerComponentArrays(kotlinTypeEntries + luaTypeEntries)
    }

    inline fun <reified T : Component> emitEvent(
        event: T,
        networked: Boolean = false,
        position: Pos? = null,
        crossinline builder: context(WriteComponentAccess) EntityId.() -> Unit = {},
        write: WriteComponentAccess = this,
    ): EntityId {
        return emitEvent(event, componentTypeOf(T::class), networked, position, builder = builder, write = write)
    }

    fun clearEvents() {
        componentWorld.iterate<Event> { entity, _ -> entity.destroy() }
    }
}
