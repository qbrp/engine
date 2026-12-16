package org.lain.engine.client.render.ui.hud

import kotlin.math.max
import kotlin.math.min

enum class CaptionPlacement { ABOVE, BELOW, RIGHT, LEFT }

internal data class CaptionBounds(val x: Float, val y: Float, val width: Float, val height: Float) {
    val centerX get() = x + width / 2f
    val centerY get() = y + height / 2f

    fun overlapArea(other: CaptionBounds, gap: Float = 0f): Float {
        val overlapWidth = (min(x + width + gap, other.x + other.width) - max(x - gap, other.x)).coerceAtLeast(0f)
        val overlapHeight = (min(y + height + gap, other.y + other.height) - max(y - gap, other.y)).coerceAtLeast(0f)
        return overlapWidth * overlapHeight
    }
}

internal data class CaptionLayoutResult(val placement: CaptionPlacement, val bounds: CaptionBounds)

internal class SpatialCaptionLayout(private val screenWidth: Float, private val screenHeight: Float) {
    private val occupied = mutableListOf<CaptionBounds>()

    // Вызовы идут в порядке убывания приоритета; уже занятые места не сдвигаются.
    fun place(
        anchorX: Float,
        anchorY: Float,
        width: Float,
        height: Float,
        preferred: CaptionPlacement,
        allowSwitch: Boolean = true,
    ): CaptionLayoutResult {
        fun candidate(side: CaptionPlacement): CaptionLayoutResult {
            val centerX = anchorX + when (side) {
                CaptionPlacement.RIGHT -> width / 2f + ANCHOR_GAP
                CaptionPlacement.LEFT -> -width / 2f - ANCHOR_GAP
                else -> 0f
            }
            val centerY = anchorY + when (side) {
                CaptionPlacement.ABOVE -> -height / 2f - ANCHOR_GAP
                CaptionPlacement.BELOW -> height / 2f + ANCHOR_GAP
                else -> 0f
            }
            return CaptionLayoutResult(side, CaptionBounds(
                (centerX - width / 2f).coerceIn(0f, (screenWidth - width).coerceAtLeast(0f)),
                (centerY - height / 2f).coerceIn(0f, (screenHeight - height).coerceAtLeast(0f)),
                width, height,
            ))
        }

        val preferredCandidate = candidate(preferred)
        fun distanceFromPreferred(result: CaptionLayoutResult): Float {
            val dx = result.bounds.centerX - preferredCandidate.bounds.centerX
            val dy = result.bounds.centerY - preferredCandidate.bounds.centerY
            return dx * dx + dy * dy
        }
        fun overlap(result: CaptionLayoutResult): Float =
            occupied.sumOf { result.bounds.overlapArea(it, CAPTION_GAP).toDouble() }.toFloat()

        val candidates = CaptionPlacement.entries.map(::candidate).sortedBy(::distanceFromPreferred)
        val preferredOverlap = occupied.sumOf { preferredCandidate.bounds.overlapArea(it).toDouble() }.toFloat()
        // Текущую сторону сохраняем до реального пересечения; новой нужен запас CAPTION_GAP.
        val alternative = candidates.firstOrNull { overlap(it) == 0f } ?: candidates.minBy(::overlap)
        val improvement = overlap(preferredCandidate) - overlap(alternative)
        val result = if (!allowSwitch || preferredOverlap == 0f ||
            improvement <= max(MIN_OVERLAP_IMPROVEMENT, overlap(preferredCandidate) * 0.2f)) {
            preferredCandidate
        } else alternative
        occupied += result.bounds
        return result
    }

    companion object {
        private const val ANCHOR_GAP = 6f
        private const val CAPTION_GAP = 4f
        private const val MIN_OVERLAP_IMPROVEMENT = 16f
    }
}
