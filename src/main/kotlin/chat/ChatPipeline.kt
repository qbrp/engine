package org.lain.engine.chat

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.Component
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.require
import org.lain.engine.script.EngineId
import org.lain.engine.script.Identifiable
import org.lain.engine.util.text.AwtColorSerializer
import java.awt.Color

@JvmInline
@Serializable
value class ChatPipelineId(val value: EngineId) : Identifiable {
    constructor(str: String) : this(EngineId(str))
    override val engineId: EngineId get() = value
    override fun toString(): String = value.toString()
}

@Serializable
data class ChatPipeline(
    val id: ChatPipelineId,
    val name: String,
    @Serializable(with = AwtColorSerializer::class)
    val color: Color,
    val indicatorRange: Int?,
    val default: Boolean,
    val hotkey: ChatPipelineHotkey? = null
)

@Serializable
data class ChatPipelineHotkey(
    val key: Int,
    val modifier: Modifier
) {
    @Serializable
    enum class Modifier {
        CTRL, ALT
    }
}

@Serializable
data class ChatPipelineAvailability(
    val pipelines: MutableMap<ChatPipelineId, Boolean>
) : Component

fun EnginePlayer.isPipelineAvailable(id: ChatPipelineId) = require<ChatPipelineAvailability>()
    .pipelines[id] != false
