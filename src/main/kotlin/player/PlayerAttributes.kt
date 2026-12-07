package org.lain.engine.player

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.iterate
import org.lain.engine.script.EngineId
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.Vec2
import org.lain.engine.world.World

typealias AttributeMap = Map<EngineId, Any>
typealias MutableAttributeMap = MutableMap<EngineId, Any>

@Suppress("UNCHECKED_CAST")
fun <T : Any> AttributeMap.getTyped(type: AttributeType<T>) = this[type.id]?.let { it as T } ?: type.default

data class Attributes(
    val effective: MutableAttributeMap = AttributeType.defaultMap(),
    val lastTick: MutableAttributeMap = effective.toMutableMap()
) : Component

val EnginePlayer.attributes
    get() = this.require<Attributes>()

data class AttributeType<T : Any>(val id: EngineId, val default: T) {
    companion object {
        val all = mutableMapOf<EngineId, AttributeType<*>>()

        fun defaultMap(): MutableAttributeMap {
            val map: MutableAttributeMap = mutableMapOf()
            all.values.forEach { map[it.id] = it.default }
            return map
        }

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

        fun floatType(id: String, default: Float) = type(id, default)
        fun vec2Type(id: String, default: Vec2) = type(id, default)
        fun <T : Any> type(id: String, default: T) = AttributeType(EngineId(id), default)
            .also { all[it.id] = it }
    }
}

fun World.tickAttributesLastTickSystem() {
    iterate<Attributes> { _, (effective, lastTick) ->
        effective.forEach { (id, value) -> lastTick[id] = value }
    }
}
