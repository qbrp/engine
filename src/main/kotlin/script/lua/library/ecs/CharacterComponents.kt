package org.lain.engine.script.lua.library.ecs

import org.lain.engine.player.VoiceImage
import org.lain.engine.player.VoiceProperties
import org.lain.engine.player.character.AppliedCharacter
import org.lain.engine.player.character.CharacterHeight
import org.lain.engine.player.character.SelectedLook
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.library.ComponentBinding
import org.lain.engine.script.lua.library.toLuaValue
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaStr
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata

fun AppliedCharacterBinding(cache: Boolean = true) = ComponentBinding(
    id = EngineId("core/character/applied"),
    componentClass = AppliedCharacter::class,
    cache = cache,
    toLuaValue = { _, _, component ->
        component.character.data.toLuaValue()
    },
)

fun AppliedLookBinding(cache: Boolean = true) = ComponentBinding(
    id = EngineId("core/character/applied_look"),
    componentClass = SelectedLook::class,
    cache = cache,
    toLuaValue = { _, _, component -> component.look.toLuaValue() },
)

fun VoiceImageBinding(cache: Boolean = true): ComponentBinding<VoiceImage> {
    val propertiesType = LuaUserdataType<VoiceProperties> {
        indexSelf { self, key ->
            when (key.tojstring()) {
                "speed" -> self.speed.toDouble().luaNum()
                "pitch" -> self.pitch.toDouble().luaNum()
                "randomness" -> self.randomization.toDouble().luaNum()
                "preset" -> self.soundSet.luaStr()
                "frequency" -> self.soundFrequency.toDouble().luaNum()
                "volume" -> self.volume.toDouble().luaNum()
                else -> NIL
            }
        }
    }
    val userdataType = LuaUserdataType<VoiceImage> {
        functionSelf2("as_properties") { self, volume ->
            propertiesType.newInstance(VoiceProperties.fromImage(volume.checknumber().tofloat(), self))
        }
        indexSelf { self, key ->
            when (key.tojstring()) {
                "speed" -> self.speed.toDouble().luaNum()
                "pitch" -> self.pitch.toDouble().luaNum()
                "randomness" -> self.randomization.toDouble().luaNum()
                "preset" -> self.preset.luaStr()
                "frequency" -> self.frequency.toDouble().luaNum()
                else -> NIL
            }
        }
    }

    return ComponentBinding(
        id = EngineId("core/voice/image"),
        componentClass = VoiceImage::class,
        cache = cache,
        toLuaValue = { _, _, component -> userdataType.newInstance(component) },
    )
}
