package org.lain.engine.client.script

import org.lain.engine.client.chat.TypingIndicatorEntry
import org.lain.engine.script.lua.LuaScriptSerializerRegistry
import org.lain.engine.script.lua.asUserdataOrThrow

fun LuaScriptSerializerRegistry.registerClientScriptResults() {
    registerResult<TypingIndicatorEntry> { value ->
        val table = value.checktable()
        TypingIndicatorEntry(
            table.get("text").checkjstring(),
            table.get("head").asUserdataOrThrow<LookTextureReference>(),
        )
    }
}
