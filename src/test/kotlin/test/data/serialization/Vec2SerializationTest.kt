package org.lain.engine.test.data.serialization

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.MutableVec2

class Vec2SerializationTest {
    @Test
    fun concreteVectorTypesAreSerializable() {
        val immutable = ImmutableVec2(1f, -2f)
        val mutable = MutableVec2(3f, -4f)
        assertEquals(immutable, Json.decodeFromString<ImmutableVec2>(Json.encodeToString(immutable)))
        assertEquals(mutable, Json.decodeFromString<MutableVec2>(Json.encodeToString(mutable)))
    }

    @Test
    fun concreteSerializationPreservesTheCoordinateFormat() {
        val expected = Json.parseToJsonElement("""{"x":1.0,"y":-2.0}""")
        assertEquals(expected, Json.parseToJsonElement(Json.encodeToString(ImmutableVec2(1f, -2f))))
        assertEquals(expected, Json.parseToJsonElement(Json.encodeToString(MutableVec2(1f, -2f))))
    }

    @Test
    fun concreteCopiesHaveIndependentCoordinates() {
        val mutable = MutableVec2(1f, 2f)
        val immutable = ImmutableVec2(mutable)
        mutable.x = 3f
        assertEquals(1f, immutable.x)
        val copy = MutableVec2(immutable)
        copy.y = 4f
        assertEquals(2f, immutable.y)
    }
}
