package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.EntityId
import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.EngineSimulation
import org.lain.engine.player.AttributeType
import org.lain.engine.player.Attributes
import org.lain.engine.player.PlayerStorage
import org.lain.engine.player.getTyped
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.EngineId
import org.lain.engine.script.PhaseStep
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.ScriptSystem
import org.lain.engine.script.ScriptSystemId
import org.lain.engine.script.SystemPhase
import org.lain.engine.script.SystemSide
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.castedLuaValue
import org.lain.engine.script.lua.createScript
import org.lain.engine.script.lua.library.LuaComponentAccess
import org.lain.engine.script.lua.library.ecs.pullAttributesLua
import org.lain.engine.script.lua.library.ecs.pushAttributesLua
import org.lain.engine.script.lua.library.setLuaScriptComponent
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaTable
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.MutableVec2
import org.lain.engine.world.World
import org.lain.engine.world.WorldId
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue

class LuaPlayerAttributeValuesTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var world: World
    private lateinit var entity: EntityId
    private lateinit var phase: SystemPhase

    private val attributes get() = with(world) { entity.getComponent<Attributes>()!! }
    private val attributesL get() = with(world) {
        entity.getComponent(CoreScriptComponents.PLAYER_ATTRIBUTES)!!.castedLuaValue.checktable()
    }

    @BeforeEach
    fun setup() {
        lua = createLuaEngine("lua/player_attributes.lua")
        val simulation = EngineSimulation(
            isClient = true,
            extension = EngineSimulation.SimulationTickExtension.DUMMY,
            settings = EngineSimulation.Settings.DUMMY,
            players = PlayerStorage(),
            namespacedStorage = lua.namespacedStorage,
            scriptEngine = lua,
            thread = Thread.currentThread(),
            useAdventureMode = false,
        )
        world = World(WorldId("lua-attributes-test"), simulation)
        simulation.loadWorld(world)
        with(world) {
            entity = addEntity()
            entity.setComponent(Attributes(
                effective = AttributeType.defaultMap().apply { put(AttributeType.SPEED.id, 4f) },
                lastTick = mutableMapOf(AttributeType.SPEED.id to 3f),
            ))
        }
        val system = ScriptSystem(
            id = ScriptSystemId(EngineId("test/attributes")),
            query = listOf(LuaComponentAccess.Script(CoreScriptComponents.PLAYER_ATTRIBUTES)),
            side = SystemSide.BOTH,
            entityHandleScript = lua.createScript<ScriptContext.SystemEntityHandle, Unit>(
                lua.globals.loadScript(lua.entrypoint).call().checkfunction(),
            ),
        )
        phase = SystemPhase(steps = listOf(PhaseStep.System(system)))
    }

    @Test
    fun phaseReceivesFinalAttributesAndPullsChangesWithoutChangingLastTick() {
        lua.globals["expected_effective_speed"] = 4.luaNum()
        val lastTick = attributes.lastTick

        lua.tickPhase(phase, world)

        assertEquals(1, lua.globals["phase_calls"].checkint())
        assertEquals(6f, attributes.effective.getTyped(AttributeType.SPEED))
        assertSame(lastTick, attributes.lastTick)
        assertEquals(mapOf(AttributeType.SPEED.id to 3f), lastTick)
    }

    @Test
    fun everyPhaseRefreshesTheSameTableFromCurrentNativeValues() {
        lua.globals["expected_effective_speed"] = 4.luaNum()
        lua.tickPhase(phase, world)
        val originalAttributes = attributesL
        attributes.effective[AttributeType.SPEED.id] = 9f
        lua.globals["expected_effective_speed"] = 9.luaNum()

        lua.tickPhase(phase, world)

        assertEquals(2, lua.globals["phase_calls"].checkint())
        assertSame(originalAttributes, attributesL)
        assertEquals(11f, attributes.effective.getTyped(AttributeType.SPEED))
    }

    @Test
    fun pulledVectorsDoNotRetainReferencesToMutableLuaValues() {
        attributes.effective[AttributeType.BREASTS_OFFSET.id] = ImmutableVec2(1f, 2f)
        with(lua) { world.pushAttributesLua() }
        val vector = attributesL["breasts_offset"]
        vector.set("x", 5.luaNum())
        world.pullAttributesLua()

        assertEquals(ImmutableVec2(5f, 2f), attributes.effective.getTyped(AttributeType.BREASTS_OFFSET))
        vector.set("x", 99.luaNum())
        assertEquals(ImmutableVec2(5f, 2f), attributes.effective.getTyped(AttributeType.BREASTS_OFFSET))
    }

    @Test
    fun componentCreatedInLuaProducesOnlyFinalAttributes() {
        val created = world.addEntity()
        with(world) {
            with(lua) {
                created.setLuaScriptComponent(luaTable {
                    "speed"(2f)
                    "breasts_offset"(MutableVec2(3f, 4f))
                }, CoreScriptComponents.PLAYER_ATTRIBUTES)
            }
        }

        world.pullAttributesLua()

        with(world) {
            val effective = created.getComponent<Attributes>()!!.effective
            assertEquals(2f, effective.getTyped(AttributeType.SPEED))
            assertEquals(ImmutableVec2(3f, 4f), effective.getTyped(AttributeType.BREASTS_OFFSET))
        }
    }

    @Test
    fun nilRemovesValuesAndInvalidTypesCannotBePulledIntoTheNativeMap() {
        with(lua) { world.pushAttributesLua() }
        attributesL["speed"] = LuaValue.NIL
        world.pullAttributesLua()
        assertFalse(attributes.effective.containsKey(AttributeType.SPEED.id))
        assertEquals(AttributeType.SPEED.default, attributes.effective.getTyped(AttributeType.SPEED))

        val current = attributes
        attributesL["speed"] = LuaValue.FALSE
        assertThrows(LuaError::class.java) { world.pullAttributesLua() }
        assertSame(current, attributes)
    }
}
