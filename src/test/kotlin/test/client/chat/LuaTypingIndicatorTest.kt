package org.lain.engine.test.client.chat

import java.net.http.HttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.client.account.LookTextureManager
import org.lain.engine.client.chat.TypingIndicatorEntry
import org.lain.engine.client.script.LookTextureReference
import org.lain.engine.client.script.registerClientScriptResults
import org.lain.engine.data.Nil
import org.lain.engine.player.character.Look
import org.lain.engine.player.character.Skin
import org.lain.engine.script.ExecutionResult
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.createScript
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata

class LuaTypingIndicatorTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/typing_indicator.lua")
        lua.scriptSerialization.registerClientScriptResults()
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun acceptsTextAndPreservesHeadReference() = withHeadReference { head ->
        val result = functions.get("entry").call(LuaUserdata(head))
        val entry = lua.scriptSerialization.readResult<TypingIndicatorEntry?>(result)!!

        assertEquals("<gold>Typing speaker</gold>", entry.text)
        assertSame(head, entry.head)
    }

    @Test
    fun numericTextUsesLuaStringConversion() = withHeadReference { head ->
        val result = functions.get("numeric_entry").call(LuaUserdata(head))
        val entry = lua.scriptSerialization.readResult<TypingIndicatorEntry?>(result)!!

        assertEquals("123", entry.text)
        assertSame(head, entry.head)
    }

    @Test
    fun acceptsNilToHideIndicator() {
        val hidden = functions.get("hide").call()
        assertNull(lua.scriptSerialization.readResult<TypingIndicatorEntry?>(hidden))
    }

    @Test
    fun rejectsMalformedEntries() = withHeadReference { head ->
        val invalid = functions.get("invalid_results").call(LuaUserdata(head), LuaUserdata(head.look)).checktable()
        for (key in invalid.keys()) {
            val value = invalid.get(key)
            assertThrows(RuntimeException::class.java, {
                lua.scriptSerialization.readResult<TypingIndicatorEntry?>(value)
            }, key.tojstring())
        }
    }

    @Test
    fun typedScriptPreservesTheOriginalHeadReference() = withHeadReference { head ->
        val function = functions.get("entry_callback").call(LuaUserdata(head)).checkfunction()
        val script = lua.createScript<ScriptContext.ComponentMigration, TypingIndicatorEntry?>(function)

        val result = script.execute(ScriptContext.ComponentMigration(Nil))

        assertInstanceOf(ExecutionResult.Success::class.java, result)
        assertEquals("<gold>Typing speaker</gold>", result.getOrNull()?.text)
        assertSame(head, result.getOrNull()?.head)
    }

    @Test
    fun typedScriptPreservesNilAsASuccessfulNull() {
        val script = lua.createScript<ScriptContext.ComponentMigration, TypingIndicatorEntry?>(functions.get("hide").checkfunction())

        assertEquals(ExecutionResult.Success(null), script.execute(ScriptContext.ComponentMigration(Nil)))
    }

    @Test
    fun malformedResultIsReturnedAsFailure() {
        val script = lua.createScript<ScriptContext.ComponentMigration, TypingIndicatorEntry?>(functions.get("invalid_callback").checkfunction())

        val result = script.execute(ScriptContext.ComponentMigration(Nil))

        val failure = assertInstanceOf(ExecutionResult.Failure::class.java, result)
        assertInstanceOf(LuaError::class.java, failure.error)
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
