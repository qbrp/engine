package org.lain.engine.script.lua.library.ecs

import org.lain.engine.data.PersistentId
import org.lain.engine.item.Item
import org.lain.engine.item.ItemAssets
import org.lain.engine.item.ItemName
import org.lain.engine.item.toItemPrefabId
import org.lain.engine.player.DecrementItem
import org.lain.engine.player.Equippable
import org.lain.engine.player.GiveItemEvent
import org.lain.engine.player.OutfitDisplay
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.*
import org.lain.engine.script.lua.library.ComponentBinding
import org.lain.engine.script.lua.library.checkEngineId
import org.lain.engine.script.lua.library.checkPlayer
import org.lain.engine.script.lua.library.checkGameplayEntityId
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.script.lua.library.toLuaEntity

context(lua: LuaScriptEngine)
fun ItemNameUserdataType() = LuaUserdataType<ItemName> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "text" -> self.text.luaStr()
            else -> NIL
        }
    }
}

fun ItemNameBinding(cache: Boolean = false): ComponentBinding<ItemName> {
    return ComponentBinding(
        id = EngineId("core/item/name"),
        componentClass = ItemName::class,
        cache = cache,
        toLuaValue = { _, _, component -> itemNameUserdataType.newInstance(component) },
        fromLuaValue = { _, value -> ItemName(value["text"].tojstring()) },
    )
}

fun AssetVariantsBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/asset_variants"),
    componentClass = ItemAssets::class,
    cache = cache,
    toLuaValue = { _, _, component ->
        luaTable {
            "default"(component.default?.toLuaUserdata())
            "assets"(
                component.assets.toLuaTable(
                    keyTransform = { it.luaStr() },
                    valueTransform = { it.toLuaUserdata() }
                )
            )
        }
    },
    fromLuaValue = { _, value ->
        ItemAssets(
            value["assets"].checktable().toMap(
                valueTransform = { it.checkEngineId() }
            )
        )
    },
)

fun EquippableBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/item/equippable"),
    componentClass = Equippable::class,
    cache = cache,
    toLuaValue = { _, _, _ -> luaValue(true) },
    fromLuaValue = { _, _ -> Equippable(OutfitDisplay.Separated) },
)

fun DecrementItemBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/item/decrement"),
    componentClass = DecrementItem::class,
    cache = cache,
    toLuaValue = { _, _, component -> luaValue(component.count) },
    fromLuaValue = { _, value -> DecrementItem(value.toint()) },
)

fun GiveItemBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/player/inventory/give"),
    componentClass = GiveItemEvent::class,
    cache = cache,
    toLuaValue = { world, _, component ->
        with(world ?: error("world not available")) {
            luaTable {
                "player"(component.target.toLuaUserdata())
                "item"(component.item.toLuaEntity())
            }
        }
    },
    fromLuaValue = { _, value -> GiveItemEvent(value["player"].checkPlayer(), value["item"].checkGameplayEntityId()) },
)

fun ItemBinding(cache: Boolean = false) = ComponentBinding(
    id = EngineId("core/item"),
    componentClass = Item::class,
    cache = cache,
    toLuaValue = { _, _, component ->
        luaTable {
            "uuid"(component.uuid.toString())
            "prefab_id"(component.id.engineId.toLuaUserdata())
        }
    },
    fromLuaValue = { _, value ->
        Item(
            PersistentId(value["uuid"].tojstring()),
            value["prefab_id"].checkEngineId().toItemPrefabId()
        )
    },
)
