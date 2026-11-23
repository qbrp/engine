package org.lain.engine.client.script

import org.lain.engine.client.chat.Syllable
import org.lain.engine.player.VoiceProperties
import org.lain.engine.script.lua.nullable
import org.luaj.vm2.LuaTable

fun LuaTable.toVoiceProperties() = VoiceProperties(
    speed = get("speed").nullable()?.checknumber()?.tofloat() ?: 0.6f,
    pitch = get("pitch").nullable()?.checknumber()?.tofloat() ?: 1.7f,
    randomization = get("randomness").nullable()?.checknumber()?.tofloat() ?: 0.7f,
    soundSet = get("preset").nullable()?.checkjstring() ?: "c3",
    soundFrequency = get("frequency").nullable()?.checknumber()?.tofloat() ?: 0.9f,
    volume = get("volume").checknumber().tofloat(),
)

// В текущей модели Engine сила тряски и громкость слога представлены флагами.
fun LuaTable.toSyllable() = Syllable(
    chars = get("chars").checkjstring(),
    startCharIndex = get("index").checkint(),
    delay = get("time").checknumber().tofloat(),
    shake = get("shake").checkdouble() > 0.0,
    playSound = get("volume").checkdouble() > 0.0,
)
