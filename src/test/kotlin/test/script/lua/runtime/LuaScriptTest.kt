package org.lain.engine.test.script.lua.runtime

import java.util.concurrent.CancellationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.ListVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.StringVariant
import org.lain.engine.data.Variant
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.randomPlayerId
import org.lain.engine.script.CallbackType
import org.lain.engine.script.Callbacks
import org.lain.engine.script.ExecutionResult
import org.lain.engine.script.ResourceScriptSource
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.compilation.retrieveCallbacks
import org.lain.engine.script.lua.createScript
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.scriptContext
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.Color
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.spanned
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaFunction
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaScriptTest : LuaScriptEngineTestBase() {
    private data class SumContext(val first: Int, val second: Int) : ScriptContext
    private data class NamedResult(val value: String)

    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable
    private val context = ScriptContext.ComponentMigration(Nil)

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/script_results.lua")
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun voidScriptReturnsUnitWithoutConvertingItsReturnValue() {
        for (name in listOf("no_result", "wrong_boolean", "unsupported_result", "cyclic_result")) {
            val script = lua.createScript<ScriptContext.ComponentMigration, Unit>(function(name))

            assertEquals(ExecutionResult.Success(Unit), script.execute(context), name)
        }
    }

    @Test
    fun booleanScriptPreservesTrueAndFalse() {
        for ((name, expected) in listOf("boolean_true" to true, "boolean_false" to false)) {
            val script = lua.createScript<ScriptContext.ComponentMigration, Boolean>(function(name))

            assertEquals(ExecutionResult.Success(expected), script.execute(context))
        }
    }

    @Test
    fun wrongBooleanResultBecomesFailure() {
        for (name in listOf("wrong_boolean", "no_result")) {
            val script = lua.createScript<ScriptContext.ComponentMigration, Boolean>(function(name))

            val failure = assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(context))
            assertInstanceOf(LuaError::class.java, failure.error)
        }
    }

    @Test
    fun stringListScriptReturnsNativeStringsInOrder() {
        val script = lua.createScript<ScriptContext.ComponentMigration, List<String>>(function("string_list"))

        assertEquals(ExecutionResult.Success(listOf("first", "second")), script.execute(context))
    }

    @Test
    fun emptyStringListStaysEmpty() {
        val script = lua.createScript<ScriptContext.ComponentMigration, List<String>>(function("empty_list"))

        assertEquals(ExecutionResult.Success(emptyList<String>()), script.execute(context))
    }

    @Test
    fun nullableStringListSupportsNilAndLists() {
        for ((name, expected) in listOf("no_result" to null, "string_list" to listOf("first", "second"))) {
            val script = lua.createScript<ScriptContext.ComponentMigration, List<String>?>(function(name))

            assertEquals(ExecutionResult.Success(expected), script.execute(context))
        }
    }

    @Test
    fun stringListsUseLuaStringConversion() {
        val script = lua.createScript<ScriptContext.ComponentMigration, List<String>>(function("numeric_string_list"))

        assertEquals(ExecutionResult.Success(listOf("first", "12")), script.execute(context))
    }

    @Test
    fun stringListsReadTheArrayPartOfATable() {
        val script = lua.createScript<ScriptContext.ComponentMigration, List<String>>(function("mixed_list"))

        assertEquals(ExecutionResult.Success(listOf("first")), script.execute(context))
    }

    @Test
    fun invalidStringListsBecomeFailure() {
        for (name in listOf("boolean_string_list", "wrong_boolean", "no_result")) {
            val script = lua.createScript<ScriptContext.ComponentMigration, List<String>>(function(name))

            assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(context), name)
        }
    }

    @Test
    fun variantScriptConvertsItsDynamicResult() {
        val script = lua.createScript<ScriptContext.ComponentMigration, Variant>(function("variant_result"))
        val expected = DictionaryVariant(mapOf(
            StringVariant("enabled") to BoolVariant(true),
            StringVariant("items") to ListVariant(listOf(StringVariant("first"), StringVariant("second"))),
        ))

        assertEquals(ExecutionResult.Success(expected), script.execute(context))
    }

    @Test
    fun nilRemainsAVariantForVariantScripts() {
        val script = lua.createScript<ScriptContext.ComponentMigration, Variant>(function("no_result"))

        assertEquals(ExecutionResult.Success(Nil), script.execute(context))
    }

    @Test
    fun nullableVariantConvertsNilToNull() {
        val script = lua.createScript<ScriptContext.ComponentMigration, Variant?>(function("no_result"))

        assertEquals(ExecutionResult.Success(null), script.execute(context))
    }

    @Test
    fun listResultPreservesItsElementType() {
        val integers = lua.createScript<ScriptContext.ComponentMigration, List<Int>>(function("integer_list"))
        val strings = lua.createScript<ScriptContext.ComponentMigration, List<String>>(function("integer_list"))

        assertEquals(ExecutionResult.Success(listOf(12, 34)), integers.execute(context))
        assertEquals(ExecutionResult.Success(listOf("12", "34")), strings.execute(context))
    }

    @Test
    fun nestedListResultsUseRegisteredElementReaders() {
        val script = lua.createScript<ScriptContext.ComponentMigration, List<List<Int>>>(function("nested_lists"))

        assertEquals(ExecutionResult.Success(listOf(listOf(12, 34), emptyList())), script.execute(context))
    }

    @Test
    fun customResultReaderSupportsListsAndRemainsLocalToItsEngine() {
        lua.scriptSerialization.registerResult<NamedResult> { NamedResult(it.checkjstring()) }
        val script = lua.createScript<ScriptContext.ComponentMigration, List<NamedResult>>(function("string_list"))

        assertEquals(
            ExecutionResult.Success(listOf(NamedResult("first"), NamedResult("second"))),
            script.execute(context),
        )
        val other = createLuaEngine("lua/script_results.lua")
        val error = assertThrows(IllegalStateException::class.java) {
            other.createScript<ScriptContext.ComponentMigration, NamedResult>(function("wrong_boolean"))
        }
        assertTrue(error.message.orEmpty().contains("NamedResult"))
    }

    @Test
    fun customContextWriterCanPassSeveralArguments() {
        lua.scriptSerialization.registerArguments<SumContext> {
            LuaValue.varargsOf(arrayOf(LuaValue.valueOf(it.first), LuaValue.valueOf(it.second)))
        }
        val typed = lua.createScript<SumContext, Int>(function("sum_arguments"))
        val dynamic = lua.createScript<ScriptContext, Int>(function("sum_arguments"))

        assertEquals(ExecutionResult.Success(42), typed.execute(SumContext(12, 30)))
        assertEquals(ExecutionResult.Success(42), dynamic.execute(SumContext(12, 30)))
    }

    @Test
    fun unsupportedVariantResultBecomesFailure() {
        val script = lua.createScript<ScriptContext.ComponentMigration, Variant>(function("unsupported_result"))

        val failure = assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(context))
        assertInstanceOf(IllegalStateException::class.java, failure.error)
    }

    @Test
    fun luaExecutionErrorBecomesFailure() {
        val script = lua.createScript<ScriptContext.ComponentMigration, Unit>(function("execution_error"))

        val failure = assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(context))
        assertInstanceOf(LuaError::class.java, failure.error)
        assertTrue(failure.error.message.orEmpty().contains("script failure"))
    }

    @Test
    fun argumentConversionErrorBecomesFailure() {
        val script = lua.createScript<ScriptContext, Unit>(function("boolean_true"))

        val failure = assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(object : ScriptContext {}))
        assertInstanceOf(IllegalStateException::class.java, failure.error)
    }

    @Test
    fun resultConversionPreservesTheOriginalException() {
        val expected = IllegalArgumentException("invalid script result")
        lua.scriptSerialization.registerResult<String> { throw expected }
        val script = lua.createScript<ScriptContext.ComponentMigration, String>(function("boolean_true"))

        val failure = assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(context))
        assertSame(expected, failure.error)
    }

    @Test
    fun cancellationIsNotConvertedToFailure() {
        val expected = CancellationException("cancelled")
        lua.scriptSerialization.registerResult<Unit> { throw expected }
        val script = lua.createScript<ScriptContext.ComponentMigration, Unit>(function("boolean_true"))

        assertSame(expected, assertThrows(CancellationException::class.java) { script.execute(context) })
    }

    @Test
    fun fatalErrorsAreNotConvertedToFailure() {
        val expected = AssertionError("fatal")
        lua.scriptSerialization.registerResult<Unit> { throw expected }
        val script = lua.createScript<ScriptContext.ComponentMigration, Unit>(function("boolean_true"))

        assertSame(expected, assertThrows(AssertionError::class.java) { script.execute(context) })
    }

    @Test
    fun callbacksResolveResultReaderFromTheirSignature() {
        val type = CallbackType<ScriptContext.ComponentMigration, Boolean>("test_boolean")
        val table = LuaTable().apply { set(type.id, function("wrong_boolean")) }
        val callbacks = Callbacks(with(lua) { table.retrieveCallbacks(listOf(type)) })

        val script = requireNotNull(callbacks.of(type))
        assertInstanceOf(ExecutionResult.Failure::class.java, script.execute(context))
    }

    @Test
    fun chatInputCallbackDoesNotRequireAReturnValue() {
        val world = DummyWorld()
        val player = EnginePlayer(randomPlayerId(), world.addEntity(), world)
        val pipeline = ChatPipeline(ChatPipelineId("test/chat"), "Test", Color.WHITE, null)
        val script = lua.createScript(CallbackType.CHAT_INPUT, function("no_result"))

        assertEquals(
            ExecutionResult.Success(Unit),
            script.execute(ScriptContext.ChatInput(player, Literal("message").spanned(), pipeline)),
        )
    }

    @Test
    fun characterLoadCallbackReceivesThePlayerAndReturnsUnit() {
        val world = DummyWorld()
        val player = EnginePlayer(randomPlayerId(), world.addEntity(), world)
        val function = lua.globals.loadScript(ResourceScriptSource("lua/character_load.lua")).call().checkfunction()
        val callback = lua.createScript(CallbackType.CHARACTER_LOAD, function)

        assertEquals(ExecutionResult.Success(Unit), callback.execute(player.scriptContext))
        assertSame(player, lua.globals.get("character_load_player").checkuserdata())
        assertEquals(1, lua.globals.get("character_load_count").checkint())
    }

    @Test
    fun callbackSignaturesCannotBeSubstitutedByReusingAnId() {
        val booleanType = CallbackType<ScriptContext.ComponentMigration, Boolean>("test_result")
        val stringType = CallbackType<ScriptContext.ComponentMigration, String>("test_result")
        val script = lua.createScript(booleanType, function("boolean_true"))
        val callbacks = Callbacks(mapOf(booleanType to script))

        assertNull(callbacks.of(stringType))
        assertEquals(ExecutionResult.Success(true), requireNotNull(callbacks.of(booleanType)).execute(context))
    }

    private fun function(name: String): LuaFunction = functions.get(name).checkfunction()
}
