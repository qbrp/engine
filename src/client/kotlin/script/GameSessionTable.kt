package org.lain.engine.client.script

import org.lain.engine.client.GameSession
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.script.lua.luaTable

context(lua: ClientLuaScriptEngine)
fun GameSessionTable(gameSession: GameSession) = luaTable {
    "main_player"(gameSession.mainPlayer.coerceToLua())
    "audio"(lua.audioLibrary.library)
    "texture"(lua.textureLibrary)
    "chat"(ChatTable(gameSession.chat))

    function3("voice_blip") { syllablesL, propertiesL, startL ->
        luaVoiceBlip(lua.client.audioManager, startL.checkint(), syllablesL.checktable(), propertiesL).coerceToLua()
    }
}
