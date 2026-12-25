package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import java.util.UUID

class PlayerTableTest : LuaScriptEngineTestBase() {
    @Test
    fun playerWrappersAreCachedByInstanceAndRemovedWithTheirWorld() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val otherWorld = DummyWorld()
        val id = PlayerId(UUID.randomUUID())
        val first = EnginePlayer(id, world.addEntity(), world)
        val replacement = EnginePlayer(id, world.addEntity(), world)
        val other = EnginePlayer(id, otherWorld.addEntity(), otherWorld)
        val firstL = first.toLuaUserdata()
        val replacementL = replacement.toLuaUserdata()
        val otherL = other.toLuaUserdata()
        assertSame(firstL, first.toLuaUserdata())
        assertNotSame(firstL, replacementL)
        assertSame(playerMetaTable, firstL.getmetatable())

        removePlayer(first)
        assertNotSame(firstL, first.toLuaUserdata())
        assertSame(replacementL, replacement.toLuaUserdata())

        removeWorld(world)
        assertNotSame(replacementL, replacement.toLuaUserdata())
        assertSame(otherL, other.toLuaUserdata())
    }
}
