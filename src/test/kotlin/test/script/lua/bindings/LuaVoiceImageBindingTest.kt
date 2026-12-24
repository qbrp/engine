package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.player.VoiceImage
import org.lain.engine.player.VoiceProperties
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.library.toLuaEntity
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.world.World
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaVoiceImageBindingTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var world: World
    private lateinit var functions: LuaTable

    @BeforeEach
    fun setup() {
        lua = createLuaEngine("lua/voice_image_binding.lua")
        lua.componentLibrary.setupSimulation()
        world = DummyWorld()
        lua.loadWorld(world)
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun registeredBindingConvertsTheImageToReadableVoicePropertiesUserdata() {
        val image = VoiceImage(preset = "c4", randomization = 0.25f, pitch = 1.5f, speed = 0.75f, frequency = 0.5f)
        val imageL = bind(image)

        val properties = asProperties(imageL, 0.25f)

        assertSame(image, imageL.checkuserdata(VoiceImage::class.java))
        assertEquals("c4", imageL.get("preset").checkjstring())
        assertEquals(0.25, imageL.get("randomness").checkdouble())
        assertEquals(
            VoiceProperties(speed = 0.75f, pitch = 1.5f, randomization = 0.25f, soundSet = "c4", soundFrequency = 0.5f, volume = 0.25f),
            properties.checkuserdata(VoiceProperties::class.java),
        )
        assertEquals("c4", properties.get("preset").checkjstring())
        assertEquals(0.75, properties.get("speed").checkdouble())
        assertEquals(1.5, properties.get("pitch").checkdouble())
        assertEquals(0.25, properties.get("randomness").checkdouble())
        assertEquals(0.5, properties.get("frequency").checkdouble())
        assertEquals(0.25, properties.get("volume").checkdouble())
    }

    @Test
    fun eachConversionCapturesCurrentImageValuesAndItsOwnVolume() {
        val image = VoiceImage()
        val imageL = bind(image)
        val first = asProperties(imageL, 0f)

        image.pitch = 2f
        val second = asProperties(imageL, 0.5f)

        assertNotSame(first.checkuserdata(), second.checkuserdata())
        assertEquals(1.0, first.get("pitch").checkdouble())
        assertEquals(0.0, first.get("volume").checkdouble())
        assertEquals(2.0, second.get("pitch").checkdouble())
        assertEquals(0.5, second.get("volume").checkdouble())
    }

    private fun bind(image: VoiceImage): LuaValue {
        val entity = with(world) { world.addEntity { setComponent(image) } }
        val entityL = with(lua) { with(world) { entity.toLuaEntity() } }
        return functions.get("get").call(entityL)
    }

    private fun asProperties(image: LuaValue, volume: Float): LuaValue =
        functions.get("as_properties").call(image, LuaValue.valueOf(volume.toDouble()))
}
