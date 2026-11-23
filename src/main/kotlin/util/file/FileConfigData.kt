package org.lain.engine.util.file

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.lain.engine.server.ServerId

@Serializable
data class ServerConfig(
    val server: ServerId,
    @SerialName("require_identical_namespaces") val requireIdenticalNamespaces: Boolean = true,
    @SerialName("write_compilation_manifest") val writeCompilationManifest: Boolean = true,
    val chat: ChatConfig,
    val player: PlayerConfig,
    @SerialName("item_autosave_period") val itemAutosavePeriod: Int, // в секундах
)

//// CHAT CONFIG

@Serializable
data class ChatConfig(
    val channels: Map<String, ChannelConfig>,
    val placeholders: Map<String, String> = mapOf(),
    val pm: String,
    val join: ExclamationMessageConfig,
    val leave: ExclamationMessageConfig,
    val advancements: Boolean,
    val acoustic: RealisticAcousticConfig
)

@Serializable
data class ExclamationMessageConfig(
    val enabled: Boolean,
    val message: String,
)

// Channels

@Serializable
data class ChannelConfig(
    val format: String,
    val name: String? = null,
    val prefix: String? = null,
    val regex: RegexConfig? = null,
    val global: Boolean = false,
    val distance: Int? = null,
    val spectator: Boolean = false,
    val notify: Boolean = false,
    val permission: Boolean = false,
    val heads: Boolean = false,
    val background: String? = null,
    @SerialName("type_radius") val chatTypeRadius: Int? = null,
    @SerialName("type_indicator") val chatTypeIndicator: Boolean = true,
)

@Serializable
data class RegexConfig(
    val exp: String,
    val remove: String? = null
)

// Acoustic

@Serializable
data class RealisticAcousticConfig(
    val formatting: List<AcousticLevelConfig>,
    val distortion: DistortionConfig,
    val passability: AcousticBlockConfig,
    val simulation: AcousticSimulationConfig,
    val volume: AcousticVolumeConfig
)

@Serializable
data class AcousticLevelConfig(
    val volume: Float,
    val multiplier: Float = 1f,
    @SerialName("input_placeholders") val inputPlaceholders: Map<String, String> = mapOf(),
    @SerialName("output_placeholders") val outputPlaceholders: Map<String, String> = mapOf()
)

@Serializable
data class AcousticVolumeConfig(
    @SerialName("hearing-threshold") val hearingThreshold: Float,
    val max: Float,
    val attenuation: Float
)

@Serializable
data class AcousticBlockConfig(
    val solid: Float,
    val air: Float,
    val partial: Float,
    val blocks: Map<String, Float> = mapOf(),
    val tags: Map<String, Float> = mapOf(),
)

@Serializable
data class AcousticSimulationConfig(
    val range: Int,
    @SerialName("performance-debug") val performanceDebug: Boolean,
    @SerialName("rebuild-debug") val rebuildDebug: Boolean = false,
)

@Serializable
data class DistortionConfig(
    val threshold: Float,
    val artifacts: List<Char>
)

//// PLAYER CONFIG


@Serializable
data class PlayerConfig(
    val damage: Boolean,
    @SerialName("spectate_on_join") val spectateOnJoin: Boolean = true,
    val adventure: Boolean = false
)
