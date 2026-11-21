package org.lain.engine.client.render.world

import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexFormatElement
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback
import net.minecraft.client.renderer.ShaderInstance
import org.lain.engine.mc.engineId

internal object AcousticDebugShaders {
    private val offset = VertexFormatElement.register(
        (VertexFormatElement.MAX_COUNT - 1 downTo 0).first { VertexFormatElement.byId(it) == null },
        0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, 3,
    )
    val format: VertexFormat = VertexFormat.builder()
        .add("Position", VertexFormatElement.POSITION)
        .add("Color", VertexFormatElement.COLOR)
        .add("UV0", VertexFormatElement.UV0)
        .add("Offset", offset)
        .build()

    lateinit var mask: ShaderInstance
        private set
    lateinit var color: ShaderInstance
        private set
    lateinit var intensity: ShaderInstance
        private set

    fun register() {
        CoreShaderRegistrationCallback.EVENT.register { context ->
            context.register(engineId("acoustic_label_depth"), format) { mask = it }
            context.register(engineId("acoustic_label"), format) { color = it }
            context.register(engineId("acoustic_label_intensity"), format) { intensity = it }
        }
    }
}
