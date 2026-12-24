package org.lain.engine.script.lua.library

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.ReadComponentAccess
import org.lain.cyberia.ecs.WriteComponentAccess
import org.lain.cyberia.ecs.componentTypeOf
import org.lain.cyberia.ecs.exists
import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.script.lua.LuaScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.luaBool
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.script.lua.toLuaTable
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.util.ecs.ComponentWorldAccess
import org.lain.engine.util.ecs.gameplayWorldOrNull
import org.lain.engine.render.scene.RenderSceneAccess
import org.lain.engine.render.scene.renderSceneOrNull
import org.lain.engine.world.World
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

class LuaEntity(
    val writeAccess: WriteComponentAccess,
    val readAccess: ReadComponentAccess?,
    val world: World?,
    val worldL: LuaValue?,
    val scene: RenderSceneAccess?,
    val sceneL: LuaValue?,
    val id: EntityId,
    val componentManagerL: LuaValue,
    val idL: LuaUserdata,
) {
    fun requireReadAccess() = readAccess ?: error("Entity hasn't read component access")

    override fun toString(): String {
        return id.toString()
    }
}

data class LuaEntityComponent(val entity: LuaEntity, val coercedTable: LuaValue) : Component {
    companion object {
        val TYPE by lazy { componentTypeOf(LuaEntityComponent::class) }
    }
}

context(lua: LuaScriptEngine)
fun EntityMetaTable() = luaUserdataTable<LuaEntity> {
    functionSelf("exists") { entity ->
        val entityId = entity.id
        val world = entity.requireReadAccess()
        with(world) {
            entityId.exists().luaBool()
        }
    }
    functionSelf2("get_component") { entity, typeHolder ->
        val entityId = entity.id
        val world = entity.requireReadAccess()
        with(world) {
            entityId.getComponentLua(
                entity.world, entity.writeAccess, typeHolder.fetchComponentAccess()
            ) ?: NIL
        }
    }
    functionSelf2("require_component") { entity, typeHolder ->
        val entityId = entity.id
        val world = entity.requireReadAccess()
        val access = typeHolder.fetchComponentAccess()
        with(world) {
            entityId.getComponentLua(entity.world, entity.writeAccess, access)
                ?: error("Entity ${entity.id} does not contain component ${access.componentType.id}")
        }
    }
    functionSelf2("has_component") { entity, type ->
        val entityId = entity.id
        val world = entity.requireReadAccess()
        with(world) {
            entityId.hasComponentLua(type.fetchComponentAccess()).luaBool()
        }
    }
    functionSelf3("set_component") { entity, accessL, component ->
        val entityId = entity.id
        val world = entity.writeAccess
        val access = accessL.fetchComponentAccess()
        with(world) {
            entityId.setComponentLua(entity.world, component, access)
        }
        debugScript("entity", "($entity) ${access.id} set")
        component
    }
    functionSelf2("remove_component") { entity, typeL ->
        val entityId = entity.id
        val world = entity.writeAccess
        val type = typeL.fetchComponentAccess()
        debugScript("entity", "($entity) ${type.id} removed")
        with(world) {
            entityId.removeComponentLua(entity.world, type) ?: NIL
        }
    }
    functionSelf2("mark_updated") { entity, typeL ->
        val entityId = entity.id
        val type = typeL.fetchComponentAccess()
        debugScript("entity", "($entity) ${type.id} marked for sync")
        entity.writeAccess.markDirty(entityId, type.componentType)
        NIL
    }
    functionSelf("list_components") { entity ->
        val entityId = entity.id
        val world = entity.requireReadAccess()
        world.getComponents(entityId)
            .filterIsInstance<LuaScriptComponent>()
            .associate { it.type to it.luaValue }
            .toLuaTable(
                { lua.componentLibrary.scriptComponentAccess(it) },
                { it }
            )
    }
    functionSelf("destroy") { entity ->
        val entityId = entity.id
        val world = entity.writeAccess
        debugScript("entity", "($entity) destroyed")
        world.destroy(entityId)
        NIL
    }
    indexSelf { self, key ->
        when (key.tojstring()) {
            "ecs" -> self.componentManagerL
            "world" -> self.worldL ?: error("Entity is not attached to gameplay world")
            "scene" -> self.sceneL ?: error("Entity is not attached to render scene")
            "id" -> self.idL
            "readable" -> (self.readAccess != null).luaBool()
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine, world: ComponentWorldAccess)
fun EntityId.toLuaEntity(): LuaValue {
    return getComponent<LuaEntityComponent>()?.coercedTable ?: cacheLuaEntity(world).coercedTable
}

context(lua: LuaScriptEngine)
fun EntityId.cacheLuaEntity(
    storage: ComponentWorldAccess,
    componentWorldL: LuaValue = storage.gameplayWorldOrNull()?.toLuaUserdata()
        ?: storage.renderSceneOrNull()?.toLuaUserdata()
        ?: error("Unsupported component world access"),
): LuaEntityComponent {
    val world = storage.gameplayWorldOrNull()
    val scene = storage.renderSceneOrNull()
    val entity = LuaEntity(
        storage,
        storage,
        world,
        world?.toLuaUserdata(),
        scene,
        scene?.toLuaUserdata(),
        this,
        componentWorldL,
        toLuaEntityRef()
    )
    val entityTable = LuaUserdata(entity)
    entityTable.setmetatable(lua.entityMetaTable)
    return LuaEntityComponent(entity, entityTable)
        .also { with(storage) { setComponent(it) } }
}

fun LuaValue.checkEntityId(): EntityId {
    return checkUserdata<LuaEntity>().id
}

fun LuaValue.checkGameplayEntityId(): EntityId {
    val entity = checkUserdata<LuaEntity>()
    require(entity.world != null) { "Expected a gameplay entity, got a scene entity" }
    return entity.id
}
