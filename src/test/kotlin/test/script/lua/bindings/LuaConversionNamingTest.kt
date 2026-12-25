package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.script.EngineId
import org.lain.engine.script.ResourceScriptSource
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.library.engineIdOrNull
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toKotlin
import org.lain.engine.script.lua.userdataOrNull
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.jse.JsePlatform

class LuaConversionNamingTest {
    @Test
    fun nullableUserdataExtractionDoesNotThrowOnMismatchedTypes() {
        val id = EngineId("test")
        val value = LuaValue.userdataOf(id)
        assertSame(id, value.userdataOrNull<EngineId>())
        assertSame(id, value.engineIdOrNull())
        assertSame(id, value.checkUserdata<EngineId>())
        for (invalid in listOf(LuaValue.NIL, LuaValue.valueOf("test"), LuaValue.userdataOf(Any()))) {
            assertNull(invalid.userdataOrNull<EngineId>())
            assertNull(invalid.engineIdOrNull())
            assertThrows<LuaError> { invalid.checkUserdata<EngineId>() }
        }
    }

    @Test
    fun kotlinConversionRejectsFunctionsWithoutExecutingThem() {
        val globals = JsePlatform.standardGlobals()
        val function = globals.loadScript(ResourceScriptSource("lua/conversion_rejected_function.lua")).call()
        assertThrows<IllegalStateException> { function.toKotlin() }
        assertTrue(globals.get("conversion_function_called").isnil())
    }
}
