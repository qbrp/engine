package org.lain.engine.script

import org.lain.cyberia.ecs.setComponent
import org.lain.engine.item.ItemAssets
import org.lain.engine.item.ItemId
import org.lain.engine.item.ItemPrefab
import org.lain.engine.item.ItemTooltip

object BuiltinNamespaces {
    const val CORE_MODULE = "core"
    val ERROR = Namespace(
        NamespaceId("$CORE_MODULE/error"),
        contents(
            mapOf(Items.INVALID_ID to Items.INVALID)
        )
    )

    val all = mapOf(
        ERROR.id to ERROR
    )

    fun contents(items: Map<ItemId, ItemPrefab>): FrozenContentRegistry {
        return MutableContentRegistry()
            .apply { replace(ContentType.ITEM_PREFABS, items) }
            .freeze()
    }

    object Items {
        val INVALID_ID = ItemId(EngineId("$CORE_MODULE/error/item"))
        val INVALID_TOOLTIPS = listOf(
            "Помните, обилие багов - симптом активной разработки<newline>(C) lain1wakura",
            "i'm psyho",
            "если бы все мужчины были гомосексуальны, немецкий народ исчез бы,<newline>но если бы все женщины были лесбиянками, «они бы все равно рожали детей»",
            "Господи, храни америку!"
        )
        val INVALID = ItemPrefab(
            INVALID_ID,
            64,
            "Недействительный предмет",
            ItemAssets.withDefaultAsset(INVALID_ID.value),
            null
        ) { item ->
            item.setComponent(ItemTooltip(INVALID_TOOLTIPS.random()))
        }
    }
}