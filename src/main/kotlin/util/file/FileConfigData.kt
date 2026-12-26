package org.lain.engine.util.file

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.lain.engine.server.ServerId

@Serializable
data class ServerConfig(
    val server: ServerId,
    @SerialName("require_identical_namespaces") val requireIdenticalNamespaces: Boolean = true,
    @SerialName("write_compilation_manifest") val writeCompilationManifest: Boolean = true,
    @SerialName("chat") val chatLegacy: LegacyChatConfig? = null,
    val acoustic: RealisticAcousticConfig = chatLegacy?.acoustic!!,
    val player: PlayerConfig,
    @SerialName("item_autosave_period") val itemAutosavePeriod: Int, // в секундах
)

//// CHAT CONFIG

@Serializable
data class LegacyChatConfig(
    val acoustic: RealisticAcousticConfig
)

// Acoustic

@Serializable
data class RealisticAcousticConfig(
    val passability: AcousticBlockConfig,
    val simulation: AcousticSimulationConfig,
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

//// PLAYER CONFIG


@Serializable
data class PlayerConfig(
    val damage: Boolean,
    @SerialName("spectate_on_join") val spectateOnJoin: Boolean = true,
    val adventure: Boolean = false
)
