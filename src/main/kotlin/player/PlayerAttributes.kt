package org.lain.engine.player

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.iterate
import org.lain.engine.script.EngineId
import org.lain.engine.script.SNumber
import org.lain.engine.script.SVec2
import org.lain.engine.script.ScriptValue
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.Vec2
import org.lain.engine.world.World

typealias AttributeMap = Map<EngineId, ScriptValue>
typealias MutableAttributeMap = MutableMap<EngineId, ScriptValue>

@Suppress("UNCHECKED_CAST")
fun <T : ScriptValue> AttributeMap.getTyped(type: AttributeType<T>) = this[type.id]?.let { it as T }
fun MutableAttributeMap.copy() = mapValuesTo(mutableMapOf()) { (_, value) -> value.copy() }

@Serializable
data class PlayerAttributes(
    val base: MutableAttributeMap,
    val overrides: MutableAttributeMap,
    val lastTick: MutableAttributeMap
) : Component {
    fun copy() = copy(base = base.copy(), overrides = overrides.copy(), lastTick = lastTick.copy())
    fun <T : ScriptValue> getEffective(type: AttributeType<T>) =
        overrides.getTyped(type) ?: base.getTyped(type) ?: type.default
    fun getEffectiveFloat(type: AttributeType<SNumber>) = getEffective(type).value.toFloat()
    fun getEffectiveVec2(type: AttributeType<SVec2>) = getEffective(type).vec2
    fun <T : ScriptValue> lastTickOrDefault(type: AttributeType<T>) =
        lastTick.getTyped(type) ?: type.default
}

val EnginePlayer.attributes
    get() = this.require<PlayerAttributes>()

data class AttributeType<T : ScriptValue>(val id: EngineId, val default: T) {
    companion object {
        val all = mutableListOf<AttributeType<*>>()

        val SPEED = floatType("core/speed", 0.055f)
        val JUMP_STRENGTH = floatType("core/jump_strength", 0.37f)
        val GRAVITY = floatType("core/gravity", 0.08f)
        val FLYING_SPEED = floatType("core/flying_speed", 1f)
        val SCALE = floatType("core/scale", 1f)
        val HEIGHT = floatType("core/height", 1.7f)
        val BREAST_SIZE = floatType("core/gender/breasts_size", 0f)
        val BREASTS_BOUNCE = floatType("core/gender/breasts_bounce", 0.666f)
        val BREASTS_CLEAVAGE = floatType("core/gender/breasts_cleavage", 0f)
        val BREASTS_OFFSET = vec2Type("core/gender/breasts_offset", ImmutableVec2())

        fun floatType(id: String, default: Float) = numberType(id, SNumber(default.toDouble()))
        fun numberType(id: String, default: SNumber) = type(id, default)
        fun vec2Type(id: String, default: Vec2) = type(id, SVec2(ImmutableVec2(default)))
        fun <T : ScriptValue> type(id: String, default: T) = AttributeType<T>(EngineId(id), default)
            .also { all += it }
    }
}

fun World.tickPlayerAttributesLastTickSystem() = iterate<PlayerAttributes> { _, attributes ->
    val lastTick = attributes.lastTick
    attributes.base.forEach { (id, value) ->
        lastTick[id] = value
    }
}
