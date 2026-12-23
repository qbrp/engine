package org.lain.engine.script.lua.library

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.EntityId
import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.EngineSimulation
import org.lain.engine.script.ScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.castedLuaValue
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.toList
import org.lain.engine.util.ecs.ComponentWorld
import org.lain.engine.world.World
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

internal data class LuaComponentManager(
    val storage: ComponentWorld,
    val simulation: EngineSimulation,
    val world: World? = null,
)

internal fun World.luaComponentManager() = LuaComponentManager(componentManager, simulation, this)

private fun LuaValue.asLuaComponentManager(): LuaComponentManager = when (val value = checkuserdata()) {
    is World -> value.luaComponentManager()
    is LuaComponentManager -> value
    else -> error("Expected a ComponentManager")
}

context(lua: LuaScriptEngine)
fun ComponentManagerMetaTable() = luaTable {
    function1("add_entity") { self ->
        val manager = self.asLuaComponentManager()
        val entity = manager.storage.addEntity().cacheLuaEntity(manager, self).coercedTable
        debugScript("entity", "($entity) added")
        entity
    }

    function3("iterate") { self, types, func ->
        val manager = self.asLuaComponentManager()
        val storage = manager.storage
        val tick = manager.simulation.ticks
        val accesses = types.checktable().toList { it.fetchComponentAccess() }
        val entityArray = storage.getComponentArray(LuaEntityComponent.TYPE)

        fun getOrCreateEntityComponent(entityId: EntityId): LuaEntityComponent {
            return entityArray.componentOf(entityId) ?: entityId.cacheLuaEntity(manager, self)
        }

        fun Component.luaPresentation(entity: EntityId, access: LuaComponentAccess): LuaValue = with(storage) {
            return when (access) {
                is LuaComponentAccess.Native -> {
                    val cachedType = access.cachedComponentType
                    cachedType
                        ?.let { entity.getComponent(it) }
                        ?.takeIf { it.tick == tick }
                        ?.component
                        ?: access.asGeneric().toLua(manager.world, entity, this@luaPresentation)
                            .also { value ->
                                cachedType?.let { type ->
                                    entity.setComponent(LuaCachedComponentBinding(tick, value), type)
                                }
                            }
                }

                is LuaComponentAccess.Script -> (this@luaPresentation as ScriptComponent).castedLuaValue
            }
        }

        when (accesses.size) {
            1 -> {
                val access1 = accesses[0]
                storage.iterate1(access1.componentType) { entity, component ->
                    val luaEntity = getOrCreateEntityComponent(entity)
                    func.invoke(
                        self,
                        luaEntity.coercedTable,
                        component.luaPresentation(entity, access1)
                    )
                }
            }

            2 -> {
                val access1 = accesses[0]
                val access2 = accesses[1]
                storage.iterate2(
                    access1.componentType,
                    access2.componentType
                ) { entity, component1, component2 ->
                    val luaEntity = getOrCreateEntityComponent(entity)
                    func.invoke(
                        arrayOf(
                            self,
                            luaEntity.coercedTable,
                            component1.luaPresentation(entity, access1),
                            component2.luaPresentation(entity, access2)
                        )
                    )
                }
            }

            3 -> {
                val access1 = accesses[0]
                val access2 = accesses[1]
                val access3 = accesses[2]
                storage.iterate3(
                    access1.componentType,
                    access2.componentType,
                    access3.componentType
                ) { entity, component1, component2, component3 ->
                    val luaEntity = getOrCreateEntityComponent(entity)
                    func.invoke(
                        arrayOf(
                            self,
                            luaEntity.coercedTable,
                            component1.luaPresentation(entity, access1),
                            component2.luaPresentation(entity, access2),
                            component3.luaPresentation(entity, access3)
                        )
                    )
                }
            }

            4 -> {
                val access1 = accesses[0]
                val access2 = accesses[1]
                val access3 = accesses[2]
                val access4 = accesses[3]
                storage.iterate4(
                    access1.componentType,
                    access2.componentType,
                    access3.componentType,
                    access4.componentType
                ) { entity, component1, component2, component3, component4 ->
                    val luaEntity = getOrCreateEntityComponent(entity)
                    func.invoke(
                        arrayOf(
                            self,
                            luaEntity.coercedTable,
                            component1.luaPresentation(entity, access1),
                            component2.luaPresentation(entity, access2),
                            component3.luaPresentation(entity, access3),
                            component4.luaPresentation(entity, access4)
                        )
                    )
                }
            }

            5 -> {
                val access1 = accesses[0]
                val access2 = accesses[1]
                val access3 = accesses[2]
                val access4 = accesses[3]
                val access5 = accesses[4]
                storage.iterate5(
                    access1.componentType,
                    access2.componentType,
                    access3.componentType,
                    access4.componentType,
                    access5.componentType
                ) { entity, component1, component2, component3, component4, component5 ->
                    val luaEntity = getOrCreateEntityComponent(entity)
                    func.invoke(
                        arrayOf(
                            self,
                            luaEntity.coercedTable,
                            component1.luaPresentation(entity, access1),
                            component2.luaPresentation(entity, access2),
                            component3.luaPresentation(entity, access3),
                            component4.luaPresentation(entity, access4),
                            component5.luaPresentation(entity, access5)
                        )
                    )
                }
            }
        }
        NIL
    }
}
