package org.lain.engine.mc.compat

import com.wildfire.main.WildfireGender
import net.minecraft.server.level.ServerPlayer
import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.iterate
import org.lain.engine.Constants.GENDER_MOD_AVAILABLE
import org.lain.engine.mc.ecs.MinecraftPlayer
import org.lain.engine.player.AttributeType
import org.lain.engine.player.EnginePlayerModel
import org.lain.engine.player.PlayerComponent
import org.lain.engine.player.attributes
import org.lain.engine.player.getTyped
import org.lain.engine.player.character.AppliedCharacter
import org.lain.engine.player.character.BiologicalSex
import org.lain.engine.world.World

internal val GENDER_TYPES = listOf(
    AttributeType.BREAST_SIZE,
    AttributeType.BREASTS_BOUNCE,
    AttributeType.BREASTS_CLEAVAGE,
    AttributeType.BREASTS_OFFSET,
)

fun World.tickGenderSystem() {
    if (!GENDER_MOD_AVAILABLE) return

    iterate<MinecraftPlayer, PlayerComponent, EnginePlayerModel> { entity, minecraft, (player), model ->
        val serverPlayer = if (isClient) {
            null
        } else {
            minecraft.entity as? ServerPlayer ?: return@iterate
        }
        val sex = entity.getComponent<AppliedCharacter>()?.character?.data?.profile?.biologicalSex ?: BiologicalSex.MALE
        val currentGender = WildfireGender.getPlayerById(player.id.value)?.gender

        val attributes = player.attributes
        val attributesChanged = GENDER_TYPES.any { type -> attributes.lastTick.getTyped(type) != attributes.effective.getTyped(type) }

        if (currentGender == sex.wildfireGender && !attributesChanged) return@iterate
        val breastsSize = attributes.effective.getTyped(AttributeType.BREAST_SIZE)
        val breastsBounce = attributes.effective.getTyped(AttributeType.BREASTS_BOUNCE)
        val breastsCleavage = attributes.effective.getTyped(AttributeType.BREASTS_CLEAVAGE)
        val breastsOffset = attributes.effective.getTyped(AttributeType.BREASTS_OFFSET)

        if (serverPlayer != null) {
            syncPlayerGenderConfig(serverPlayer, sex, breastsSize, breastsBounce, breastsCleavage, breastsOffset)
        } else {
            applyGenderConfig(player.id, sex, breastsSize, breastsBounce, breastsCleavage, breastsOffset)
        }
    }
}
