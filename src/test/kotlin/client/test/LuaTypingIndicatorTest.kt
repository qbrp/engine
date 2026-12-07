package org.lain.engine.client.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.client.account.LookTextureManager
import org.lain.engine.client.chat.toTypingIndicatorEntry
import org.lain.engine.client.script.LookTextureReference
import org.lain.engine.player.character.Look
import org.lain.engine.player.character.Skin
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toDynamicSnapshot
import org.lain.engine.test.lua.LuaScriptEngineTestBase
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import java.net.http.HttpClient

class LuaTypingIndicatorTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/typing_indicator.lua")
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun acceptsTextAndPreservesHeadReference() = withHeadReference { head ->
        val result = functions.get("entry").call(LuaUserdata(head))
        val entry = with(lua) { result.toDynamicSnapshot() }.toTypingIndicatorEntry()!!

        assertEquals("<gold>Typing speaker</gold>", entry.text)
        assertSame(head, entry.head)
    }

    @Test
    fun acceptsNilToHideIndicator() {
        val hidden = with(lua) { functions.get("hide").call().toDynamicSnapshot() }
        assertNull(hidden.toTypingIndicatorEntry())
    }

    @Test
    fun rejectsMalformedEntries() = withHeadReference { head ->
        val invalid = functions.get("invalid_results").call(LuaUserdata(head), LuaUserdata(head.look)).checktable()
        for (key in invalid.keys()) {
            val value = with(lua) { invalid.get(key).toDynamicSnapshot() }
            assertThrows(IllegalArgumentException::class.java, { value.toTypingIndicatorEntry() }, key.tojstring())
        }
    }

    private fun withHeadReference(block: (LookTextureReference) -> Unit) {
        HttpClient.newHttpClient().use { httpClient ->
            LookTextureManager(httpClient).use { textures ->
                val look = Look("typing", "Typing look", Skin("https://example.com/typing.png"), "", false)
                block(LookTextureReference(textures, look))
            }
        }
    }
}
