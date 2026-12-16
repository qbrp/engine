package org.lain.engine.client.render.ui.hud

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.util.FormattedCharSequence
import org.lain.engine.client.chat.EngineMessageText
import org.lain.engine.client.mc.MinecraftClient
import org.lain.engine.client.render.ScreenRenderer
import org.lain.engine.client.util.EngineOptions
import org.lain.engine.util.Color
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.util.math.MutableVec2
import org.lain.engine.util.math.joml4f
import org.lain.engine.util.math.lerp
import org.lain.engine.util.math.smoothstep
import org.lain.engine.util.text.TextNode
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

private const val CAPTION_FADE_DURATION_TICKS = 7f
private const val EDGE_TRANSITION_DURATION_TICKS = 7f
private const val PLACEMENT_X_DECAY_PER_TICK = 0.75f
private const val PLACEMENT_Y_DECAY_PER_TICK = 0.75f
private const val PLACEMENT_SWITCH_DELAY_TICKS = 10f

data class SpatialCaptionScalingSettings(
    val easeDistance: Float = 2f,
    val maxDistance: Float = 24f,
    val scaleReduction: Float = 0.45f,
) {
    init {
        require(easeDistance.isFinite() && easeDistance >= 0f)
        require(maxDistance.isFinite() && maxDistance > easeDistance)
        require(scaleReduction in 0f..1f)
    }
}

data class SpatialCaptionAngularFadeSettings(
    val startAngleDegrees: Float = 10f,
    val endAngleDegrees: Float = 100f,
) {
    init {
        require(startAngleDegrees.isFinite() && startAngleDegrees >= 0f)
        require(endAngleDegrees.isFinite() && endAngleDegrees > startAngleDegrees && endAngleDegrees <= 180f)
    }

    fun opacityAt(angleDegrees: Float): Float {
        val fadeProgress = progressBetween(angleDegrees, startAngleDegrees, endAngleDegrees)
        return lerp(1f, 0f, smoothstep(fadeProgress))
    }
}

// До начала диапазона прогресс равен 0, после конца — 1.
private fun progressBetween(value: Float, start: Float, end: Float): Float =
    ((value - start) / (end - start)).coerceIn(0f, 1f)

private fun angleFromCameraDegrees(x: Float, y: Float, z: Float): Float {
    val distance = sqrt(x * x + y * y + z * z)
    if (distance <= 0.00001f) return 0f

    // Камера смотрит вдоль -Z; скалярное произведение с этим направлением равно -z.
    val cosine = (-z / distance).coerceIn(-1f, 1f)
    val angleRadians = acos(cosine)
    return Math.toDegrees(angleRadians.toDouble()).toFloat()
}

class SpatialCaptions(
    private val renderer: ScreenRenderer,
    private val options: EngineOptions
) {
    private val showed = mutableListOf<SpatialCaption>()

    fun addText(
        pos: MutableEVec3,
        text: TextNode,
        priority: Int = 0,
        preferredPlacement: CaptionPlacement = CaptionPlacement.ABOVE,
    ) {
        val client = MinecraftClient
        showed += SpatialCaption(
            ChatBubble(
                EngineMessageText(text)
                    .lines(options.chatBubbleLineWidth)
                    .toMutableList(),
                client.font
            ),
            pos,
            MutableVec2(client.window.guiScaledWidth / 2f, client.window.guiScaledHeight / 2f),
            400f,
            1f,
            EdgePolicy.SHRINK,
            priority = priority,
            preferredPlacement = preferredPlacement,
        )
    }

    fun render(context: GuiGraphics, dt: Float) {
        val layout = SpatialCaptionLayout(context.guiWidth().toFloat(), context.guiHeight().toFloat())
        showed.sortedByDescending { it.priority }.forEach {
            it.renderWithLayout(context, renderer, dt, layout)
        }
        showed.removeIf { it.ticks > it.lifetime }
    }
}

interface SpatialCaptionWidget {
    val width: Int // intrinsic
    val height: Int // intrinsic

    fun render(context: GuiGraphics, progress: Float, opacity: Float, dt: Float)
}

class ChatBubble(
    val lines: MutableList<FormattedCharSequence>,
    private val font: Font
) : SpatialCaptionWidget {
    override val width: Int
        get() = lines.maxOfOrNull { font.width(it) } ?: 0
    override val height: Int
        get() = font.lineHeight * lines.size

    override fun render(context: GuiGraphics, progress: Float, opacity: Float, dt: Float) {
        val textAlpha = (255f * opacity).toInt().coerceIn(0, 255)
        if (textAlpha <= 3) return
        context.fill(0, 0, width, height, BACKGROUND.withAlpha(BACKGROUND.alpha * opacity / 255f).integer)
        val textColor = Color.WHITE.withAlpha(textAlpha).integer
        lines.forEachIndexed { index, sequence ->
            context.drawCenteredString(font, sequence, width / 2, index * font.lineHeight, textColor)
        }
    }

    companion object {
        private val BACKGROUND = Color.BLACK.withAlpha(0.3f)
    }
}

enum class EdgePolicy {
    HIDE,
    SHRINK,
    NOTHING
}

private object EdgeCaptionDots : SpatialCaptionWidget {
    private const val SIZE_MULTIPLIER = 1.2f
    private const val DOT_COUNT = 3
    private const val DOT_SIZE = 1
    private const val DOT_GAP = 4
    private const val PADDING_X = 3
    private const val PADDING_Y = 4
    private const val BASE_WIDTH = PADDING_X * 2 + DOT_COUNT * DOT_SIZE + (DOT_COUNT - 1) * DOT_GAP
    private const val BASE_HEIGHT = PADDING_Y * 2 + DOT_SIZE

    override val width = ceil(BASE_WIDTH * SIZE_MULTIPLIER).toInt()
    override val height = ceil(BASE_HEIGHT * SIZE_MULTIPLIER).toInt()

    override fun render(context: GuiGraphics, progress: Float, opacity: Float, dt: Float) {
        val alpha = (255f * opacity).toInt().coerceIn(0, 255)
        if (alpha <= 3) return
        context.pose().pushPose()
        context.pose().translate((width - BASE_WIDTH * SIZE_MULTIPLIER) / 2f, (height - BASE_HEIGHT * SIZE_MULTIPLIER) / 2f, 0f)
        context.pose().scale(SIZE_MULTIPLIER, SIZE_MULTIPLIER, 1f)
        context.fill(0, 0, BASE_WIDTH, BASE_HEIGHT, Color.BLACK.withAlpha((76f * opacity).toInt()).integer)
        val color = Color.WHITE.withAlpha(alpha).integer
        repeat(DOT_COUNT) { index ->
            val x = PADDING_X + index * (DOT_SIZE + DOT_GAP)
            context.fill(x, PADDING_Y, x + DOT_SIZE, PADDING_Y + DOT_SIZE, color)
        }
        context.pose().popPose()
    }
}

/** Привязанный к мировому пространству UI-элемент*/
class SpatialCaption(
    val widget: SpatialCaptionWidget,
    val position: MutableEVec3,
    val screenPosition: MutableVec2,
    val lifetime: Float,
    val scale: Float,
    val edgePolicy: EdgePolicy,
    val scaling: SpatialCaptionScalingSettings = SpatialCaptionScalingSettings(),
    val angularFade: SpatialCaptionAngularFadeSettings = SpatialCaptionAngularFadeSettings(),
    val priority: Int = 0,
    preferredPlacement: CaptionPlacement = CaptionPlacement.ABOVE,
) {
    var placement: CaptionPlacement = preferredPlacement
        private set
    private var nextPlacementSwitchTick = 0f
    private var currentScale = scale
    private var edgeTransition = 0f
    private val edgeAnchor = MutableVec2(1f, 0f)
    private var wasOutsideScreen = false
    private var previousScreenAnchor: MutableVec2? = null
    var ticks: Float = 0f

    fun render(ctx: GuiGraphics, renderer: ScreenRenderer, dt: Float) {
        renderWithLayout(ctx, renderer, dt, SpatialCaptionLayout(ctx.guiWidth().toFloat(), ctx.guiHeight().toFloat()))
    }

    internal fun renderWithLayout(ctx: GuiGraphics, renderer: ScreenRenderer, dt: Float, layout: SpatialCaptionLayout) {
        val projected = position
            .joml4f(1f)
            .mul(renderer.viewMatrix)

        val angleDegrees = angleFromCameraDegrees(projected.x, projected.y, projected.z)
        val angularOpacity = angularFade.opacityAt(angleDegrees)
        val distance = sqrt(projected.x * projected.x + projected.y * projected.y + projected.z * projected.z)

        projected.mul(renderer.projectionMatrix)

        val divisor = abs(projected.w).coerceAtLeast(0.00001f)
        projected.x /= divisor
        projected.y /= divisor
        projected.z /= divisor

        if (projected.w <= 0f) {
            val factor = max(abs(projected.x), abs(projected.y)).coerceAtLeast(0.00001f)
            projected.x /= factor
            projected.y /= factor
        }

        val projectedX = (projected.x + 1f) / 2f
        val projectedY = (1f - projected.y) / 2f

        val distanceProgress = progressBetween(distance, scaling.easeDistance, scaling.maxDistance)
        val distanceScaleFactor = lerp(1f, 1f - scaling.scaleReduction, distanceProgress)

        currentScale = scale * distanceScaleFactor

        val window = renderer.window
        val projectedScreenX = projectedX * window.widthDp
        val projectedScreenY = projectedY * window.heightDp

        val atEdge = projected.w <= 0f

        val outsideScreen = atEdge || abs(projected.x) > 1f || abs(projected.y) > 1f
        if (outsideScreen && !wasOutsideScreen) {
            // Сторону фиксируем при выходе из кадра, до искажения проекции у плоскости камеры.
            val directionLength = max(abs(projected.x), abs(projected.y))
            if (directionLength > 0.00001f) {
                edgeAnchor.set(projected.x / directionLength, -projected.y / directionLength)
            }
        }
        wasOutsideScreen = outsideScreen

        val targetTransition = if (atEdge && edgePolicy != EdgePolicy.NOTHING) 1f else 0f
        val transitionStep = dt.coerceAtLeast(0f) / EDGE_TRANSITION_DURATION_TICKS
        edgeTransition += (targetTransition - edgeTransition).coerceIn(-transitionStep, transitionStep)
        val edgeBlend = smoothstep(edgeTransition)
        val dotsOpacity = if (edgePolicy == EdgePolicy.SHRINK) edgeBlend else 0f

        val halfWidth = widget.width * currentScale / 2f
        val halfHeight = widget.height * currentScale / 2f
        val marginX = halfWidth.coerceAtMost(window.widthDp / 2f)
        val marginY = halfHeight.coerceAtMost(window.heightDp / 2f)
        // За кадром весь виджет следует сохранённому краю, а не неустойчивой проекции.
        val useEdgeAnchor = outsideScreen && edgePolicy != EdgePolicy.NOTHING
        var targetScreenX = if (useEdgeAnchor) {
            window.widthDp / 2f + edgeAnchor.x * (window.widthDp / 2f - marginX)
        } else projectedScreenX.coerceIn(marginX, window.widthDp - marginX)
        var targetScreenY = if (useEdgeAnchor) {
            window.heightDp / 2f + edgeAnchor.y * (window.heightDp / 2f - marginY)
        } else projectedScreenY.coerceIn(marginY, window.heightDp - marginY)

        // Проекция уже использует интерполированную камеру кадра. Её смещение переносим без задержки.
        val previousAnchor = previousScreenAnchor
        if (previousAnchor == null) {
            screenPosition.set(targetScreenX, targetScreenY)
            previousScreenAnchor = MutableVec2(targetScreenX, targetScreenY)
        } else {
            screenPosition.addMutate(targetScreenX - previousAnchor.x, targetScreenY - previousAnchor.y)
            previousAnchor.set(targetScreenX, targetScreenY)
        }

        val fadeDuration = minOf(CAPTION_FADE_DURATION_TICKS, lifetime / 2f).coerceAtLeast(0.00001f)
        val fade = (minOf(ticks, lifetime - ticks) / fadeDuration).coerceIn(0f, 1f)
        val opacity = smoothstep(fade)
        val progress = (ticks / lifetime).coerceIn(0f, 1f)
        val widgetOpacity = opacity * angularOpacity * (1f - edgeBlend)
        if (widgetOpacity * 255f > 3f) {
            // Сторона меняет цель до интерполяции, не подменяя уже сглаженную позицию.
            val result = layout.place(targetScreenX, targetScreenY,
                widget.width * currentScale, widget.height * currentScale, placement,
                allowSwitch = ticks >= nextPlacementSwitchTick)
            if (placement != result.placement) {
                placement = result.placement
                nextPlacementSwitchTick = ticks + PLACEMENT_SWITCH_DELAY_TICKS
            }
            targetScreenX = result.bounds.centerX
            targetScreenY = result.bounds.centerY
        }

        val lerpAlphaX = 1f - PLACEMENT_X_DECAY_PER_TICK.pow(dt.coerceAtLeast(0f))
        val lerpAlphaY = 1f - PLACEMENT_Y_DECAY_PER_TICK.pow(dt.coerceAtLeast(0f))
        screenPosition.lerpX(targetScreenX, lerpAlphaX, screenPosition)
        screenPosition.lerpY(targetScreenY, lerpAlphaY, screenPosition)

        if (widgetOpacity * 255f > 3f) {
            val bounds = CaptionBounds(
                (screenPosition.x - halfWidth).coerceIn(0f, (window.widthDp - halfWidth * 2f).coerceAtLeast(0f)),
                (screenPosition.y - halfHeight).coerceIn(0f, (window.heightDp - halfHeight * 2f).coerceAtLeast(0f)),
                widget.width * currentScale, widget.height * currentScale,
            )
            renderAt(ctx, widget, bounds, progress, widgetOpacity, dt)
        }
        if (opacity * dotsOpacity * 255f > 3f) {
            val dotsMarginX = (EdgeCaptionDots.width / 2f).coerceAtMost(window.widthDp / 2f)
            val dotsMarginY = (EdgeCaptionDots.height / 2f).coerceAtMost(window.heightDp / 2f)
            val dotsX = window.widthDp / 2f + edgeAnchor.x * (window.widthDp / 2f - dotsMarginX)
            val dotsY = window.heightDp / 2f + edgeAnchor.y * (window.heightDp / 2f - dotsMarginY)
            val bounds = CaptionBounds(dotsX - dotsMarginX, dotsY - dotsMarginY,
                EdgeCaptionDots.width.toFloat(), EdgeCaptionDots.height.toFloat())
            renderAt(ctx, EdgeCaptionDots, bounds, progress, opacity * dotsOpacity, dt, renderScale = 1f)
        }

        ticks += dt
    }

    private fun renderAt(
        ctx: GuiGraphics,
        renderedWidget: SpatialCaptionWidget,
        bounds: CaptionBounds,
        progress: Float,
        opacity: Float,
        dt: Float,
        renderScale: Float = currentScale,
    ) {
        ctx.pose().pushPose()
        ctx.pose().translate(bounds.x, bounds.y, 0f)
        ctx.pose().scale(renderScale, renderScale, 1f)
        renderedWidget.render(ctx, progress, opacity, dt)
        ctx.pose().popPose()
    }
}
