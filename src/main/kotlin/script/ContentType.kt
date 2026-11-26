package org.lain.engine.script

import kotlinx.serialization.Serializable
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.item.ItemId
import org.lain.engine.item.ItemPrefab
import org.lain.engine.player.EquipmentSlot
import org.lain.engine.player.EquipmentSlotId
import org.lain.engine.player.interaction.ProgressionAnimation
import org.lain.engine.player.interaction.ProgressionAnimationId
import org.lain.engine.script.compilation.StaticEndpointId
import org.lain.engine.world.SoundEvent
import org.lain.engine.world.SoundEventId

interface Identifiable {
    val engineId: EngineId
}

@JvmInline
@Serializable
value class ContentTypeId(val value: EngineId) : Identifiable {
    override val engineId: EngineId get() = value
}

data class ContentType<K : Identifiable, V : Any>(
    val id: ContentTypeId,
    val alias: String,
    val displayName: String? = null,
    val ephemeral: Boolean = false
) {
    companion object {
        private val builtinsByAlias = mutableMapOf<String, ContentType<*, *>>()

        val CONTENT_TYPES = register<ContentTypeId, ContentType<*, *>>("content_types", "Типы контента")
        val SOUND_EVENTS = register<SoundEventId, SoundEvent>("sound_events", "Звуковые события")
        val ITEM_PREFABS = register<ItemId, ItemPrefab>("item_prefabs", "Префабы предметов")
        val PROGRESSION_ANIMATIONS = register<ProgressionAnimationId, ProgressionAnimation>(
            "progression_animations", "Анимации прогресса"
        )
        val SCRIPTS = register<ScriptId, Script<*, *>>("scripts", "Скрипты")
        val COMPONENTS = register<ScriptComponentId, ScriptComponentType>("components", "Компоненты")
        val OPERATIONS = register<OperationId, Operation>("operations", "Операции")
        val SYSTEMS = register<ScriptSystemId, ScriptSystem>("systems", "Системы")
        val STATIC_ENDPOINTS = register<StaticEndpointId, StaticEndpoint>("endpoints", "Эндпоинты")
        val EQUIPMENT_SLOTS = register<EquipmentSlotId, EquipmentSlot>("equipment_slots", "Слоты экипировки")
        val CHAT_PIPELINES = register<ChatPipelineId, ChatPipeline>("chat_pipelines", "Чат-пайплайны")

        internal fun byAlias(alias: String): ContentType<*, *>? = builtinsByAlias[alias]

        private fun <K : Identifiable, V : Any> register(alias: String, displayName: String): ContentType<K, V> =
            ContentType<K, V>(ContentTypeId(EngineId("core/$alias")), alias, displayName).also {
                check(builtinsByAlias.put(alias, it) == null) { "Тип контента $alias уже зарегистрирован" }
            }
    }
}
