package org.lain.engine.test

import org.lain.cyberia.ecs.Component
import org.lain.engine.bootstrap
import org.lain.engine.client.test.SnapshotTestLinks
import org.lain.engine.client.util.registerSceneComponents
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.ScriptComponentType
import org.lain.engine.util.ecs.ComponentTypeRegistry

internal object TestComponents {
    data class TestPosition(val x: Int) : Component
    data class TestVelocity(val x: Int) : Component
    data class TestName(val value: String) : Component
    data class TestFourth(val value: Int) : Component
    data class TestFifth(val value: Int) : Component
    data class TestPlayerInventory(val contents: String = "") : Component

    private var registered = false
    lateinit var attributeOverrides: ScriptComponentType
        private set

    @Synchronized
    fun register() {
        if (registered) return
        bootstrap()

        // Kotlin-типы должны получить индексы до динамических типов из компиляции Lua.
        ComponentTypeRegistry.registerSceneComponents()
        ComponentTypeRegistry.registerComponent<SnapshotTestLinks>(isSavable = true, id = "test/renderlinks")
        ComponentTypeRegistry.registerComponent<TestPosition>(id = "test/ecs/position")
        ComponentTypeRegistry.registerComponent<TestVelocity>(id = "test/ecs/velocity")
        ComponentTypeRegistry.registerComponent<TestName>(id = "test/ecs/name")
        ComponentTypeRegistry.registerComponent<TestFourth>(id = "test/ecs/fourth")
        ComponentTypeRegistry.registerComponent<TestFifth>(id = "test/ecs/fifth")
        ComponentTypeRegistry.registerComponent<TestPlayerInventory>(id = "test/player_inventory")
        attributeOverrides = CoreScriptComponents.register(
            "test/player_attribute_overrides", savable = true, networking = true,
        )
        registered = true
    }
}
