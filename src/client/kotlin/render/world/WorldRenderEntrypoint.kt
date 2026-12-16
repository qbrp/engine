package org.lain.engine.client.render.world

import icyllis.arc3d.core.Matrix4
import icyllis.arc3d.core.Vector3
import icyllis.arc3d.sketch.Matrix
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener
import net.minecraft.client.Minecraft
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager
import org.joml.Matrix4d
import org.joml.Matrix4f
import org.joml.Quaterniond
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3dc
import org.joml.Vector3f
import org.lain.engine.client.EngineClient
import org.lain.engine.client.MinecraftEngineClientPlatform
import org.lain.engine.client.mc.ImmediateVertexConsumers
import org.lain.engine.client.mc.MinecraftClient
import org.lain.engine.mc.square
import org.lain.engine.mc.engineId
import org.lain.engine.mc.voxelPos
import org.lain.engine.world.EngineChunkPos
import org.lain.engine.world.pos

private val textCache = TextCache()

fun registerWorldRenderEvents(
    client: Minecraft,
    engineClient: EngineClient,
    eventBus: MinecraftEngineClientPlatform,
    decalsStorage: DecalSystem
) {
    val labels = WorldLabelRenderPass()
    ClientLifecycleEvents.CLIENT_STOPPING.register { labels.close() }
    ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> labels.clearAcousticDebugCache() }
    ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
        object : SimpleSynchronousResourceReloadListener {
            override fun getFabricId() = engineId("acoustic_debug_labels")

            override fun onResourceManagerReload(resourceManager: ResourceManager) {
                labels.clearAcousticDebugCache()
            }
        }
    )

    WorldRenderEvents.AFTER_ENTITIES.register { renderContext ->
        val gameSession = engineClient.gameSession ?: return@register
        val matrices = renderContext.matrixStack() ?: return@register
        val vertexConsumers = renderContext.consumers() as? ImmediateVertexConsumers ?: return@register
        val camera = renderContext.camera()
        val cameraPos = camera.position
        val images = decalsStorage.getBlockImages(
            gameSession.mainPlayer.pos,
            MinecraftClient.options.renderDistance().get()
        )
        matrices.pushPose()
        matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z)
        for ((pos, image) in images) {
            renderBlockDecals(image.gameTexture, pos, matrices, vertexConsumers)
        }
        matrices.popPose()
    }

    WorldRenderEvents.BEFORE_DEBUG_RENDER.register { renderContext ->
        val gameSession = engineClient.gameSession ?: return@register
        val matrices = renderContext.matrixStack() ?: return@register
        val bufferSource = renderContext.consumers() ?: return@register
        val camera = renderContext.camera() ?: return@register
        if (gameSession.client.developerMode) {
            gameSession.renderScene.renderEntityGizmos(matrices, bufferSource, camera)
        }
    }

    WorldRenderEvents.LAST.register { renderContext ->
        val gameSession = engineClient.gameSession ?: return@register
        val matrices = renderContext.matrixStack() ?: return@register
        val camera = renderContext.camera()
        val playerBlockPos = client.player?.blockPosition() ?: return@register

        engineClient.renderer.let { renderer ->
            renderer.viewMatrix = Matrix4f()
                .rotation(Quaternionf(camera.rotation()).conjugate())
                .translate(-camera.position.x.toFloat(), -camera.position.y.toFloat(), -camera.position.z.toFloat())
            renderer.projectionMatrix = renderContext.projectionMatrix()
        }

        val context = ImmediateWorldRenderContext(
            labels,
            client.font,
            matrices,
            screenRenderer = engineClient.renderer
        )
        val deltaTicks = renderContext.tickCounter().realtimeDeltaTicks
        try {
            with(context) {
                val acousticDebugVolumes = gameSession.acousticDebugVolumes
                if (engineClient.developerMode && engineClient.acousticDebug && acousticDebugVolumes.isNotEmpty()) {
                    renderAcousticDebugLabels(
                        eventBus.acousticDebugVolumesBlockPosCache,
                        playerBlockPos,
                        0f,
                        2f,
                        camera
                    )
                }

                val options = engineClient.options

                if ((!engineClient.renderer.hudHidden || gameSession.photoMode?.showChatBubbles != false) && options.chatBubbles) {
                    renderChatBubbles(
                        camera,
                        options.labelEasingDistance.toFloat(),
                        options.chatBubbleScale,
                        options.chatBubbleHeight,
                        options.chatBubbleBackgroundOpacity,
                        gameSession.chatBubbleList.bubbles,
                        options.chatBubbleIgnoreLightLevel,
                        deltaTicks
                    )
                }

                if (!engineClient.renderer.hudHidden) {
                    val visibleBlockHintChunks = EngineChunkPos(playerBlockPos.voxelPos()).square(1)
                    val visibleBlockHints = buildMap {
                        visibleBlockHintChunks
                            .mapNotNull { gameSession.world.chunkStorage.getChunk(it) }
                            .forEach { putAll(it.hints) }
                    }
                    renderBlockHints(
                        camera,
                        gameSession.hintState,
                        gameSession.inspection,
                        gameSession.inspectionMode,
                        300,
                        visibleBlockHints,
                        textCache,
                        deltaTicks
                    )
                }
            }
            labels.render(client)
        } finally {
            labels.discard()
        }
    }
}
