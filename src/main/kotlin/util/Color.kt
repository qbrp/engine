package org.lain.engine.util

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.math.floor

@Serializable(with = ColorSerializer::class)
@JvmInline
value class Color(val integer: Int) {
    constructor(long: Long) : this(long.toInt())
    constructor(rgb: Int, hasAlpha: Boolean) : this(if (hasAlpha) rgb else rgb or (0xFF shl 24))
    constructor(red: Int, green: Int, blue: Int) : this(red, green, blue, 255)
    constructor(red: Int, green: Int, blue: Int, alpha: Int) : this(pack(red, green, blue, alpha))
    constructor(red: Float, green: Float, blue: Float) : this(red, green, blue, 1f)
    constructor(red: Float, green: Float, blue: Float, alpha: Float) : this(
        pack(normalizedByte(red), normalizedByte(green), normalizedByte(blue), normalizedByte(alpha)),
    )

    val a: Int get() = (integer ushr 24) and 0xFF
    val r: Int get() = (integer ushr 16) and 0xFF
    val g: Int get() = (integer ushr 8) and 0xFF
    val b: Int get() = integer and 0xFF

    val red: Int get() = r
    val green: Int get() = g
    val blue: Int get() = b
    val alpha: Int get() = a
    val rgb: Int get() = integer

    fun brighter(): Color {
        if (r == 0 && g == 0 && b == 0) return Color(3, 3, 3, a)
        fun brighten(channel: Int) = if (channel == 0) 0 else (channel.coerceAtLeast(3) / BRIGHTNESS_FACTOR).toInt().coerceAtMost(255)
        return Color(brighten(r), brighten(g), brighten(b), a)
    }

    fun darker(): Color = Color(
        (r * BRIGHTNESS_FACTOR).toInt(), (g * BRIGHTNESS_FACTOR).toInt(),
        (b * BRIGHTNESS_FACTOR).toInt(), a,
    )

    fun getRGBColorComponents(destination: FloatArray? = null): FloatArray {
        val result = destination ?: FloatArray(3)
        for (index in 0..2) result[index] = (integer ushr (16 - 8 * index) and 255) / 255f
        return result
    }

    fun getRGBComponents(destination: FloatArray? = null): FloatArray {
        val result = destination ?: FloatArray(4)
        getRGBColorComponents(result)
        result[3] = a / 255f
        return result
    }

    fun getColorComponents(destination: FloatArray? = null): FloatArray = getRGBColorComponents(destination)

    fun getComponents(destination: FloatArray? = null): FloatArray = getRGBComponents(destination)

    fun getTransparency(): Int = when (a) {
        0 -> BITMASK
        255 -> OPAQUE
        else -> TRANSLUCENT
    }

    override fun toString(): String = "${javaClass.name}[r=$r,g=$g,b=$b]"

    fun hexString(): String {
        return "%06x".format(integer and 0xFFFFFF)
    }

    fun blend(
        other: Color?,
        colorA: Float?,
        alphaA: Float = 0f
    ): Color {
        if (other == null || colorA == null) return this
        val cA = colorA.coerceIn(0f, 1f)
        val aA = alphaA.coerceIn(0f, 1f)

        val outR = (r * (1f - cA) + other.r * cA).toInt().coerceIn(0, 255)
        val outG = (g * (1f - cA) + other.g * cA).toInt().coerceIn(0, 255)
        val outB = (b * (1f - cA) + other.b * cA).toInt().coerceIn(0, 255)
        val outA = (a * (1f - aA) + other.a * aA).toInt().coerceIn(0, 255)

        return Color((outA shl 24) or (outR shl 16) or (outG shl 8) or outB)
    }

    fun withDarken(factor: Float): Color {
        val a = (integer shr 24) and 0xFF
        val r = ((integer shr 16) and 0xFF)
        val g = ((integer shr 8) and 0xFF)
        val b = (integer and 0xFF)

        val newR = (r * factor).toInt().coerceIn(0, 255)
        val newG = (g * factor).toInt().coerceIn(0, 255)
        val newB = (b * factor).toInt().coerceIn(0, 255)

        return Color((a shl 24) or (newR shl 16) or (newG shl 8) or newB)
    }

    fun blend(
        other: Int,
        colorA: Float,
        alphaA: Float = 0f
    ): Color {
        val cA = colorA.coerceIn(0f, 1f)
        val aA = alphaA.coerceIn(0f, 1f)

        val a1 = (integer ushr 24) and 0xFF
        val r1 = (integer ushr 16) and 0xFF
        val g1 = (integer ushr 8) and 0xFF
        val b1 = integer and 0xFF

        val a2 = (other ushr 24) and 0xFF
        val r2 = (other ushr 16) and 0xFF
        val g2 = (other ushr 8) and 0xFF
        val b2 = other and 0xFF

        val outR = (r1 * (1f - cA) + r2 * cA).toInt().coerceIn(0, 255)
        val outG = (g1 * (1f - cA) + g2 * cA).toInt().coerceIn(0, 255)
        val outB = (b1 * (1f - cA) + b2 * cA).toInt().coerceIn(0, 255)

        val outA = (a1 * (1f - aA) + a2 * aA).toInt().coerceIn(0, 255)

        return Color((outA shl 24) or (outR shl 16) or (outG shl 8) or outB)
    }

    fun withAlpha(alpha: Int): Color {
        return Color(((alpha and 0xFF) shl 24) or (integer and 0x00FFFFFF))
    }

    fun withAlpha(alpha: Float): Color = withAlpha((255 * alpha).toInt())

    fun multiply(
        r: Float = 1f,
        g: Float = 1f,
        b: Float = 1f,
        alpha: Float = 1f
    ): Int {
        val a1 = (integer ushr 24) and 0xFF
        val r1 = (integer ushr 16) and 0xFF
        val g1 = (integer ushr 8) and 0xFF
        val b1 = integer and 0xFF

        val f = alpha.coerceIn(0f, 1f)

        val outR = (r1 * (1f - f) + (r1 * r).coerceIn(0f, 255f) * f).toInt().coerceIn(0, 255)
        val outG = (g1 * (1f - f) + (g1 * g).coerceIn(0f, 255f) * f).toInt().coerceIn(0, 255)
        val outB = (b1 * (1f - f) + (b1 * b).coerceIn(0f, 255f) * f).toInt().coerceIn(0, 255)
        val outA = (a1 * (1f - f) + a1 * f).toInt().coerceIn(0, 255) // альфа подмешивается пропорционально alpha

        return (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
    }


    companion object {
        private const val BRIGHTNESS_FACTOR = 0.7
        const val BASE_TRANSPARENCY = 165
        const val OPAQUE = 1
        const val BITMASK = 2
        const val TRANSLUCENT = 3

        val WHITE = Color(0xFFFFFFFF)
        val BLACK = Color(0xFF000000)
        val BLUE = Color(0xFF5FC8FF)
        val ORANGE = Color(0xFFFFA000)
        val AQUA = Color(0xFF40E0D0)
        val GRAY = Color(0xFFAAAAAA)
        val DARK_RED = Color(0xFFAA0000)
        val YELLOW = Color(0xFFFFFF55)
        val RED = Color(0xFFFF0000)

        @JvmStatic
        fun decode(value: String): Color = Color(Integer.decode(value), false)

        @JvmStatic
        fun getColor(name: String): Color? = getColor(name, null)

        @JvmStatic
        fun getColor(name: String, default: Color?): Color? = Integer.getInteger(name)?.let { Color(it, false) } ?: default

        @JvmStatic
        fun getColor(name: String, default: Int): Color = Color(Integer.getInteger(name, default), false)

        @JvmStatic
        fun HSBtoRGB(hue: Float, saturation: Float, brightness: Float): Int {
            if (saturation == 0f) {
                val value = (brightness * 255f + 0.5f).toInt()
                return (0xFF shl 24) or (value shl 16) or (value shl 8) or value
            }
            val sector = (hue - floor(hue.toDouble()).toFloat()) * 6f
            val fraction = sector - floor(sector.toDouble()).toFloat()
            val low = brightness * (1f - saturation)
            val falling = brightness * (1f - saturation * fraction)
            val rising = brightness * (1f - saturation * (1f - fraction))
            val channels = when (sector.toInt()) {
                0 -> floatArrayOf(brightness, rising, low)
                1 -> floatArrayOf(falling, brightness, low)
                2 -> floatArrayOf(low, brightness, rising)
                3 -> floatArrayOf(low, falling, brightness)
                4 -> floatArrayOf(rising, low, brightness)
                5 -> floatArrayOf(brightness, low, falling)
                else -> floatArrayOf(0f, 0f, 0f)
            }
            return (0xFF shl 24) or ((channels[0] * 255f + 0.5f).toInt() shl 16) or
                ((channels[1] * 255f + 0.5f).toInt() shl 8) or (channels[2] * 255f + 0.5f).toInt()
        }

        @JvmStatic
        @JvmOverloads
        fun RGBtoHSB(red: Int, green: Int, blue: Int, destination: FloatArray? = null): FloatArray {
            val result = destination ?: FloatArray(3)
            val high = maxOf(red, green, blue)
            val low = minOf(red, green, blue)
            val saturation = if (high == 0) 0f else (high - low).toFloat() / high.toFloat()
            var hue = 0f
            if (saturation != 0f) {
                val range = (high - low).toFloat()
                val redDistance = (high - red) / range
                val greenDistance = (high - green) / range
                val blueDistance = (high - blue) / range
                hue = when (high) {
                    red -> blueDistance - greenDistance
                    green -> 2f + redDistance - blueDistance
                    else -> 4f + greenDistance - redDistance
                } / 6f
                if (hue < 0f) hue += 1f
            }
            result[0] = hue
            result[1] = saturation
            result[2] = high / 255f
            return result
        }

        @JvmStatic
        fun getHSBColor(hue: Float, saturation: Float, brightness: Float): Color = Color(HSBtoRGB(hue, saturation, brightness))

        @JvmStatic
        fun of(alpha: Int, red: Int, green: Int, blue: Int): Color {
            return Color((alpha and 0xFF) shl 24 or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF))
        }

        @JvmStatic
        fun of(red: Int, green: Int, blue: Int): Color {
            return of(255, red, green, blue)
        }

        @JvmStatic
        fun parseString(string: String): Color {
            return Color(Integer.parseInt(string, 16))
        }

        private fun pack(red: Int, green: Int, blue: Int, alpha: Int): Int {
            require(red in 0..255 && green in 0..255 && blue in 0..255 && alpha in 0..255) {
                "Color channels must be between 0 and 255"
            }
            return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }

        private fun normalizedByte(value: Float): Int {
            require(!(value < 0f || value > 1f)) { "Color channels must be between 0 and 1" }
            return (value * 255f + 0.5f).toInt()
        }

    }
}

object ColorSerializer : KSerializer<Color> {
    override val descriptor = PrimitiveSerialDescriptor("org.lain.engine.util.Color", PrimitiveKind.INT)
    override fun serialize(encoder: Encoder, value: Color) = encoder.encodeInt(value.integer)
    override fun deserialize(decoder: Decoder): Color = Color(decoder.decodeInt())
}

// Цвета темы

val BLACK_TRANSPARENT_BG_COLOR = Color.BLACK.withAlpha(Color.BASE_TRANSPARENCY)

val DEFAULT_TEXT_COLOR = Color.WHITE
val DEV_MODE_COLOR = Color.BLUE

val SPECTATOR_MODE_COLOR = Color.BLUE
val WARNING_COLOR = Color.ORANGE
val FREECAM_WARNING_COLOR = Color.RED

val STAMINA_COLOR = Color.ORANGE
val SPEED_COLOR = Color.AQUA

val SPY_COLOR = Color.ORANGE

val INSPECTION_MODE_COLOR = Color.BLUE
