package org.lain.engine.test.gameplay.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.player.AttributeType
import org.lain.engine.player.Attributes
import org.lain.engine.player.EnginePlayerModel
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
import org.lain.engine.player.getTyped
import org.lain.engine.player.scale
import org.lain.engine.player.tickPlayerModelSystem
import org.lain.engine.test.support.EngineTest
import org.lain.engine.test.support.TestEngineSimulation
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
            val attributes = Attributes(
                effective = mutableMapOf(
                    AttributeType.HEIGHT.id to 2f,
                    AttributeType.SCALE.id to 1.2f,
                    AttributeType.BREAST_SIZE.id to 0.6f,
                ),
                lastTick = mutableMapOf(AttributeType.BREAST_SIZE.id to 0.2f),
            )
            val originalEffective = attributes.effective.toMap()
            val originalLastTick = attributes.lastTick.toMap()
            val entity = with(world) {
                world.addEntity {
                    setComponent(model)
                    setComponent(first)
                    setComponent(attributes)
                }
            }

            world.tickPlayerModelSystem()

            assertEquals(CharacterHeight(2f).scale * 1.2f, model.scale)
            assertEquals(originalEffective, attributes.effective)
            assertEquals(originalLastTick, attributes.lastTick)
            assertEquals(0.6f, attributes.effective.getTyped(AttributeType.BREAST_SIZE))
            assertEquals(0.2f, attributes.lastTick.getTyped(AttributeType.BREAST_SIZE))
            with(world) { entity.setComponent(second) }
            world.tickPlayerModelSystem()

            assertEquals(0.6f, attributes.effective.getTyped(AttributeType.BREAST_SIZE))
            assertEquals(CharacterHeight(2f).scale * 1.2f, model.scale)
            assertEquals(0.2f, attributes.lastTick.getTyped(AttributeType.BREAST_SIZE))

            attributes.effective[AttributeType.HEIGHT.id] = 2.5f
            world.tickPlayerModelSystem()
            assertEquals(CharacterHeight(2.5f).scale * 1.2f, model.scale)
            attributes.effective[AttributeType.SCALE.id] = 1.5f
            world.tickPlayerModelSystem()
            assertEquals(CharacterHeight(2.5f).scale * 1.5f, model.scale)
            attributes.effective[AttributeType.SCALE.id] = 1.2f
            attributes.effective[AttributeType.HEIGHT.id] = 2f
            world.tickPlayerModelSystem()
            assertEquals(CharacterHeight(2f).scale * 1.2f, model.scale)
            assertEquals(originalEffective, attributes.effective)
            assertEquals(originalLastTick, attributes.lastTick)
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
