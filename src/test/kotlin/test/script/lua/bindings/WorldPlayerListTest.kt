package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.world.World
import org.luaj.vm2.LuaTable
import java.util.UUID

class WorldPlayerListTest : LuaScriptEngineTestBase() {
    private fun World.player() = EnginePlayer(PlayerId(UUID.randomUUID()), addEntity(), this)

    context(lua: LuaScriptEngine)
    private fun assertPlayers(table: LuaTable, vararg players: EnginePlayer) {
        assertEquals(players.size, table.keys().size)
        assertEquals(players.size, table.length())
        assertTrue(table.rawget(0).isnil())
        players.forEachIndexed { index, player ->
            assertTrue(table.rawget(index + 1) === player.toLuaUserdata(), "Player at Lua index ${index + 1}")
        }
        assertTrue(table.rawget(players.size + 1).isnil())
    }

    @Test
    fun existingPlayersPopulateTheCachedTable() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val first = world.player()
        val second = world.player()
        world.players.addAll(listOf(first, second))
        val worldL = world.toLuaUserdata()
        val playersL = worldL.get("players").checktable()
        assertPlayers(playersL, first, second)
        assertSame(playersL, worldL.get("players"))
        assertSame(playersL, world.toLuaUserdata().get("players"))
    }

    @Test
    fun appendingToEmptyListUpdatesThePreviouslyReturnedTable() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val playersL = world.toLuaUserdata().get("players").checktable()
        assertPlayers(playersL)
        val first = world.player()
        val second = world.player()
        world.players.add(first)
        assertPlayers(playersL, first)
        world.players.add(second)
        assertPlayers(playersL, first, second)
        assertSame(playersL, world.toLuaUserdata().get("players"))
    }

    @Test
    fun insertionAtBeginningAndMiddleShiftsFollowingPlayers() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val first = world.player()
        val second = world.player()
        val third = world.player()
        world.players.add(third)
        val playersL = world.toLuaUserdata().get("players").checktable()
        world.players.add(0, first)
        assertPlayers(playersL, first, third)
        world.players.add(1, second)
        assertPlayers(playersL, first, second, third)
    }

    @Test
    fun removingPlayersKeepsTheListContiguousAndRemovesTheTail() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val first = world.player()
        val second = world.player()
        val third = world.player()
        world.players.addAll(listOf(first, second, third))
        val playersL = world.toLuaUserdata().get("players").checktable()
        world.players.removeAt(1)
        assertPlayers(playersL, first, third)
        world.players.removeAt(0)
        assertPlayers(playersL, third)
        world.players.remove(third)
        assertPlayers(playersL)
    }

    @Test
    fun replacingPlayersPreservesOtherEntriesAndTheTable() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val first = world.player()
        val second = world.player()
        val replacement = world.player()
        world.players.addAll(listOf(first, second))
        val playersL = world.toLuaUserdata().get("players").checktable()
        world.players[0] = replacement
        assertPlayers(playersL, replacement, second)
        world.players[1] = first
        assertPlayers(playersL, replacement, first)
        assertSame(playersL, world.toLuaUserdata().get("players"))
    }

    @Test
    fun clearAndRefillKeepTheSameTableAndDoNotAffectOtherWorlds() = with(createLuaEngine("lua/scene_components.lua")) {
        val world = DummyWorld()
        val otherWorld = DummyWorld()
        val first = world.player()
        val other = otherWorld.player()
        world.players.add(first)
        otherWorld.players.add(other)
        val playersL = world.toLuaUserdata().get("players").checktable()
        val otherPlayersL = otherWorld.toLuaUserdata().get("players").checktable()
        world.players.clear()
        assertPlayers(playersL)
        assertPlayers(otherPlayersL, other)
        world.players.clear()
        val replacement = world.player()
        world.players.addAll(listOf(first, replacement))
        assertPlayers(playersL, first, replacement)
        assertPlayers(otherPlayersL, other)
        assertSame(playersL, world.toLuaUserdata().get("players"))
    }
}
