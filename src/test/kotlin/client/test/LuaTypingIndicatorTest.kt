package org.lain.engine.client.test

import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.client.script.ClientCallbacks
import org.lain.engine.client.script.ClientScriptContext
import org.lain.engine.client.script.TextureLibrary
import org.lain.engine.client.script.toLuaValue
import org.lain.engine.client.script.toTypingIndicatorEntry
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.PlayerId
import org.lain.engine.player.character.Look
import org.lain.engine.script.CallbackType
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.toScriptValue
import org.lain.engine.test.DummyWorld
import org.lain.engine.test.lua.LuaScriptEngineTestBase
import org.luaj.vm2.LuaTable
import java.awt.Color
import java.util.UUID

class LuaTypingIndicatorTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable
    private val playerId = PlayerId(UUID(0, 1))
    private val pipeline = ChatPipeline(ChatPipelineId("test/speech"), "Speech", Color(12, 34, 56), 32)
    private val requestedLooks = mutableListOf<Look>()
    private var loadedTexture: ResourceLocation? = null

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/typing_indicator.lua")
        requestedLooks.clear()
        loadedTexture = null
        val textures = TextureLibrary { look ->
            requestedLooks += look
            loadedTexture
        }
        lua.engineTable.set("game_session", luaTable { "texture"(textures) })
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun registersTheCallbackOnlyForClients() {
        val callback = ClientCallbacks.TYPING_INDICATOR_ENTRY_RESOLVE
        assertEquals("typing_indicator_entry_resolve", callback.id)
        assertTrue(callback in ClientCallbacks.list())
        assertFalse(callback in CallbackType.typeList)
    }

    @Test
    fun resolvesEntryWithoutAReplicatedPlayerAndUpdatesItsHeadAfterLoading() {
        val context = ClientScriptContext.TypingIndicatorEntryResolving(pipeline, playerId, null)
        val mapped = with(lua) { context.toLuaValue() }
        assertTrue(mapped.get("player").isnil())

        val result = functions.get("resolve").call(mapped)
        val entry = with(lua) { result.toScriptValue() }.toTypingIndicatorEntry()!!
        assertEquals("<gold>Typing speaker</gold>", entry.text)
        assertEquals("https://example.com/typing.png", requestedLooks.first().skin.url)
        assertNull(entry.head.texture)
        assertTrue(result.get("head").get("id").isnil())

        val texture = ResourceLocation.fromNamespaceAndPath("engine", "character_skins/typing")
        loadedTexture = texture

        assertEquals(texture, entry.head.texture)
        assertEquals(texture.toString(), result.get("head").get("id").checkjstring())
    }

    @Test
    fun mapsTheAvailablePlayerAsPlayerUserdata() {
        val world = DummyWorld()
        val player = EnginePlayer(playerId, with(world) { world.addEntity {} }, world)
        val context = ClientScriptContext.TypingIndicatorEntryResolving(pipeline, playerId, player)
        val mapped = with(lua) { context.toLuaValue() }

        assertSame(player, mapped.get("player").checkuserdata(EnginePlayer::class.java))
        assertEquals(playerId.toString(), mapped.get("player_id").checkjstring())
        assertEquals("<gold>Typing speaker</gold>", functions.get("resolve").call(mapped).get("text").checkjstring())
    }

    @Test
    fun acceptsNilAndRejectsMalformedEntries() {
        val hidden = with(lua) { functions.get("hide").call().toScriptValue() }
        assertNull(hidden.toTypingIndicatorEntry())

        val invalid = functions.get("invalid_results").call().checktable()
        for (index in 1..invalid.length()) {
            val value = with(lua) { invalid.get(index).toScriptValue() }
            assertThrows(IllegalArgumentException::class.java) { value.toTypingIndicatorEntry() }
        }
    }
}
