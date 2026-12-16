package org.lain.engine.util.file

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.decodeFromStream
import net.minecraft.core.registries.Registries
import org.lain.engine.mc.server.EngineMinecraftServer
import org.lain.engine.mc.*
import org.lain.engine.server.ServerGlobals
import java.io.File
import java.nio.file.Path
import kotlin.io.path.inputStream
import kotlin.jvm.optionals.getOrNull

inline fun <reified T> Yaml.readFile(file: File): T =
    file.inputStream().use { decodeFromStream<T>(it) }

inline fun <reified T> Yaml.readFile(path: Path): T =
    path.inputStream().use { decodeFromStream<T>(it) }

private val lenientYaml = Yaml(configuration = YamlConfiguration(strictMode = false))

fun loadOrCreateServerConfig(file: File = FileSystem.serverConfig): ServerConfig {
    if (!file.exists()) {
        file.writeText(requireNotNull(FileSystem.builtinResource(FileSystem.SERVER_CONFIG_NAME)).readText())
    }
    return lenientYaml.readFile(file)
}

fun EngineMinecraftServer.applyConfig(config: ServerConfig) {
    val engine = this.engine
    val chat = config.chatLegacy

    val blockAcousticConfig = chat.acoustic.passability
    val blocks = blockAcousticConfig.blocks.map { (id, value) -> parseId(id) to value }.toMap()
    val tags = blockAcousticConfig.tags.map { (id, value) -> blockTag(id) to value }.toMap()

    // Проверка
    val unidentifiedBlocks = mutableListOf<McIdentifier>()
    blocks.forEach { (blockId, value) ->
        if (registryOf(Registries.BLOCK).getOptional(blockId).getOrNull() == null) {
            unidentifiedBlocks += blockId
        }
    }
    if (unidentifiedBlocks.isNotEmpty()) {
        error("Указана акустика для несуществующих блоков: ${unidentifiedBlocks.joinToString(", ")}")
    }

    acousticSimulator.acousticBlockData.set(
        AcousticBlockData(
            blockAcousticConfig.solid,
            blockAcousticConfig.air,
            blockAcousticConfig.partial,
            blocks,
            tags
        )
    )
    val simulationConfig = chat.acoustic.simulation
    acousticSimulator.range.set(simulationConfig.range)
    acousticSimulator.performanceDebug.set(simulationConfig.performanceDebug)
    acousticSimulator.rebuildDebug = simulationConfig.rebuildDebug

    engine.updateGlobals {
        ServerGlobals(
            it.serverId,
            it.savePath,
            it.playerSynchronizationRadius,
            it.playerDesynchronizationThreshold,
            config.requireIdenticalNamespaces,
            config.player.spectateOnJoin,
            config.player.adventure
        )
    }

    ServerMixin.vanillaDamageEnabled = config.player.damage
}

fun EngineMinecraftServer.applyConfigCatching(config: ServerConfig) {
    try {
        applyConfig(config)
    } catch (e: Throwable) {
        FileSystem.LOGGER.error("Возникла ошибка применения конфигурации ${FileSystem.serverConfig.path}", e)
    }
}
