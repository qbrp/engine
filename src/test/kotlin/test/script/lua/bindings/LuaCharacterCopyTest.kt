package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.lain.engine.player.character.*
import org.lain.engine.script.lua.library.ecs.AppliedCharacterBinding
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.test.support.TestComponentWorld
import org.lain.engine.util.Color
import org.luaj.vm2.LuaValue

class LuaCharacterCopyTest : LuaScriptEngineTestBase() {
    @Test
    fun copiedCharacterTableDoesNotMutateTheReadOnlyComponent() {
        val lua = createLuaEngine("lua/character_copy.lua")
        val binding = AppliedCharacterBinding()
        val entity = TestComponentWorld().addEntity()
        val look = Look("base", "Base", Skin(""), "", true)
        val character = ServerCharacterData(
            ServerCharacterId("test"),
            CharacterData(
                CharacterProfile(
                    CharacterGradientName("Test", Color.WHITE), BiologicalCategory.HUMAN,
                    BiologicalSex.FEMALE, "Appearance", CharacterHeight(1.7f),
                    BodyType.NORMAL, CharacterAppearance(0.5f, 2),
                ),
                listOf(look), look,
            ),
        )
        val original = AppliedCharacter(character, OwnedCharacterId.server(character.id))
        val value = with(lua) { binding.toLuaValue(null, entity, original) }
        val copy = lua.globals.loadScript(lua.entrypoint).call().call(value, LuaValue.valueOf(0.01))
        assertNotSame(value, copy)
        assertNotSame(value["appearance"], copy["appearance"])
        assertEquals(1.7f, original.character.data.profile.height.meters)
        assertEquals(1.7, value["height"].checkdouble(), 0.00001)
        assertEquals(1.71, copy["height"].checkdouble(), 0.00001)
        assertEquals(look.id, copy["base_look"]["id"].checkjstring())
        copy["appearance"].set("breastSize", LuaValue.valueOf(9))
        assertEquals(0.5, value["appearance"]["breastSize"].checkdouble())
        assertEquals(0.5f, original.character.data.profile.appearance.breastSize)
        assertNull(with(lua) { binding.fromLua(entity, copy) })
    }
}
