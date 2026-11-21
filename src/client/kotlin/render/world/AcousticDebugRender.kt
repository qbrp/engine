package org.lain.engine.client.render.world

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexBuffer
import net.minecraft.client.Camera
import net.minecraft.client.gui.Font
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.core.BlockPos
import org.joml.Matrix4f

context(ctx: ImmediateWorldRenderContext)
fun renderAcousticDebugLabels(
    volumes: List<Pair<BlockPos, Float>>,
    playerPos: BlockPos,
    baseVolume: Float,
    maxVolume: Float,
    camera: Camera,
) {
    ctx.labels.submitAcousticDebug(volumes, playerPos, baseVolume, maxVolume, camera, ctx.matrices.last().pose())
}

internal class AcousticDebugRenderer : AutoCloseable {
    private val data = AcousticDebugLabelCache()
    private val glyphs = HashMap<String, AcousticGlyphTemplate>()
    private val textBuffers = LinkedHashMap<RenderType, VertexBuffer>()
    private var maskBuffer: VertexBuffer? = null
    private var builtRevision = -1L
    private var origin: BlockPos = BlockPos.ZERO
    private var frame: Frame? = null
    val submitted get() = frame != null

    fun submit(
        volumes: List<Pair<BlockPos, Float>>,
        playerPos: BlockPos,
        baseVolume: Float,
        maxVolume: Float,
        camera: Camera,
        matrix: Matrix4f,
    ) {
        data.update(volumes, baseVolume, maxVolume)
        frame = Frame(playerPos, camera, Matrix4f(matrix))
    }

    fun prepare(font: Font) {
        if (!submitted || builtRevision == data.revision) return
        origin = data.labels.firstOrNull()?.pos ?: BlockPos.ZERO
        glyphs.keys.retainAll(data.labels.mapTo(HashSet()) { it.text })
        try {
            AcousticDebugGeometry().use { geometry ->
                for (label in data.labels) {
                    val glyph = glyphs.getOrPut(label.text) { AcousticGlyphTemplate.create(font, label.text) }
                    geometry.add(label, origin, glyph, font.lineHeight)
                }
                val mask = geometry.mask.build()
                if (mask == null) {
                    maskBuffer?.close()
                    maskBuffer = null
                } else {
                    val buffer = maskBuffer ?: VertexBuffer(VertexBuffer.Usage.DYNAMIC).also { maskBuffer = it }
                    buffer.bind()
                    buffer.upload(mask)
                }
                val used = HashSet<RenderType>()
                for ((type, builder) in geometry.text) {
                    val mesh = builder.build() ?: continue
                    val buffer = textBuffers.getOrPut(type) { VertexBuffer(VertexBuffer.Usage.DYNAMIC) }
                    buffer.bind()
                    buffer.upload(mesh)
                    used += type
                }
                textBuffers.entries.removeIf { (type, buffer) ->
                    if (type in used) return@removeIf false
                    buffer.close()
                    true
                }
            }
            builtRevision = data.revision
        } finally {
            VertexBuffer.unbind()
        }
    }

    fun renderMask() {
        val buffer = maskBuffer ?: return
        render(buffer, LabelTextRenderTypes.depthMask, AcousticDebugShaders.mask)
    }

    fun renderText() {
        for ((type, buffer) in textBuffers) {
            val shader = if (LabelTextRenderTypes.isIntensity(type)) AcousticDebugShaders.intensity
                else AcousticDebugShaders.color
            render(buffer, type, shader)
        }
    }

    private fun render(buffer: VertexBuffer, type: RenderType, shader: ShaderInstance) {
        val frame = frame ?: return
        type.setupRenderState()
        try {
            val cameraPos = frame.camera.position
            checkNotNull(shader.getUniform("CameraOffset")).set(
                (cameraPos.x - origin.x).toFloat(), (cameraPos.y - origin.y).toFloat(), (cameraPos.z - origin.z).toFloat(),
            )
            checkNotNull(shader.getUniform("HiddenPos")).set(
                (frame.playerPos.x - origin.x).toFloat(),
                (frame.playerPos.y - origin.y).toFloat(),
                (frame.playerPos.z - origin.z).toFloat(),
            )
            checkNotNull(shader.getUniform("BillboardMat")).set(
                Matrix4f().rotate(frame.camera.rotation()).scale(0.025f, -0.025f, 0.025f),
            )
            buffer.bind()
            buffer.drawWithShader(
                Matrix4f(RenderSystem.getModelViewMatrix()).mul(frame.matrix),
                RenderSystem.getProjectionMatrix(), shader,
            )
        } finally {
            VertexBuffer.unbind()
            type.clearRenderState()
        }
    }

    fun clearIfInactive() {
        if (!submitted && data.initialized) clear()
    }

    fun discard() {
        frame = null
    }

    fun clear() {
        textBuffers.values.forEach { it.close() }
        textBuffers.clear()
        maskBuffer?.close()
        maskBuffer = null
        glyphs.clear()
        data.clear()
        builtRevision = -1L
        frame = null
    }

    override fun close() = clear()

    private data class Frame(val playerPos: BlockPos, val camera: Camera, val matrix: Matrix4f)
}
