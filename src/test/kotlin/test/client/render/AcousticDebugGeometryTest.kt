package org.lain.engine.test.client.render

import com.mojang.blaze3d.vertex.VertexFormat
import java.nio.ByteOrder
import java.util.Locale
import net.minecraft.SharedConstants
import net.minecraft.client.renderer.RenderType
import net.minecraft.core.BlockPos
import net.minecraft.server.Bootstrap
import net.minecraft.util.CommonColors
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.lain.engine.client.render.world.AcousticDebugGeometry
import org.lain.engine.client.render.world.AcousticDebugLabel
import org.lain.engine.client.render.world.AcousticDebugLabelCache
import org.lain.engine.client.render.world.AcousticDebugVertexBuilder
import org.lain.engine.client.render.world.AcousticGlyphTemplate

class AcousticDebugGeometryTest {
    companion object {
        @JvmStatic
        @BeforeAll
        fun bootstrapMinecraft() {
            SharedConstants.tryDetectVersion()
            Bootstrap.bootStrap()
        }
    }

    @Test
    fun unchangedFramesAndIdenticalNetworkPacketsReuseLabels() {
        val cache = AcousticDebugLabelCache()
        val volumes = listOf(BlockPos.ZERO to 0.5f, BlockPos(1, 2, 3) to 1.5f)
        assertTrue(cache.update(volumes, 1f, 2f))
        val labels = cache.labels
        val revision = cache.revision

        repeat(300) { assertFalse(cache.update(volumes, 1f, 2f)) }
        val nextPacket = volumes.map { (pos, volume) -> BlockPos(pos.x, pos.y, pos.z) to volume }
        assertFalse(cache.update(nextPacket, 1f, 2f))

        assertSame(labels, cache.labels)
        assertEquals(revision, cache.revision)
    }

    @Test
    fun valuePositionAndColorRangeChangesInvalidateLabels() {
        val cache = AcousticDebugLabelCache()
        assertTrue(cache.update(listOf(BlockPos.ZERO to 1f), 1f, 2f))
        assertTrue(cache.update(listOf(BlockPos.ZERO to 1.5f), 1f, 2f))
        assertTrue(cache.update(listOf(BlockPos(1, 0, 0) to 1.5f), 1f, 2f))
        assertTrue(cache.update(listOf(BlockPos(1, 0, 0) to 1.5f), 0.5f, 2f))
        assertTrue(cache.update(listOf(BlockPos(1, 0, 0) to 1.5f), 0.5f, 3f))
        assertEquals(5L, cache.revision)
    }

    @Test
    fun labelsPreserveVolumeColors() {
        val cache = AcousticDebugLabelCache()
        cache.update(listOf(
            BlockPos(0, 0, 0) to 0.05f,
            BlockPos(1, 0, 0) to 1f,
            BlockPos(2, 0, 0) to 2f,
            BlockPos(3, 0, 0) to 0.5f,
        ), 1f, 2f)
        assertEquals(listOf(CommonColors.GRAY and 0xffffff, 0x00ff00, 0xff0000, 0x007f7f),
            cache.labels.map { it.color and 0xffffff })
    }

    @Test
    fun visuallyIdenticalVolumeChangesKeepTheSameGeometryRevision() {
        val cache = AcousticDebugLabelCache()
        cache.update(listOf(BlockPos.ZERO to 1.00001f), 1f, 2f)
        val labels = cache.labels
        val revision = cache.revision
        assertFalse(cache.update(listOf(BlockPos.ZERO to 1.00002f), 1f, 2f))
        assertSame(labels, cache.labels)
        assertEquals(revision, cache.revision)
    }

    @Test
    fun clearForcesRebuildingTheSameSnapshot() {
        val cache = AcousticDebugLabelCache()
        val volumes = listOf(BlockPos.ZERO to 1f)
        cache.update(volumes, 1f, 2f)
        val revision = cache.revision
        cache.clear()
        assertFalse(cache.initialized)
        assertTrue(cache.labels.isEmpty())
        assertTrue(cache.update(volumes, 1f, 2f))
        assertTrue(cache.revision > revision)
    }

    @Test
    fun localeChangeReformatsTheSameSnapshot() {
        val previous = Locale.getDefault(Locale.Category.FORMAT)
        try {
            val cache = AcousticDebugLabelCache()
            val volumes = listOf(BlockPos.ZERO to 1.25f)
            Locale.setDefault(Locale.Category.FORMAT, Locale.US)
            cache.update(volumes, 1f, 2f)
            assertEquals("1.25", cache.labels.single().text)
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            assertTrue(cache.update(volumes, 1f, 2f))
            assertEquals("1,25", cache.labels.single().text)
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previous)
        }
    }

    @Test
    fun thousandsOfLabelsShareOneTextMeshAndOneMask() {
        val type = RenderType.debugQuads()
        val glyph = AcousticGlyphTemplate(8, mapOf(type to quad))
        val origin = BlockPos(29_000_000, -64, -29_000_000)
        AcousticDebugGeometry().use { geometry ->
            repeat(4096) { i ->
                geometry.add(AcousticDebugLabel(origin.offset(i, 0, 0), "1.00", 0x123456), origin, glyph, 9)
            }
            assertEquals(1, geometry.text.size)
            geometry.text.getValue(type).build()!!.use { mesh ->
                assertEquals(4096 * 4, mesh.drawState().vertexCount())
                assertEquals(4096 * 6, mesh.drawState().indexCount())
                assertEquals(36, mesh.drawState().format().vertexSize)
                assertEquals(listOf(0, 12, 16, 24),
                    mesh.drawState().format().elements.map { mesh.drawState().format().getOffset(it) })
                val vertices = mesh.vertexBuffer().order(ByteOrder.nativeOrder())
                assertEquals(0f, vertices.getFloat(0))
                assertEquals(0f, vertices.getFloat(4))
                assertEquals(0f, vertices.getFloat(8))
                assertEquals(0x12, vertices.get(12).toInt() and 255)
                assertEquals(0x34, vertices.get(13).toInt() and 255)
                assertEquals(0x56, vertices.get(14).toInt() and 255)
                assertEquals(255, vertices.get(15).toInt() and 255)
                assertEquals(-4f, vertices.getFloat(24))
                assertEquals(-9f, vertices.getFloat(28))
                assertEquals(4095f, vertices.getFloat((4095 * 4) * 36))
            }
            geometry.mask.build()!!.use { mesh ->
                assertEquals(4096 * 4, mesh.drawState().vertexCount())
                val vertices = mesh.vertexBuffer().order(ByteOrder.nativeOrder())
                assertEquals(-5f, vertices.getFloat(24))
                assertEquals(-10f, vertices.getFloat(2 * 36 + 28))
            }
        }
    }

    @Test
    fun atlasPagesAreBatchedAcrossLabels() {
        val types = listOf(RenderType.debugQuads(), RenderType.debugStructureQuads())
        val glyph = AcousticGlyphTemplate(8, types.associateWith { quad })
        AcousticDebugGeometry().use { geometry ->
            repeat(100) { i ->
                geometry.add(AcousticDebugLabel(BlockPos(i, 2, 3), "1.00", -1), BlockPos.ZERO, glyph, 9)
            }
            assertEquals(2, geometry.text.size)
            geometry.text.values.forEach { builder ->
                builder.build()!!.use { mesh -> assertEquals(400, mesh.drawState().vertexCount()) }
            }
        }
    }

    @Test
    fun largeMeshesUse32BitIndices() {
        AcousticDebugVertexBuilder().use { builder ->
            repeat(65_540) { builder.add(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, -1) }
            builder.build()!!.use { mesh ->
                assertEquals(VertexFormat.IndexType.INT, mesh.drawState().indexType())
                assertEquals(98_310, mesh.drawState().indexCount())
            }
        }
    }

    private val quad = floatArrayOf(
        -4f, -9f, 0f, 0f, 0f,
        4f, -9f, 0f, 1f, 0f,
        4f, 0f, 0f, 1f, 1f,
        -4f, 0f, 0f, 0f, 1f,
    )
}
