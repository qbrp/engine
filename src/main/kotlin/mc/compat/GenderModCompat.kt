package org.lain.engine.mc.compat

import com.wildfire.main.WildfireGender
import com.wildfire.main.Gender
import com.wildfire.main.config.Configuration
import com.wildfire.main.config.FloatConfigKey
import com.wildfire.main.entitydata.PlayerConfig
import com.wildfire.main.networking.WildfireSync
import net.minecraft.server.level.ServerPlayer
import org.lain.engine.mc.engineId
import org.lain.engine.player.PlayerId
import org.lain.engine.player.character.BiologicalSex
import org.lain.engine.player.character.CharacterProfile
import java.util.UUID
import org.lain.engine.util.math.Vec2

fun syncPlayerGenderConfig(
    serverPlayer: ServerPlayer,
    sex: BiologicalSex,
    breastsSize: Float,
    bounce: Float,
    cleavage: Float,
    offset: Vec2,
) {
    val config = applyGenderConfig(serverPlayer.engineId, sex, breastsSize, bounce, cleavage, offset)
    WildfireSync.sendToAllClients(serverPlayer, config)
}

fun FloatConfigKey.normalized(value: Float) = minInclusive + (value * (maxInclusive - minInclusive))

fun applyGenderConfig(
    playerId: PlayerId,
    sex: BiologicalSex,
    breastsSize: Float,
    bounce: Float? = null,
    cleavage: Float? = null,
    offset: Vec2? = null,
): PlayerConfig {
    val config = WildfireGender.getOrAddPlayerById(playerId.value)
    config.updateGender(sex.wildfireGender)
    config.updateBustSize(breastsSize)
    bounce?.let { config.updateBounceMultiplier(Configuration.BOUNCE_MULTIPLIER.normalized(it)) }
    cleavage?.let { config.breasts.updateCleavage(Configuration.BREASTS_CLEAVAGE.normalized(it)) }
    offset?.let {
        config.breasts.updateXOffset(offset.x)
        config.breasts.updateXOffset(offset.y)
    }
    return config
}

fun updateCharacterEntity(character: CharacterProfile, uuid: UUID) {
    applyGenderConfig(PlayerId(uuid), character.biologicalSex, character.appearance.breastSize)
}

fun removeGenderCacheEntry(uuid: UUID) {
    WildfireGender.PLAYER_CACHE.remove(uuid)
}

internal val BiologicalSex.wildfireGender
    get() = when (this) {
        BiologicalSex.MALE -> Gender.MALE
        BiologicalSex.FEMALE -> Gender.FEMALE
        BiologicalSex.OTHER -> Gender.OTHER
    }
