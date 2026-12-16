package org.lain.engine.client.render.world

import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Camera
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.debug.DebugRenderer
import net.minecraft.util.Mth
import net.minecraft.world.phys.AABB
import org.lain.cyberia.ecs.*
import org.lain.engine.client.render.scene.RenderScene
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.snapshot
import org.lain.engine.world.Location
import org.lain.engine.world.World
import org.lain.engine.util.Color

data class EntityGizmo(
    val sourceEntity: EntityId,
    val position: ImmutableEVec3,
    val previousPosition: ImmutableEVec3,
    val color: Color,
) : Component

fun World.extractEntityGizmos(scene: RenderScene) {
    // Историю сохраняем по исходной сущности: узлы сцены пересоздаются каждый тик.
    val previousPositions = HashMap<EntityId, ImmutableEVec3>()
    scene.iterate<EntityGizmo> { entity, gizmo ->
        previousPositions[gizmo.sourceEntity] = gizmo.position
        entity.destroy()
    }
    iterate<Location> { entity, location ->
        val position = location.position.snapshot()
        val persistentId = entity.getComponent<PersistentIdComponent>()?.id?.toString()
        val hue = persistentId?.let { (it.hashCode().toUInt().toLong() % 360).toFloat() / 360f } ?: 0.5f
        val gizmo = EntityGizmo(
            entity, position, previousPositions[entity] ?: position, Color.getHSBColor(hue, 0.65f, 0.9f),
        )
        with(scene) {
            addEntity {
                setComponent(gizmo)
            }
        }
    }
}

fun RenderScene.renderEntityGizmos(matrices: PoseStack, bufferSource: MultiBufferSource, camera: Camera) {
    val cameraPos = camera.position
    val partialTick = camera.partialTickTime.toDouble()
    val dot = AABB(-0.15, -0.15, -0.15, 0.15, 0.15, 0.15)
    iterate<EntityGizmo> { _, gizmo ->
        val (x, y, z) = gizmo.position
        val previous = gizmo.previousPosition
        val color = gizmo.color

        matrices.pushPose()
        matrices.translate(
            Mth.lerp(partialTick, previous.x.toDouble(), x.toDouble()) - cameraPos.x,
            Mth.lerp(partialTick, previous.y.toDouble(), y.toDouble()) - cameraPos.y,
            Mth.lerp(partialTick, previous.z.toDouble(), z.toDouble()) - cameraPos.z,
        )

        DebugRenderer.renderFilledBox(
            matrices,
            bufferSource,
            dot,
            color.red / 255f,
            color.green / 255f,
            color.blue / 255f,
            0.5f
        )

        matrices.popPose()
    }
}
