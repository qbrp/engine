package org.lain.engine.test.script.lua.bindings

import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.ObjectRef
import org.lain.engine.data.StringVariant
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.lua.LuaCollectionBinding
import org.lain.engine.script.lua.LuaJvmBinding
import org.lain.engine.script.lua.LuaPrimitiveBinding
import org.lain.engine.script.lua.LuaScriptComponent
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaTableBinding
import org.lain.engine.script.lua.LuaValueBinding
import org.lain.engine.script.lua.library.LuaEntity
import org.lain.engine.script.lua.toDynamicSnapshot
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.test.support.DummyWorld
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyLocation
import org.lain.engine.util.property.PropertyTreeBuilder
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.ScriptValueBinding
import org.lain.engine.util.property.inspectScriptValue
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue

class LuaInspectionBindingTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/empty.lua")
    }

    @Test
    fun cyclicTableIsInspectedWithoutCreatingADynamicSnapshot() {
        val table = LuaTable().apply { set("self", this) }
        val binding = assertInstanceOf(LuaTableBinding::class.java, inspect(table))
        assertSame(table, binding.entries.single().value.identity)

        with(PropertyTreeBuilder(DummyWorld().componentManager)) {
            val root = binding.inspectScriptValue(PropertyLocation()).value as PropertyValue.Reference
            val compound = compounds.getValue(root.objectId) as PropertyCompound.Table
            assertEquals(root, compound.entries.single().value.value)
        }
    }

    @Test
    fun cyclicListIsInspectedWithoutCreatingADynamicSnapshot() {
        val table = LuaTable().apply { set(1, this) }
        val binding = assertInstanceOf(LuaCollectionBinding::class.java, inspect(table))
        assertSame(table, binding.values.single().identity)

        with(PropertyTreeBuilder(DummyWorld().componentManager)) {
            val root = binding.inspectScriptValue(PropertyLocation()).value as PropertyValue.Reference
            val compound = compounds.getValue(root.objectId) as PropertyCompound.Collection
            assertEquals(root, compound.values.single().value)
        }
    }

    @Test
    fun collectionBindingReadsCurrentContentsAndLength() {
        val table = LuaTable().apply { set(1, LuaValue.valueOf("first")) }
        val binding = assertInstanceOf(LuaCollectionBinding::class.java, inspect(table))
        table.set(2, LuaValue.valueOf("second"))
        binding.add(StringVariant("third"))
        binding.set(0, StringVariant("updated"))

        assertEquals(
            listOf(StringVariant("updated"), StringVariant("second"), StringVariant("third")),
            binding.values.map { (it as LuaPrimitiveBinding).value },
        )
        assertEquals("updated", table.get(1).checkjstring())
        assertEquals("third", table.get(3).checkjstring())
    }

    @Test
    fun onlyDensePositiveIntegerKeysProduceACollectionBinding() {
        for (indices in listOf(emptyList(), listOf(1, 2))) {
            val table = LuaTable().apply { indices.forEach { set(it, LuaValue.TRUE) } }
            assertInstanceOf(LuaCollectionBinding::class.java, inspect(table))
        }
        for (indices in listOf(listOf(0), listOf(-1), listOf(1, 3), listOf(2, 3))) {
            val table = LuaTable().apply { indices.forEach { set(it, LuaValue.TRUE) } }
            assertInstanceOf(LuaTableBinding::class.java, inspect(table))
        }
        val mixed = LuaTable().apply {
            set(1, LuaValue.TRUE)
            set("named", LuaValue.TRUE)
        }
        assertInstanceOf(LuaTableBinding::class.java, inspect(mixed))
        val numericStringKey = LuaTable().apply { set("1", LuaValue.TRUE) }
        assertInstanceOf(LuaTableBinding::class.java, inspect(numericStringKey))
    }

    @Test
    fun userdataDoesNotNeedASerializerForInspection() {
        val value = Any()
        val userdata = LuaUserdata(value)
        val binding = assertInstanceOf(LuaJvmBinding::class.java, inspect(userdata))

        assertSame(value, binding.value)
        assertSame(value, binding.identity)
        assertSame(userdata, binding.luaValue)
    }

    @Test
    fun unregisteredUserdataRoundTripsThroughAnObjectReference() = with(lua) {
        val source = Any()
        val userdata = LuaUserdata(source)

        val variant = assertInstanceOf(ObjectRef::class.java, userdata.toDynamicSnapshot())

        assertSame(source, variant.value)
        assertSame(source, variant.toLuaValue().checkuserdata())
    }

    @Test
    fun replacingAValueWithAUserdataKeyUsesTheOriginalLuaKey() {
        val key = LuaUserdata(Any())
        val table = LuaTable().apply { set(key, LuaValue.valueOf("before")) }
        val binding = assertInstanceOf(LuaTableBinding::class.java, inspect(table))
        val entry = binding.entries.single()

        assertSame(key, (entry.key as LuaValueBinding).luaValue)
        binding.replace(entry, StringVariant("after"))
        assertEquals("after", table.get(key).checkjstring())
        assertEquals(1, table.keyCount())
    }

    @Test
    fun primitivesAreSelectedByLuaTypeWithoutCoercingNumericStrings() {
        val cases = listOf(
            LuaValue.TRUE to BoolVariant(true),
            LuaValue.valueOf(12) to NumVariant(12.0),
            LuaValue.valueOf(1.25) to NumVariant(1.25),
            LuaValue.valueOf("12") to StringVariant("12"),
        )
        cases.forEach { (value, expected) ->
            val binding = assertInstanceOf(LuaPrimitiveBinding::class.java, inspect(value))
            assertEquals(expected, binding.value)
            assertSame(value, binding.luaValue)
        }
    }

    @Test
    fun instantUsesJvmInspectionAndARegisteredSnapshotSerializer() = with(lua) {
        val instant = Instant.parse("2026-01-02T03:04:05.123456789Z")
        val userdata = ObjectRef(instant).toLuaValue()
        val binding = assertInstanceOf(LuaJvmBinding::class.java, inspect(userdata))

        assertSame(instant, binding.value)
        assertSame(instant, userdata.checkuserdata())
        assertEquals(instant.encodeToTaggedVariant(), userdata.toDynamicSnapshot())
    }

    @Test
    fun luaEntityUserdataExposesTheEntityId() {
        val world = DummyWorld()
        val id = world.addEntity()
        val entity = LuaEntity(world, world, world, id, LuaValue.NIL, LuaUserdata(id))
        val binding = assertInstanceOf(LuaJvmBinding::class.java, inspect(LuaUserdata(entity)))

        assertEquals(id, binding.value)
    }

    private fun inspect(value: LuaValue): ScriptValueBinding =
        LuaScriptComponent(value, CoreScriptComponents.USE_RESTRICTION, lua).inspectionValueNode
}
