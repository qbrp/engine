package org.lain.engine.test.data.serialization

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.ListVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.script.ScriptValueParseException
import org.lain.engine.script.parseScriptValue

class SerializableVariantTextTest {
    @Test
    fun parsesNestedLuaTable() {
        assertEquals(
            DictionaryVariant(
                linkedMapOf(
                    StringVariant("enabled") to BoolVariant(true),
                    StringVariant("count") to IntVariant(3),
                    StringVariant("entries") to ListVariant(listOf(StringVariant("a"), NumVariant(2.5))),
                )
            ),
            "{ enabled = true, count = 3; entries = { 'a', 2.5 }, }".parseScriptValue(),
        )
    }

    @Test
    fun parsesExplicitAndImplicitKeys() {
        assertEquals(
            DictionaryVariant(
                linkedMapOf(
                    StringVariant("name") to StringVariant("test"),
                    IntVariant(1) to IntVariant(10),
                    IntVariant(4) to StringVariant("four"),
                )
            ),
            "{ name = 'test', 10, [4] = 'four' }".parseScriptValue(),
        )
    }

    @Test
    fun rejectsExecutableLuaExpressions() {
        assertThrows(ScriptValueParseException::class.java) {
            "os.execute('anything')".parseScriptValue()
        }
    }
}
