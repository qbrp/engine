package org.lain.engine.script

import kotlinx.serialization.Serializable
import org.lain.engine.data.InstantSerializer
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.util.deepCopy
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.Vec2
import java.time.Instant

@Serializable
sealed interface ScriptValue {
    fun copy(): ScriptValue
}

@Serializable
sealed interface ScriptValuePrimitive : ScriptValue

@Serializable
data class SNumber(val value: Double) : ScriptValuePrimitive {
    override fun copy(): SNumber = SNumber(value)
}

@Serializable
data class SInt(val value: Int) : ScriptValuePrimitive {
    override fun copy(): SInt = SInt(value)
}

@Serializable
data class SString(val value: String) : ScriptValuePrimitive {
    override fun copy(): SString = SString(value)
}

@Serializable
data class SBool(val value: Boolean) : ScriptValuePrimitive {
    override fun copy(): SBool = SBool(value)
}

data class SEntityRef(val id: EntityId) : ScriptValuePrimitive {
    override fun copy(): ScriptValue {
        return SEntityRef(id)
    }
}

@Serializable
data class SInstant(@Serializable(with = InstantSerializer::class) val instant: Instant) : ScriptValuePrimitive {
    override fun copy(): SInstant = SInstant(instant)
}

@Serializable
data class STable(val values: Map<ScriptValue, ScriptValue>) : ScriptValue {
    override fun copy(): STable = STable(
        values.deepCopy(
            { it.copy() },
            { it.copy()}
        )
    )
}

@Serializable
data class SList(val values: List<ScriptValue>) : ScriptValue {
    override fun copy(): SList = SList(values.map { it.copy() })
}

@Serializable
data class SId(val id: EngineId) : ScriptValuePrimitive {
    override fun copy(): ScriptValue = SId(id.copy())
}

@Serializable
data class SVec3(val vec3: ImmutableEVec3) : ScriptValue {
    override fun copy(): ScriptValue = SVec3(vec3)
}

@Serializable
data class SVec2(val vec2: ImmutableVec2) : ScriptValue {
    override fun copy(): ScriptValue = SVec2(vec2)
}

data class SJvm(val value: Any) : ScriptValue {
    override fun copy(): ScriptValue = SJvm(value)
}

@Serializable
object SNil : ScriptValue {
    override fun copy(): ScriptValue = SNil
}
