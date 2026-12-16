package org.lain.engine.client.render.ui.hud

import org.lain.engine.client.GameSession
import net.minecraft.client.gui.GuiGraphics
import org.lain.engine.client.render.ui.fill
import org.lain.engine.player.isSpectating
import org.lain.engine.util.Color
import org.lain.engine.util.SPEED_COLOR
import org.lain.engine.util.STAMINA_COLOR
import org.lain.engine.util.math.lerp
import kotlin.math.abs
import kotlin.math.pow

data class MovementStatusRenderState(
    var speedWidth: Float = 0f,
    var staminaWidth: Float = 0f,
    var opacity: Float = 0f,
    var unchangedTicks: Float = MOVEMENT_STATUS_HIDE_DELAY_TICKS,
    var lastIntention: Float? = null,
    var lastStamina: Float? = null,
)

private const val BAR_SEGMENT_COUNT = 13
private const val BAR_SEGMENT_SIZE = 4f
private const val BAR_SEGMENT_GAP = 1f
private const val BAR_SEGMENT_INSET = 1f
private const val BAR_WIDTH = BAR_SEGMENT_COUNT * (BAR_SEGMENT_SIZE + BAR_SEGMENT_GAP) - BAR_SEGMENT_GAP
private const val BAR_HEIGHT = BAR_SEGMENT_SIZE
private const val BAR_GAP = 2f
private const val BAR_X = 2f
private const val BAR_BOTTOM_PADDING = 1.5f
private const val MOVEMENT_STATUS_HIDE_DELAY_TICKS = 30f
private const val MOVEMENT_STATUS_CHANGE_EPSILON = 0.0005f

fun renderMovementStatus(
    context: GuiGraphics,
    renderState: MovementStatusRenderState,
    gameSession: GameSession,
    dt: Float
) {
    val renderer = gameSession.client.renderer
    val shouldRenderHud = !renderer.hudHidden && renderer.isFirstPerson && !gameSession.mainPlayer.isSpectating && !renderer.chatOpen

    val intention = gameSession.movementManager.intention.coerceIn(0f, 1f)
    val stamina = gameSession.movementManager.stamina.coerceIn(0f, 1f)
    val changed = renderState.lastIntention?.let { abs(it - intention) > MOVEMENT_STATUS_CHANGE_EPSILON } ?: true ||
        renderState.lastStamina?.let { abs(it - stamina) > MOVEMENT_STATUS_CHANGE_EPSILON } ?: true

    if (changed) {
        renderState.unchangedTicks = 0f
        renderState.lastIntention = intention
        renderState.lastStamina = stamina
    } else {
        renderState.unchangedTicks += dt
    }

    val targetOpacity = if (shouldRenderHud && renderState.unchangedTicks <= MOVEMENT_STATUS_HIDE_DELAY_TICKS) 1f else 0f
    renderState.opacity = lerp(renderState.opacity, targetOpacity, 1f - 0.7f.pow(dt))

    val widthStep = 1f - 0.5f.pow(dt.coerceAtLeast(0f))
    renderState.speedWidth = lerp(renderState.speedWidth, BAR_WIDTH * intention, widthStep)
    renderState.staminaWidth = lerp(renderState.staminaWidth, BAR_WIDTH * stamina, widthStep)
    if (renderState.opacity <= 0.01f) return

    val bottom = context.guiHeight() - BAR_BOTTOM_PADDING
    renderBar(
        context,
        BAR_X,
        bottom - BAR_HEIGHT * 2f - BAR_GAP,
        renderState.speedWidth,
        SPEED_COLOR,
        renderState.opacity
    )
    renderBar(
        context,
        BAR_X,
        bottom - BAR_HEIGHT,
        renderState.staminaWidth,
        STAMINA_COLOR,
        renderState.opacity
    )
}

private fun renderBar(
    context: GuiGraphics,
    x: Float,
    y: Float,
    width: Float,
    color: Color,
    opacity: Float
) {
    val fillRight = x + width.coerceIn(0f, BAR_WIDTH)
    val backgroundOuter = color.withOpacity(opacity * 0.12f).integer
    val backgroundInner = color.withOpacity(opacity * 0.18f).integer
    val filledOuter = color.withOpacity(opacity * 0.35f).integer
    val filledInner = color.withOpacity(opacity * 0.6f).integer

    repeat(BAR_SEGMENT_COUNT) { index ->
        val left = x + index * (BAR_SEGMENT_SIZE + BAR_SEGMENT_GAP)
        val right = left + BAR_SEGMENT_SIZE
        val innerLeft = left + BAR_SEGMENT_INSET
        val innerRight = right - BAR_SEGMENT_INSET
        val innerTop = y + BAR_SEGMENT_INSET
        val innerBottom = y + BAR_HEIGHT - BAR_SEGMENT_INSET

        context.fill(left, y, right, y + BAR_HEIGHT, backgroundOuter)
        context.fill(innerLeft, innerTop, innerRight, innerBottom, backgroundInner)

        if (fillRight > left) {
            context.fill(left, y, minOf(right, fillRight), y + BAR_HEIGHT, filledOuter)
        }
        if (fillRight > innerLeft) {
            context.fill(innerLeft, innerTop, minOf(innerRight, fillRight), innerBottom, filledInner)
        }
    }
}

private fun Color.withOpacity(opacity: Float): Color {
    return withAlpha((alpha * opacity).toInt().coerceIn(0, 255))
}
