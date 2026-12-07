package org.lain.engine.client.script

import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.hasComponent
import org.lain.cyberia.ecs.iterate
import org.lain.cyberia.ecs.removeComponent
import org.lain.cyberia.ecs.requireComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.client.chat.Syllable
import org.lain.engine.client.chat.VoiceBlip
import org.lain.engine.client.chat.VoiceBlipComponent
import org.lain.engine.client.chat.VoiceBlipProperties
import org.lain.engine.client.chat.toChars
import org.lain.engine.client.util.EngineAudioManager
import org.lain.engine.player.VoiceProperties
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.asUserdataOrThrow
import org.lain.engine.script.lua.castedLuaValue
import org.lain.engine.script.lua.library.ComponentBinding
import org.lain.engine.script.lua.library.ecs.projectLuaComponent
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.toList
import org.lain.engine.util.ecs.componentType
import org.lain.engine.world.Location
import org.lain.engine.world.World
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaVoiceBlip(
    val syllables: LuaTable,
    val properties: LuaValue,
    val ref: VoiceBlip,
)

context(lua: ClientLuaScriptEngine)
fun VoiceBlipUserdataType() = LuaUserdataType<LuaVoiceBlip> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "syllables" -> self.syllables
            "properties" -> self.properties
            else -> NIL
        }
    }
}

context(lua: ClientLuaScriptEngine)
fun LuaVoiceBlip.coerceToLua() = lua.voiceBlipUserdataType.newInstance(this)

fun LuaTable.toVoiceProperties() = VoiceProperties(
    speed = get("speed").nullable()?.checknumber()?.tofloat() ?: 0.6f,
    pitch = get("pitch").nullable()?.checknumber()?.tofloat() ?: 1.7f,
    randomization = get("randomness").nullable()?.checknumber()?.tofloat() ?: 0.7f,
    soundSet = get("preset").nullable()?.checkjstring() ?: "c3",
    soundFrequency = get("frequency").nullable()?.checknumber()?.tofloat() ?: 0.9f,
    volume = get("volume").checknumber().tofloat(),
)

fun LuaTable.toSyllable() = Syllable(
    chars = get("chars").checkjstring(),
    startCharIndex = get("index").checkint(),
    time = get("time").checknumber().tofloat(),
    shake = get("shake").checkdouble() > 0.0,
    playSound = get("volume").checkdouble() > 0.0,
)

fun luaVoiceBlip(
    audioManager: EngineAudioManager,
    start: Int,
    syllablesL: LuaTable,
    propertiesL: LuaValue
): LuaVoiceBlip {
    val properties = if (propertiesL.istable()) {
        propertiesL.checktable().toVoiceProperties()
    } else {
        propertiesL.asUserdataOrThrow<VoiceProperties>()
    }
    val syllables = syllablesL.toList { it.checktable().toSyllable() }
    val ref = VoiceBlip(
        VoiceBlipProperties(
            syllables,
            syllables.toChars(start),
            start,
            properties,
        ),
        audioManager
    )
    return LuaVoiceBlip(syllablesL, propertiesL, ref)
}

object ClientCoreScriptComponents {
    val VOICE_BLIP = CoreScriptComponents.register("core/player/voice_blip")

    // lazyinit
    fun init() = Unit
}

fun World.tickLuaVoiceBlipComponentPull() {
    val locationType = componentType<Location>()
    iterate2(ClientCoreScriptComponents.VOICE_BLIP, locationType) { entity, voiceBlip, location ->
        val voiceBlipL = voiceBlip.castedLuaValue
        val playing = voiceBlipL["playing"].toboolean()
        val voiceBlip = if (!entity.hasComponent<VoiceBlipComponent>()) {
            VoiceBlipComponent(
                voiceBlipL["handle"].asUserdataOrThrow<LuaVoiceBlip>().ref,
                false
            )
                .also { entity.setComponent(it) }
        } else {
            entity.requireComponent<VoiceBlipComponent>()
        }
        voiceBlip.playing = playing
    }
    iterate<VoiceBlipComponent> { entity, _ ->
        if (!entity.hasComponent(ClientCoreScriptComponents.VOICE_BLIP)) {
            entity.removeComponent<VoiceBlipComponent>()
        }
    }
}
