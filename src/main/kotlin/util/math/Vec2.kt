package org.lain.engine.util.math

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.sqrt

interface Vec2 {
    val x: Float
    val y: Float

    fun lengthSquared(): Float = x * x + y * y

    fun length(): Float = sqrt(lengthSquared())

    fun normalize(): Vec2 {
        val length = length()
        return if (length < 1.0E-4f) Vec2(0f, 0f) else divide(length)
    }

    fun normalize(dest: MutableVec2): MutableVec2 {
        val length = length()
        return if (length < 1.0E-4f) dest.also { it.set(0f, 0f) } else divide(length, dest)
    }

    fun dot(other: Vec2): Float = x * other.x + y * other.y

    fun squaredDistanceTo(other: Vec2): Float {
        val dx = x - other.x
        val dy = y - other.y
        return dx * dx + dy * dy
    }

    fun distance(other: Vec2): Float = sqrt(squaredDistanceTo(other))

    fun lerp(other: Vec2, alpha: Float): Vec2 =
        Vec2(x + (other.x - x) * alpha, y + (other.y - y) * alpha)

    fun lerp(other: Vec2, alpha: Float, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(x + (other.x - x) * alpha, y + (other.y - y) * alpha) }

    fun lerpX(otherX: Float, alpha: Float): Vec2 =
        Vec2(x + (otherX - x) * alpha, y)

    fun lerpX(otherX: Float, alpha: Float, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(x + (otherX - x) * alpha, y) }

    fun lerpY(otherY: Float, alpha: Float): Vec2 =
        Vec2(x, y + (otherY - y) * alpha)

    fun lerpY(otherY: Float, alpha: Float, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(x, y + (otherY - y) * alpha) }

    fun mutateLerp(otherX: Float, otherY: Float, alpha: Float): Vec2 =
        Vec2(x + (otherX - x) * alpha, y + (otherY - y) * alpha)

    fun scale(factor: Float): Vec2 {
        return MutableVec2(x * factor, y * factor)
    }

    fun scale(factor: Float, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(x * factor, y * factor) }

    fun scale(vec2: Vec2): Vec2 {
        return MutableVec2(this.x * vec2.x, this.y * vec2.y)
    }

    fun scale(vec2: Vec2, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(x * vec2.x, y * vec2.y) }

    fun divide(factor: Float): Vec2 {
        return MutableVec2(x / factor, y / factor)
    }

    fun divide(factor: Float, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(x / factor, y / factor) }

    fun add(x: Float, y: Float): Vec2 {
        return MutableVec2(this.x + x, this.y + y)
    }

    fun add(x: Float, y: Float, dest: MutableVec2): MutableVec2 =
        dest.also { it.set(this.x + x, this.y + y) }

    fun sub(x: Float, y: Float): Vec2 {
        return add(-x, -y)
    }

    fun sub(x: Float, y: Float, dest: MutableVec2): MutableVec2 = add(-x, -y, dest)

    fun add(vec2: Vec2): Vec2 {
        return add(vec2.x, vec2.y)
    }

    fun add(vec2: Vec2, dest: MutableVec2): MutableVec2 = add(vec2.x, vec2.y, dest)

    fun sub(vec2: Vec2): Vec2 = sub(vec2.x, vec2.y)

    fun sub(vec2: Vec2, dest: MutableVec2): MutableVec2 = sub(vec2.x, vec2.y, dest)
}

@Serializable
data class ImmutableVec2(override val x: Float = 0f, override val y: Float = 0f) : Vec2 {
    constructor(vec2: Vec2) : this(vec2.x, vec2.y)

    override fun toString(): String = "($x, $y)"
}

// Имя сериализуемого типа сохраняется для совместимости с прежним форматом Vec2.
@Serializable
@SerialName("org.lain.engine.util.math.Vec2")
data class MutableVec2(override var x: Float = 0f, override var y: Float = x): Vec2 {
    constructor(vec2: Vec2) : this(vec2.x, vec2.y)

    override fun toString(): String {
        return "($x, $y)"
    }

    fun addMutate(x: Float, y: Float) {
        this.x += x
        this.y += y
    }

    fun addMutate(vec: Vec2) {
        addMutate(vec.x, vec.y)
    }

    fun subMutate(vec: Vec2) {
        addMutate(-vec.x, -vec.y)
    }

    fun set(x: Float = this.x, y: Float = this.y) {
        this.x = x
        this.y = y
    }

    fun set(vec2: Vec2) {
        set(vec2.x, vec2.y)
    }
}

fun Vec2(x: Float = 0f, y: Float = x): Vec2 = MutableVec2(x, y)

fun Vec2.asMutable() = (this as? MutableVec2) ?: MutableVec2(this)
