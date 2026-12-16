package org.lain.engine.test.client.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.client.render.ui.hud.CaptionPlacement
import org.lain.engine.client.render.ui.hud.SpatialCaptionLayout

class SpatialCaptionLayoutTest {
    @Test
    fun `switch cooldown retains the selected side even when blocked`() {
        val layout = SpatialCaptionLayout(400f, 300f)
        layout.place(200f, 150f, 80f, 20f, CaptionPlacement.ABOVE)
        val result = layout.place(200f, 150f, 80f, 20f, CaptionPlacement.ABOVE, allowSwitch = false)
        assertEquals(CaptionPlacement.ABOVE, result.placement)
    }

    @Test
    fun `spacing fluctuations do not switch a side without actual overlap`() {
        val layout = SpatialCaptionLayout(400f, 300f)
        val first = layout.place(200f, 150f, 80f, 20f, CaptionPlacement.ABOVE)
        val second = layout.place(282f, 150f, 80f, 20f, CaptionPlacement.ABOVE)
        assertEquals(CaptionPlacement.ABOVE, second.placement)
        assertEquals(0f, first.bounds.overlapArea(second.bounds))
    }

    @Test
    fun `lower priority caption takes nearest free side`() {
        val layout = SpatialCaptionLayout(400f, 300f)
        val first = layout.place(200f, 150f, 80f, 20f, CaptionPlacement.ABOVE)
        val second = layout.place(200f, 150f, 80f, 20f, CaptionPlacement.ABOVE)

        assertEquals(CaptionPlacement.ABOVE, first.placement)
        assertEquals(CaptionPlacement.BELOW, second.placement)
        assertEquals(0f, first.bounds.overlapArea(second.bounds))
    }

    @Test
    fun `free current side is retained`() {
        val result = SpatialCaptionLayout(400f, 300f)
            .place(200f, 150f, 80f, 20f, CaptionPlacement.LEFT)

        assertEquals(CaptionPlacement.LEFT, result.placement)
        assertTrue(result.bounds.x + result.bounds.width < 200f)
    }

    @Test
    fun `candidates respect screen boundaries`() {
        val result = SpatialCaptionLayout(400f, 300f)
            .place(0f, 0f, 80f, 20f, CaptionPlacement.ABOVE)

        assertTrue(result.bounds.x >= 0f && result.bounds.y >= 0f)
        assertTrue(result.bounds.x + result.bounds.width <= 400f)
        assertTrue(result.bounds.y + result.bounds.height <= 300f)
    }

    @Test
    fun `oversized captions and fully occupied screen have a deterministic fallback`() {
        val layout = SpatialCaptionLayout(40f, 20f)
        val first = layout.place(20f, 10f, 80f, 30f, CaptionPlacement.ABOVE)
        val second = layout.place(20f, 10f, 80f, 30f, CaptionPlacement.ABOVE)

        assertEquals(first, second)
        assertEquals(0f, second.bounds.x)
        assertEquals(0f, second.bounds.y)
    }
}
