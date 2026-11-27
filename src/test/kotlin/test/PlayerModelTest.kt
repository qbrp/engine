package org.lain.engine.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.player.EnginePlayerModel
import org.lain.engine.player.PlayerAttributes
import org.lain.engine.player.AttributeType
import org.lain.engine.script.SNumber
import org.lain.engine.player.character.AppliedCharacter
import org.lain.engine.player.character.BiologicalCategory
import org.lain.engine.player.character.BiologicalSex
import org.lain.engine.player.character.BodyType
import org.lain.engine.player.character.CharacterAppearance
import org.lain.engine.player.character.CharacterData
import org.lain.engine.player.character.CharacterGradientName
import org.lain.engine.player.character.CharacterHeight
import org.lain.engine.player.character.CharacterProfile
import org.lain.engine.player.character.Look
import org.lain.engine.player.character.OwnedCharacterId
import org.lain.engine.player.character.ServerCharacterData
import org.lain.engine.player.character.ServerCharacterId
import org.lain.engine.player.character.Skin
import org.lain.engine.player.scale
import org.lain.engine.player.tickPlayerModelSystem
import org.lain.engine.util.Color
import org.lain.engine.world.World
import org.lain.engine.world.WorldId

class PlayerModelTest : EngineTest() {
    @Test
    fun serverAndClientModelsDeriveScaleFromAttributesInsteadOfTheProfile() {
        for (isClient in listOf(false, true)) {
            val world = World(WorldId("model-test"), TestEngineSimulation(isClient = isClient))
            val model = EnginePlayerModel()
            val first = character(0.5f)
            val second = character(0.8f)
            val attributes = PlayerAttributes(
                base = mutableMapOf(
                    AttributeType.HEIGHT.id to SNumber(2.0),
                    AttributeType.SCALE.id to SNumber(1.2),
                    AttributeType.BREAST_SIZE.id to SNumber(0.6),
                ),
                overrides = mutableMapOf(),
                lastTick = mutableMapOf(AttributeType.BREAST_SIZE.id to SNumber(0.2)),
            )
            val originalAttributes = attributes.copy()
            val entity = with(world) {
                world.addEntity {
                    setComponent(model)
                    setComponent(first)
                    setComponent(attributes)
                }
            }

            world.tickPlayerModelSystem()

            assertEquals(CharacterHeight(2f).scale * 1.2f, model.scale)
            assertEquals(originalAttributes, attributes)
            assertEquals(0.6f, attributes.getEffectiveFloat(AttributeType.BREAST_SIZE))
            assertEquals(SNumber(0.2), attributes.lastTickOrDefault(AttributeType.BREAST_SIZE))
            with(world) { entity.setComponent(second) }
            world.tickPlayerModelSystem()

            assertEquals(0.6f, attributes.getEffectiveFloat(AttributeType.BREAST_SIZE))
            assertEquals(CharacterHeight(2f).scale * 1.2f, model.scale)
            assertEquals(SNumber(0.2), attributes.lastTickOrDefault(AttributeType.BREAST_SIZE))

            val custom = attributes.overrides
            custom[AttributeType.HEIGHT.id] = SNumber(2.5)
            world.tickPlayerModelSystem()
            assertEquals(CharacterHeight(2.5f).scale * 1.2f, model.scale)
            custom[AttributeType.SCALE.id] = SNumber(1.5)
            world.tickPlayerModelSystem()
            assertEquals(CharacterHeight(2.5f).scale * 1.5f, model.scale)
            custom.remove(AttributeType.SCALE.id)
            custom.remove(AttributeType.HEIGHT.id)
            world.tickPlayerModelSystem()
            assertEquals(CharacterHeight(2f).scale * 1.2f, model.scale)
            assertEquals(originalAttributes, attributes)
            assertTrue(custom.isEmpty())
        }
    }

    private fun character(breastSize: Float): AppliedCharacter {
        val id = ServerCharacterId("test-character")
        val look = Look("base", "Основной", Skin("https://example.com/skin.png"), "", true)
        val profile = CharacterProfile(
            CharacterGradientName("Персонаж", Color.WHITE), BiologicalCategory.HUMAN, BiologicalSex.FEMALE,
            "Описание", CharacterHeight(1.75f), BodyType.NORMAL, CharacterAppearance(breastSize, 2),
        )
        return AppliedCharacter(
            ServerCharacterData(id, CharacterData(profile, listOf(look), look)),
            OwnedCharacterId.server(id),
        )
    }
}
