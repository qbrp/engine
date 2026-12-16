package org.lain.engine.test.util.color

import kotlin.reflect.typeOf
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.lain.engine.data.IntVariant
import org.lain.engine.util.Color
import org.lain.engine.util.property.decodeTyped

class ColorTest {
    @Test
    fun packedConstructorsPreserveEngineArgbAndSupportOpaqueRgb() {
        assertEquals(0x00123456, Color(0x00123456).integer)
        assertEquals(0, Color(0x00123456).alpha)
        assertEquals(Color(18, 52, 86), Color(0x78123456, false))
        assertEquals(Color(18, 52, 86, 120), Color(0x78123456, true))
        assertEquals(Color(0xFFFFFFFF.toInt()), Color(0xFFFFFFFFL))
        val color = Color(18, 52, 86, 120)
        assertEquals(listOf(18, 52, 86, 120), listOf(color.red, color.green, color.blue, color.alpha))
        assertEquals(listOf(18, 52, 86, 120), listOf(color.r, color.g, color.b, color.a))
        assertEquals(color.integer, color.rgb)
        assertEquals(color, Color.of(120, 18, 52, 86))
    }

    @Test
    fun colorConstantsKeepOriginalEnginePalette() {
        val constants = listOf(
            Color.WHITE to 0xFFFFFF, Color.BLACK to 0, Color.BLUE to 0x5FC8FF,
            Color.ORANGE to 0xFFA000, Color.AQUA to 0x40E0D0, Color.GRAY to 0xAAAAAA,
            Color.DARK_RED to 0xAA0000, Color.YELLOW to 0xFFFF55, Color.RED to 0xFF0000,
        )
        constants.forEach { (color, rgb) -> assertEquals(rgb or (0xFF shl 24), color.integer) }
    }

    @Test
    fun rejectsOutOfRangeByteAndFloatChannels() {
        for (index in 0..3) {
            for (invalid in listOf(-1, 256)) {
                val channels = IntArray(4) { 127 }.also { it[index] = invalid }
                assertThrows(IllegalArgumentException::class.java) { Color(channels[0], channels[1], channels[2], channels[3]) }
            }
            for (invalid in listOf(-1f, 2f, Float.POSITIVE_INFINITY)) {
                val channels = FloatArray(4) { 0.5f }.also { it[index] = invalid }
                assertThrows(IllegalArgumentException::class.java) { Color(channels[0], channels[1], channels[2], channels[3]) }
            }
        }
    }

    @Test
    fun brightnessHsbAndTransparencyMatchFrozenJdk21Values() {
        for (row in fixtures("rgb")) {
            val color = Color(row[0])
            assertEquals(row[1], color.brighter().integer, "brighter: $row")
            assertEquals(row[2], color.darker().integer, "darker: $row")
            val hsb = Color.RGBtoHSB(color.r, color.g, color.b)
            assertEquals(row.subList(3, 6), hsb.map(Float::toBits), "RGBtoHSB: $row")
            assertEquals(row[6], color.getTransparency(), "transparency: $row")
        }
    }

    @Test
    fun hsbConversionMatchesFrozenJdk21ValuesIncludingHueWrapping() {
        for (row in fixtures("hsb")) {
            val h = Float.fromBits(row[0])
            val s = Float.fromBits(row[1])
            val b = Float.fromBits(row[2])
            assertEquals(row[3], Color.HSBtoRGB(h, s, b), row.toString())
            assertEquals(row[3], Color.getHSBColor(h, s, b).integer, row.toString())
        }
    }

    @Test
    fun floatConstructorsRoundToPackedChannels() {
        for (row in fixtures("float")) {
            val channels = row.take(4).map(Float::fromBits).toFloatArray()
            val color = Color(channels[0], channels[1], channels[2], channels[3])
            assertEquals(row[4], color.integer, row.toString())
            val packed = row[4]
            val expected = floatArrayOf(
                (packed ushr 16 and 255) / 255f, (packed ushr 8 and 255) / 255f,
                (packed and 255) / 255f, (packed ushr 24 and 255) / 255f,
            )
            assertArrayEquals(expected, color.getRGBComponents())
            assertArrayEquals(expected, color.getComponents())
            assertEquals(255, Color(channels[0], channels[1], channels[2]).alpha)
        }
        assertEquals(Color(128, 128, 128, 128), Color(0.5f, 0.5f, 0.5f, 0.5f))
    }

    @Test
    fun componentMethodsReuseDestinationAndDoNotExposeInternalArrays() {
        val color = Color(0.1f, 0.2f, 0.3f, 0.4f)
        val target = FloatArray(6) { -1f }
        assertSame(target, color.getRGBColorComponents(target))
        assertArrayEquals(floatArrayOf(26 / 255f, 51 / 255f, 77 / 255f, -1f, -1f, -1f), target)
        assertSame(target, color.getRGBComponents(target))
        assertArrayEquals(floatArrayOf(26 / 255f, 51 / 255f, 77 / 255f, 102 / 255f, -1f, -1f), target)
        assertSame(target, color.getColorComponents(target))
        assertSame(target, color.getComponents(target))
        color.getColorComponents()[0] = 1f
        assertEquals(26 / 255f, color.getColorComponents()[0])
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 128 / 255f), Color(255, 0, 0, 128).getComponents())
        assertThrows(IndexOutOfBoundsException::class.java) { color.getRGBComponents(FloatArray(2)) }
        val hsb = FloatArray(4) { -1f }
        assertSame(hsb, Color.RGBtoHSB(255, 0, 0, hsb))
        assertArrayEquals(floatArrayOf(0f, 1f, 1f, -1f), hsb)
    }

    @Test
    fun decodingAndSystemPropertiesUseOpaqueRgbAndRestoreDefaults() {
        assertEquals(Color(18, 52, 86), Color.decode("#123456"))
        assertEquals(Color(18, 52, 86), Color.decode("0x123456"))
        assertEquals(Color(0, 0, 8), Color.decode("010"))
        assertEquals(Color.WHITE, Color.decode("-1"))
        assertThrows(NumberFormatException::class.java) { Color.decode("not a color") }
        val key = "engine.test.color"
        val previous = System.getProperty(key)
        try {
            System.clearProperty(key)
            assertNull(Color.getColor(key))
            assertEquals(Color.RED, Color.getColor(key, Color.RED))
            assertEquals(Color(18, 52, 86), Color.getColor(key, 0x123456))
            System.setProperty(key, "0xabcdef")
            assertEquals(Color(171, 205, 239), Color.getColor(key))
            System.setProperty(key, "invalid")
            assertEquals(Color.BLUE, Color.getColor(key, Color.BLUE))
        } finally {
            if (previous == null) System.clearProperty(key) else System.setProperty(key, previous)
        }
    }

    @Test
    fun valueClassEqualityAndHashingUsePackedArgb() {
        assertTrue(Color::class.isValue)
        val color = Color(0.5f, 0.5f, 0.5f, 0.5f)
        assertEquals(Color(128, 128, 128, 128), color)
        assertEquals(color.integer, color.hashCode())
        assertNotEquals(color, color.withAlpha(255))
        assertEquals("org.lain.engine.util.Color[r=128,g=128,b=128]", color.toString())
    }

    @Test
    fun engineColorOperationsRetainTheirArgbSemantics() {
        val color = Color(100, 150, 200, 120)
        assertEquals("6496c8", color.hexString())
        assertEquals(Color(50, 75, 100, 120), color.withDarken(0.5f))
        assertEquals(Color(150, 100, 100, 180), color.blend(Color(200, 50, 0, 240), 0.5f, 0.5f))
        assertEquals(color.blend(Color(200, 50, 0, 240), 0.5f, 0.5f), color.blend(Color(200, 50, 0, 240).integer, 0.5f, 0.5f))
        assertEquals(color, color.blend(null, 0.5f))
        assertEquals(color.integer, color.multiply())
        assertEquals(color.withAlpha(23), IntVariant(color.withAlpha(23).integer).decodeTyped(typeOf<Color>()))
        assertEquals(Color(0x00123456), Color.parseString("123456"))
    }

    private fun fixtures(kind: String): List<List<Int>> = requireNotNull(javaClass.getResourceAsStream("/color/jdk21-colors.csv"))
        .bufferedReader().useLines { lines ->
            lines.filter { it.startsWith("$kind,") }.map { row ->
                row.substringAfter(',').split(',').map(String::toInt)
            }.toList()
        }
}
