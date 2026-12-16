package org.lain.engine.test.support

import java.util.concurrent.ConcurrentHashMap
import org.lain.engine.EngineSimulation
import org.lain.engine.item.ItemAssets
import org.lain.engine.item.ItemId
import org.lain.engine.item.ItemPrefab
import org.lain.engine.player.PlayerStorage
import org.lain.engine.script.CompiledContentsAccess
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.EngineId
import org.lain.engine.script.ScriptEngine
import org.lain.engine.script.ThreadSafeCompiledContents
import org.lain.engine.util.Storage
import org.lain.engine.util.ecs.ComponentWorld
import org.lain.engine.world.World
import org.lain.engine.world.WorldId

fun TestEngineSimulation(
    isClient: Boolean = false,
    tickExtension: EngineSimulation.SimulationTickExtension = EngineSimulation.SimulationTickExtension.DUMMY,
    settings: EngineSimulation.Settings = EngineSimulation.Settings.DUMMY,
    namespacedStorage: CompiledContentsAccess = ThreadSafeCompiledContents(CompiledNamespaces())
) = EngineSimulation(
    isClient,
    tickExtension,
    settings,
    PlayerStorage(),
    namespacedStorage,
    ScriptEngine.Dummy,
    Thread.currentThread(),
    useAdventureMode = false
)

fun TestComponentWorld(
    registerEngineKotlinComponents: Boolean = false
): ComponentWorld {
    return ComponentWorld(
        Thread.currentThread(),
        ConcurrentHashMap(),
        Storage(),
        registerEngineKotlinComponents
    )
}

fun DummyItemPrefab() = ItemPrefab(
    ItemId(EngineId("dummy")),
    1,
    "Dummy Item Name",
    ItemAssets.withDefaultAsset(EngineId("dummy")),
    { _ -> }
)

fun DummyWorld() = World(WorldId("dummy"), TestEngineSimulation())
