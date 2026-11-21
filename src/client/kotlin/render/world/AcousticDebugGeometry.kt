package org.lain.engine.client.render.world

import com.mojang.blaze3d.vertex.ByteBufferBuilder
import com.mojang.blaze3d.vertex.MeshData
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.blaze3d.vertex.VertexFormat
import it.unimi.dsi.fastutil.floats.FloatArrayList
import net.minecraft.client.gui.Font
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.core.BlockPos
import net.minecraft.util.CommonColors
import org.joml.Matrix4f
import org.lain.engine.client.render.ui.ColorMc
import org.lain.engine.mc.Text
import org.lwjgl.system.MemoryUtil
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

internal data class AcousticDebugLabel(val pos: BlockPos, val text: String, val color: Int)

internal class AcousticDebugLabelCache {
    private var volumes: List<Pair<BlockPos, Float>>? = null
    private var baseVolume = Float.NaN
    private var maxVolume = Float.NaN
    private var locale: Locale? = null
    val initialized get() = volumes != null
    var labels: List<AcousticDebugLabel> = emptyList()
        private set
    var revision = 0L
        private set

    fun update(volumes: List<Pair<BlockPos, Float>>, baseVolume: Float, maxVolume: Float): Boolean {
        val locale = Locale.getDefault(Locale.Category.FORMAT)
        if (this.baseVolume == baseVolume && this.maxVolume == maxVolume && this.locale == locale &&
            (this.volumes === volumes || this.volumes == volumes)
        ) {
            this.volumes = volumes
            return false
        }
        val numbers = HashMap<Float, String>()
        val labels = volumes.map { (pos, volume) ->
            val t = ((volume - baseVolume) / (maxVolume - baseVolume)).coerceIn(-1f, 1f)
            val color = if (volume > 0.05f) {
                ColorMc.color(
                    (255f * max(0f, t)).toInt(),
                    (255f * (1f - abs(t))).toInt(),
                    (255f * max(0f, -t)).toInt(),
                )
            } else CommonColors.GRAY
            AcousticDebugLabel(pos, numbers.getOrPut(volume) { String.format(locale, "%.2f", volume) }, color)
        }
        val changed = !initialized || this.labels != labels
        this.volumes = volumes
        this.baseVolume = baseVolume
        this.maxVolume = maxVolume
        this.locale = locale
        if (changed) {
            this.labels = labels
            revision++
        }
        return changed
    }

    fun clear() {
        if (!initialized) return
        volumes = null
        labels = emptyList()
        revision++
    }
}

internal data class AcousticGlyphTemplate(val width: Int, val parts: Map<RenderType, FloatArray>) {
    companion object {
        fun create(font: Font, value: String): AcousticGlyphTemplate {
            val text = Text.literal(value).visualOrderText
            val width = font.width(text)
            val parts = LinkedHashMap<RenderType, GlyphVertices>()
            val source = MultiBufferSource { type ->
                parts.getOrPut(LabelTextRenderTypes.replace(type)) { GlyphVertices() }
            }
            font.drawInBatch(
                text, -width / 2f, -font.lineHeight.toFloat(), -1, false,
                Matrix4f(), source, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT,
            )
            return AcousticGlyphTemplate(width, parts.mapValues { (_, vertices) -> vertices.values.toFloatArray() })
        }
    }

    private class GlyphVertices : VertexConsumer {
        val values = FloatArrayList()

        override fun addVertex(x: Float, y: Float, z: Float): VertexConsumer = apply {
            values.add(x)
            values.add(y)
            values.add(z)
            values.add(0f)
            values.add(0f)
        }

        override fun setUv(u: Float, v: Float): VertexConsumer = apply {
            values.set(values.size - 2, u)
            values.set(values.size - 1, v)
        }

        override fun setColor(r: Int, g: Int, b: Int, a: Int): VertexConsumer = this
        override fun setUv1(u: Int, v: Int): VertexConsumer = this
        override fun setUv2(u: Int, v: Int): VertexConsumer = this
        override fun setNormal(x: Float, y: Float, z: Float): VertexConsumer = this
    }
}

internal class AcousticDebugGeometry : AutoCloseable {
    val mask = AcousticDebugVertexBuilder()
    val text = LinkedHashMap<RenderType, AcousticDebugVertexBuilder>()

    fun add(label: AcousticDebugLabel, origin: BlockPos, glyph: AcousticGlyphTemplate, lineHeight: Int) {
        val x = (label.pos.x - origin.x).toFloat()
        val y = (label.pos.y - origin.y).toFloat()
        val z = (label.pos.z - origin.z).toFloat()
        val halfWidth = glyph.width / 2f + 1f
        val bottom = -lineHeight - 1f
        mask.add(x, y, z, -halfWidth, 0f, 0f, 0f, 0f, -1)
        mask.add(x, y, z, halfWidth, 0f, 0f, 0f, 0f, -1)
        mask.add(x, y, z, halfWidth, bottom, 0f, 0f, 0f, -1)
        mask.add(x, y, z, -halfWidth, bottom, 0f, 0f, 0f, -1)
        for ((type, vertices) in glyph.parts) {
            val buffer = text.getOrPut(type) { AcousticDebugVertexBuilder() }
            for (i in vertices.indices step 5) {
                buffer.add(x, y, z, vertices[i], vertices[i + 1], vertices[i + 2],
                    vertices[i + 3], vertices[i + 4], label.color)
            }
        }
    }

    override fun close() {
        mask.close()
        text.values.forEach { it.close() }
    }
}

internal class AcousticDebugVertexBuilder : AutoCloseable {
    private val allocator = ByteBufferBuilder(16 * 1024)
    private var vertexCount = 0

    fun add(x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float, u: Float, v: Float, color: Int) {
        // Position — блок относительно начала пакета; Offset — локальная вершина текста.
        val pointer = allocator.reserve(AcousticDebugShaders.format.vertexSize)
        MemoryUtil.memPutFloat(pointer, x)
        MemoryUtil.memPutFloat(pointer + 4, y)
        MemoryUtil.memPutFloat(pointer + 8, z)
        MemoryUtil.memPutByte(pointer + 12, (color ushr 16).toByte())
        MemoryUtil.memPutByte(pointer + 13, (color ushr 8).toByte())
        MemoryUtil.memPutByte(pointer + 14, color.toByte())
        MemoryUtil.memPutByte(pointer + 15, 255.toByte())
        MemoryUtil.memPutFloat(pointer + 16, u)
        MemoryUtil.memPutFloat(pointer + 20, v)
        MemoryUtil.memPutFloat(pointer + 24, dx)
        MemoryUtil.memPutFloat(pointer + 28, dy)
        MemoryUtil.memPutFloat(pointer + 32, dz)
        vertexCount++
    }

    fun build(): MeshData? {
        val result = allocator.build() ?: return null
        return MeshData(result, MeshData.DrawState(
            AcousticDebugShaders.format, vertexCount, VertexFormat.Mode.QUADS.indexCount(vertexCount),
            VertexFormat.Mode.QUADS, VertexFormat.IndexType.least(vertexCount),
        ))
    }

    override fun close() = allocator.close()
}
