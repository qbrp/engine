package org.lain.engine.script

import org.lain.engine.data.Variant
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.item.ItemId
import org.lain.engine.item.ItemPrefab
import org.lain.engine.player.EquipmentSlot
import org.lain.engine.player.EquipmentSlotId
import org.lain.engine.script.compilation.StaticEndpointId
import org.lain.engine.world.SoundEvent
import org.lain.engine.world.SoundEventId
import java.util.Collections

interface ContentRegistry {
    val holders: Collection<ContentHolder<out Identifiable, out Any>>
    operator fun <K : Identifiable, V : Any> get(type: ContentType<K, V>): Map<K, V>

    val sounds: Map<SoundEventId, SoundEvent>
        get() = get(ContentType.SOUND_EVENTS)
    val items: Map<ItemId, ItemPrefab>
        get() = get(ContentType.ITEM_PREFABS)
    val scripts: Map<ScriptId, Script<ScriptContext, Variant>>
        get() = get(ContentType.SCRIPTS)
    val components: Map<ScriptComponentId, ScriptComponentType>
        get() = get(ContentType.COMPONENTS)
    val operations: Map<OperationId, Operation>
        get() = get(ContentType.OPERATIONS)
    val systems: Map<ScriptSystemId, ScriptSystem>
        get() = get(ContentType.SYSTEMS)
    val equipmentSlots: Map<EquipmentSlotId, EquipmentSlot>
        get() = get(ContentType.EQUIPMENT_SLOTS)
    val chatPipelines: Map<ChatPipelineId, ChatPipeline>
        get() = get(ContentType.CHAT_PIPELINES)
    val endpoints: Map<StaticEndpointId, StaticEndpoint>
        get() = get(ContentType.STATIC_ENDPOINTS)
}

data class ContentHolder<K : Identifiable, V : Any>(
    val type: ContentType<K, V>,
    val entries: MutableMap<K, V> = mutableMapOf<K, V>()
)

open class MutableContentRegistry : ContentRegistry {
    private val types = mutableMapOf<ContentType<*, *>, ContentHolder<out Identifiable, out Any>>()
    override val holders: Collection<ContentHolder<out Identifiable, out Any>>
        get() = types.values

    fun freeze(): FrozenContentRegistry {
        clearEphemeralTypes()
        return FrozenContentRegistry(this)
    }

    fun clearEphemeralTypes() {
        types.entries.removeIf { (type, _) -> type.ephemeral }
    }

    fun <K : Identifiable, V : Any> replace(
        type: ContentType<K, V>,
        content: Map<K, V>
    ) {
        // Источник может быть тем же holder или его представлением.
        val replacement = content.toMap()
        val holder = access(type)
        holder.clear()
        holder.putAll(replacement)
    }

    @Suppress("UNCHECKED_CAST")
    fun <K : Identifiable, V : Any> access(
        type: ContentType<K, V>
    ): MutableMap<K, V> {
        return types.getOrPut(type) { ContentHolder(type) }.entries as MutableMap<K, V>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <K : Identifiable, V : Any> get(type: ContentType<K, V>): Map<K, V> =
        types[type]?.entries as? Map<K, V> ?: emptyMap()
}

class FrozenContentRegistry internal constructor(registry: MutableContentRegistry) : ContentRegistry {
    private val types = registry.holders.associate { it.type to it.frozenCopy() }

    override val holders: Collection<ContentHolder<out Identifiable, out Any>> =
        Collections.unmodifiableCollection(types.values)

    @Suppress("UNCHECKED_CAST")
    override fun <K : Identifiable, V : Any> get(type: ContentType<K, V>): Map<K, V> =
        types[type]?.entries as? Map<K, V> ?: emptyMap()

    companion object {
        private fun <K : Identifiable, V : Any> ContentHolder<K, V>.frozenCopy(): ContentHolder<K, V> =
            // Фиксируем состав реестра; сами объекты контента сохраняют свою идентичность.
            ContentHolder(type, Collections.unmodifiableMap(LinkedHashMap(entries)))

        fun namespaced(namespaces: Map<NamespaceId, Namespace>): FrozenContentRegistry {
            val registry = MutableContentRegistry()
            namespaces.forEach { (_, namespace) ->
                namespace.holders.forEach { registry.merge(it) }
            }
            return registry.freeze()
        }

        private fun <K : Identifiable, V : Any> MutableContentRegistry.merge(holder: ContentHolder<K, V>) {
            access(holder.type).putAll(holder.entries)
        }

        val EMPTY = FrozenContentRegistry(MutableContentRegistry())
    }
}
