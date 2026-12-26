package com.happypuppy.cratercommand.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation ShapeRenderer vector iconography for Crater Command HUD,
 * command rail, campaign stars, settings rows, and modal utility buttons.
 *
 * Caller must have an active ShapeRenderer.begin(ShapeType.Filled) pass
 * (with GameUiPrimitives.enableAlphaBlend() already called).
 */
object UiIcons {
    private const val DEG_TO_RAD = (PI / 180.0).toFloat()

    // Precomputed 8-tooth gear unit vectors (zero per-frame trig)
    private val GEAR_COS = FloatArray(8) { i -> cos(i * 45.0 * PI / 180.0).toFloat() }
    private val GEAR_SIN = FloatArray(8) { i -> sin(i * 45.0 * PI / 180.0).toFloat() }

    // Precomputed 5-point star unit vectors (10 alternating outer/inner vertices)
    private val STAR_COS = FloatArray(10) { i -> cos((90.0 + i * 36.0) * PI / 180.0).toFloat() }
    private val STAR_SIN = FloatArray(10) { i -> sin((90.0 + i * 36.0) * PI / 180.0).toFloat() }

    // Precomputed semicircular arch unit vectors (0..180 deg in 10 steps) for padlock shackle
    private val ARCH_COS = FloatArray(11) { i -> cos((i * 18.0) * PI / 180.0).toFloat() }
    private val ARCH_SIN = FloatArray(11) { i -> sin((i * 18.0) * PI / 180.0).toFloat() }

    // Precomputed 5-ray upward impact burst unit vectors (18, 54, 90, 126, 162 deg) for contact fuse
    private val SPARK5_COS = FloatArray(5) { i -> cos((18.0 + i * 36.0) * PI / 180.0).toFloat() }
    private val SPARK5_SIN = FloatArray(5) { i -> sin((18.0 + i * 36.0) * PI / 180.0).toFloat() }
    private const val DIAG_45 = 0.70710677f

    /**
     * Bold launching artillery shell with ignition blast rays for the icon-only Fire button.
     * Zero per-frame allocations (no capturing local functions).
     */
    fun drawFireIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val fx = DIAG_45 * scale
        val fy = DIAG_45 * scale
        val px = -fy
        val py = fx

        shapes.color = color
        // Stabilizer base / drive band at shell tail
        drawQuad(
            shapes,
            cx + fx * -2.6f + px * -5.8f, cy + fy * -2.6f + py * -5.8f,
            cx + fx * -2.6f + px * +5.8f, cy + fy * -2.6f + py * +5.8f,
            cx + fx * -0.2f + px * +4.6f, cy + fy * -0.2f + py * +4.6f,
            cx + fx * -0.2f + px * -4.6f, cy + fy * -0.2f + py * -4.6f,
        )
        // Main cylindrical shell body
        drawQuad(
            shapes,
            cx + fx * -1.4f + px * -4.5f, cy + fy * -1.4f + py * -4.5f,
            cx + fx * -1.4f + px * +4.5f, cy + fy * -1.4f + py * +4.5f,
            cx + fx * +5.4f + px * +4.5f, cy + fy * +5.4f + py * +4.5f,
            cx + fx * +5.4f + px * -4.5f, cy + fy * +5.4f + py * -4.5f,
        )
        // Curved ogive shoulder + pointed artillery warhead nose
        drawQuad(
            shapes,
            cx + fx * +5.2f + px * -4.5f, cy + fy * +5.2f + py * -4.5f,
            cx + fx * +5.2f + px * +4.5f, cy + fy * +5.2f + py * +4.5f,
            cx + fx * +8.8f + px * +2.8f, cy + fy * +8.8f + py * +2.8f,
            cx + fx * +8.8f + px * -2.8f, cy + fy * +8.8f + py * -2.8f,
        )
        shapes.triangle(
            cx + fx * +8.6f + px * -2.9f, cy + fy * +8.6f + py * -2.9f,
            cx + fx * +8.6f + px * +2.9f, cy + fy * +8.6f + py * +2.9f,
            cx + fx * +12.8f, cy + fy * +12.8f,
        )

        // Crisp warhead collar cutout for high-contrast silhouette readability
        shapes.color = bgCutout
        drawQuad(
            shapes,
            cx + fx * +2.8f + px * -4.8f, cy + fy * +2.8f + py * -4.8f,
            cx + fx * +2.8f + px * +4.8f, cy + fy * +2.8f + py * +4.8f,
            cx + fx * +4.2f + px * +4.8f, cy + fy * +4.2f + py * +4.8f,
            cx + fx * +4.2f + px * -4.8f, cy + fy * +4.2f + py * -4.8f,
        )

        // Three-tongue ignition / muzzle blast rays trailing the shell
        shapes.color = color
        shapes.triangle(
            cx + fx * -4.0f + px * -2.6f, cy + fy * -4.0f + py * -2.6f,
            cx + fx * -4.0f + px * +2.6f, cy + fy * -4.0f + py * +2.6f,
            cx + fx * -12.6f, cy + fy * -12.6f,
        )
        shapes.triangle(
            cx + fx * -3.6f + px * +2.6f, cy + fy * -3.6f + py * +2.6f,
            cx + fx * -5.6f + px * +5.4f, cy + fy * -5.6f + py * +5.4f,
            cx + fx * -10.2f + px * +7.6f, cy + fy * -10.2f + py * +7.6f,
        )
        shapes.triangle(
            cx + fx * -3.6f + px * -2.6f, cy + fy * -3.6f + py * -2.6f,
            cx + fx * -5.6f + px * -5.4f, cy + fy * -5.6f + py * -5.4f,
            cx + fx * -10.2f + px * -7.6f, cy + fy * -10.2f + py * -7.6f,
        )
    }

    fun drawPauseIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val barW = 5.2f * scale
        val barH = 18.0f * scale
        val gap = 6.0f * scale
        val corner = 1.8f * scale
        val bottomY = cy - barH * 0.5f
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - gap * 0.5f - barW, bottomY, barW, barH, corner, color)
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx + gap * 0.5f, bottomY, barW, barH, corner, color)
    }

    /**
     * Fast-forward double play triangle icon.
     */
    fun drawFastForwardIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val halfH = 8.2f * scale
        val triW = 8.6f * scale
        shapes.color = color
        val x1 = cx - triW * 0.92f
        shapes.triangle(x1, cy - halfH, x1, cy + halfH, x1 + triW, cy)
        val x2 = cx + 0.4f * scale
        shapes.triangle(x2, cy - halfH, x2, cy + halfH, x2 + triW, cy)
    }

    /**
     * Artillery target crosshair icon for AIM mode.
     */
    fun drawCrosshairIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val rOut = 8.4f * scale
        val rIn = 6.0f * scale
        val tickOut = 11.4f * scale
        val tickIn = 4.2f * scale
        val thick = 2.4f * scale

        shapes.color = color
        shapes.circle(cx, cy, rOut, 20)
        shapes.color = bgCutout
        shapes.circle(cx, cy, rIn, 18)

        shapes.color = color
        // Four cardinal reticle ticks
        shapes.rect(cx - thick * 0.5f, cy + tickIn, thick, tickOut - tickIn)
        shapes.rect(cx - thick * 0.5f, cy - tickOut, thick, tickOut - tickIn)
        shapes.rect(cx + tickIn, cy - thick * 0.5f, tickOut - tickIn, thick)
        shapes.rect(cx - tickOut, cy - thick * 0.5f, tickOut - tickIn, thick)
        // Center aiming pip
        shapes.circle(cx, cy, 2.1f * scale, 10)
    }

    /**
     * 4-way pan / move-map arrows icon for MAP mode.
     */
    fun drawMovePanIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        scale: Float = 1f,
    ) {
        val shaftHalf = 7.4f * scale
        val thick = 2.4f * scale
        val tip = 11.2f * scale
        val base = 6.2f * scale
        val barb = 3.8f * scale

        shapes.color = color
        // Crossed shafts
        shapes.rect(cx - shaftHalf, cy - thick * 0.5f, shaftHalf * 2f, thick)
        shapes.rect(cx - thick * 0.5f, cy - shaftHalf, thick, shaftHalf * 2f)
        // Top arrow
        shapes.triangle(cx, cy + tip, cx - barb, cy + base, cx + barb, cy + base)
        // Bottom arrow
        shapes.triangle(cx, cy - tip, cx - barb, cy - base, cx + barb, cy - base)
        // Right arrow
        shapes.triangle(cx + tip, cy, cx + base, cy + barb, cx + base, cy - barb)
        // Left arrow
        shapes.triangle(cx - tip, cy, cx - base, cy + barb, cx - base, cy - barb)
    }

    /**
     * Magnifying glass zoom-in (+) or zoom-out (-) icon for icon-only camera zoom buttons.
     */
    fun drawZoomIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        zoomIn: Boolean,
        scale: Float = 1f,
    ) {
        val lensX = cx - 2.2f * scale
        val lensY = cy + 2.2f * scale
        val rOut = 9.0f * scale
        val rIn = 6.5f * scale

        shapes.color = color
        // Angled handle extending toward bottom-right
        drawThickLine(
            shapes,
            lensX + 5.6f * scale,
            lensY - 5.6f * scale,
            cx + 10.6f * scale,
            cy - 10.6f * scale,
            3.2f * scale,
        )
        shapes.circle(cx + 10.6f * scale, cy - 10.6f * scale, 1.6f * scale, 8)

        // Magnifier ring
        shapes.circle(lensX, lensY, rOut, 22)
        shapes.color = bgCutout
        shapes.circle(lensX, lensY, rIn, 20)

        // Minus or Plus symbol centered inside the lens
        shapes.color = color
        val barLen = 7.4f * scale
        val barThick = 2.4f * scale
        shapes.rect(lensX - barLen * 0.5f, lensY - barThick * 0.5f, barLen, barThick)
        if (zoomIn) {
            shapes.rect(lensX - barThick * 0.5f, lensY - barLen * 0.5f, barThick, barLen)
        }
    }

    /**
     * Camera viewfinder icon (auto camera) or expand/fit-frame corners icon (manual camera mode).
     */
    fun drawCameraOrFitIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        fitMode: Boolean,
        scale: Float = 1f,
    ) {
        shapes.color = color
        if (fitMode) {
            // Four outward corner brackets suggesting "fit full battlefield"
            val o = 10.5f * scale
            val len = 6.2f * scale
            val t = 2.6f * scale
            // Top-left
            shapes.rect(cx - o, cy + o - t, len, t)
            shapes.rect(cx - o, cy + o - len, t, len)
            // Top-right
            shapes.rect(cx + o - len, cy + o - t, len, t)
            shapes.rect(cx + o - t, cy + o - len, t, len)
            // Bottom-left
            shapes.rect(cx - o, cy - o, len, t)
            shapes.rect(cx - o, cy - o, t, len)
            // Bottom-right
            shapes.rect(cx + o - len, cy - o, len, t)
            shapes.rect(cx + o - t, cy - o, t, len)
            // Inner center dot
            shapes.rect(cx - 2.6f * scale, cy - 2.6f * scale, 5.2f * scale, 5.2f * scale)
        } else {
            // Crisp camera body + top bump + lens cutout
            GameUiPrimitives.drawRoundedRectFilled(
                shapes, cx - 11.2f * scale, cy - 7.4f * scale, 22.4f * scale, 14.0f * scale, 2.4f * scale, color,
            )
            drawQuad(
                shapes,
                cx - 5.2f * scale, cy + 6.4f * scale,
                cx - 3.4f * scale, cy + 9.8f * scale,
                cx + 3.4f * scale, cy + 9.8f * scale,
                cx + 5.2f * scale, cy + 6.4f * scale,
            )
            shapes.color = bgCutout
            shapes.circle(cx, cy - 0.6f * scale, 4.8f * scale, 16)
            shapes.color = color
            shapes.circle(cx, cy - 0.6f * scale, 2.4f * scale, 12)
        }
    }

    fun drawLeftArrowIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val thick = 3.2f * scale
        val leftX = cx - 9.0f * scale
        val rightX = cx + 9.4f * scale
        drawThickLine(shapes, leftX + 2.0f * scale, cy, rightX, cy, thick)
        drawThickLine(shapes, leftX, cy, cx - 1.0f * scale, cy + 7.6f * scale, thick)
        drawThickLine(shapes, leftX, cy, cx - 1.0f * scale, cy - 7.6f * scale, thick)
        shapes.circle(leftX, cy, thick * 0.5f, 8)
        shapes.circle(rightX, cy, thick * 0.5f, 8)
        shapes.circle(cx - 1.0f * scale, cy + 7.6f * scale, thick * 0.5f, 8)
        shapes.circle(cx - 1.0f * scale, cy - 7.6f * scale, thick * 0.5f, 8)
    }

    fun drawRightArrowIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val thick = 3.2f * scale
        val leftX = cx - 9.4f * scale
        val rightX = cx + 9.0f * scale
        drawThickLine(shapes, leftX, cy, rightX - 2.0f * scale, cy, thick)
        drawThickLine(shapes, rightX, cy, cx + 1.0f * scale, cy + 7.6f * scale, thick)
        drawThickLine(shapes, rightX, cy, cx + 1.0f * scale, cy - 7.6f * scale, thick)
        shapes.circle(leftX, cy, thick * 0.5f, 8)
        shapes.circle(rightX, cy, thick * 0.5f, 8)
        shapes.circle(cx + 1.0f * scale, cy + 7.6f * scale, thick * 0.5f, 8)
        shapes.circle(cx + 1.0f * scale, cy - 7.6f * scale, thick * 0.5f, 8)
    }

    /**
     * Compact double chevron wind-direction indicator (replaces ASCII ">>" and "<<").
     */
    fun drawWindChevronIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        pointRight: Boolean,
        color: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        val dir = if (pointRight) 1f else -1f
        val hw = 3.4f * scale
        val hh = 5.4f * scale
        val thick = 2.4f * scale
        for (i in 0 until 2) {
            val ox = cx + (i - 0.5f) * 6.4f * scale
            val tipX = ox + dir * hw
            val tailX = ox - dir * hw
            drawThickLine(shapes, tailX, cy + hh, tipX, cy, thick)
            drawThickLine(shapes, tailX, cy - hh, tipX, cy, thick)
            shapes.circle(tipX, cy, thick * 0.5f, 8)
        }
    }

    fun drawBackArrowIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        drawLeftArrowIcon(shapes, cx, cy, color, scale)
    }

    fun drawCloseIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val d = 8.0f * scale
        val thick = 3.2f * scale
        drawThickLine(shapes, cx - d, cy - d, cx + d, cy + d, thick)
        drawThickLine(shapes, cx - d, cy + d, cx + d, cy - d, thick)
        shapes.circle(cx - d, cy - d, thick * 0.5f, 8)
        shapes.circle(cx + d, cy + d, thick * 0.5f, 8)
        shapes.circle(cx - d, cy + d, thick * 0.5f, 8)
        shapes.circle(cx + d, cy - d, thick * 0.5f, 8)
    }

    fun drawSettingsGearIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, bgCutout: Color, scale: Float = 1f) {
        shapes.color = color
        val innerR = 7.4f * scale
        val outerR = 12.6f * scale
        val halfW = 2.4f * scale
        for (i in 0 until 8) {
            val ux = GEAR_COS[i]
            val uy = GEAR_SIN[i]
            val px = -uy * halfW
            val py = ux * halfW
            val x1 = cx + ux * innerR
            val y1 = cy + uy * innerR
            val x2 = cx + ux * outerR
            val y2 = cy + uy * outerR
            drawQuad(
                shapes,
                x1 - px, y1 - py,
                x1 + px, y1 + py,
                x2 + px * 0.82f, y2 + py * 0.82f,
                x2 - px * 0.82f, y2 - py * 0.82f,
            )
        }
        shapes.circle(cx, cy, 9.2f * scale, 22)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 4.3f * scale, 16)
    }

    fun drawInfoIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, bgCutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 12.2f * scale, 24)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 9.8f * scale, 22)

        shapes.color = color
        shapes.circle(cx, cy + 5.2f * scale, 1.85f * scale, 12)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 1.65f * scale,
            cy - 6.6f * scale,
            3.3f * scale,
            8.8f * scale,
            1.4f * scale,
            color,
        )
    }

    fun drawRestartIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val rMid = 10.2f * scale
        val halfThick = 2.1f * scale
        shapes.color = color
        drawArcStroke(shapes, cx, cy, rMid - halfThick, rMid + halfThick, startDeg = -20f, endDeg = -310f, segments = 22)
        drawClockwiseArrowhead(shapes, cx, cy, rMid, angleDeg = 50f, tipLen = 6.8f * scale, backLen = 1.6f * scale, barbHalfW = 5.6f * scale)
    }

    fun drawHomeIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, bgCutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.triangle(
            cx - 13.5f * scale, cy + 0.5f * scale,
            cx + 13.5f * scale, cy + 0.5f * scale,
            cx, cy + 12.2f * scale,
        )
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 9.6f * scale,
            cy - 11.2f * scale,
            19.2f * scale,
            12.8f * scale,
            2.0f * scale,
            color,
        )
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 3.2f * scale,
            cy - 11.4f * scale,
            6.4f * scale,
            7.8f * scale,
            1.4f * scale,
            bgCutout,
        )
    }

    /**
     * Filled or hollow 5-point star icon (replaces ASCII "*"/"-" on campaign tiles and victory modal).
     */
    fun drawStarIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color? = null,
        scale: Float = 1f,
    ) {
        val rOut = 11.6f * scale
        val rIn = 5.0f * scale
        shapes.color = color
        drawStarShape(shapes, cx, cy, rOut, rIn)
        if (bgCutout != null) {
            shapes.color = bgCutout
            drawStarShape(shapes, cx, cy, rOut * 0.64f, rIn * 0.58f)
        }
    }

    private fun drawStarShape(shapes: ShapeRenderer, cx: Float, cy: Float, rOut: Float, rIn: Float) {
        for (i in 0 until 10) {
            val next = (i + 1) % 10
            val r1 = if (i % 2 == 0) rOut else rIn
            val r2 = if (next % 2 == 0) rOut else rIn
            shapes.triangle(
                cx, cy,
                cx + STAR_COS[i] * r1, cy + STAR_SIN[i] * r1,
                cx + STAR_COS[next] * r2, cy + STAR_SIN[next] * r2,
            )
        }
    }

    fun drawSpeakerIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        shapes.rect(cx - 8.5f * scale, cy - 3.6f * scale, 4.2f * scale, 7.2f * scale)
        drawQuad(
            shapes,
            cx - 4.6f * scale, cy - 3.6f * scale,
            cx + 1.0f * scale, cy - 8.2f * scale,
            cx + 1.0f * scale, cy + 8.2f * scale,
            cx - 4.6f * scale, cy + 3.6f * scale,
        )
        if (!muted) {
            drawArcStroke(shapes, cx + 1.6f * scale, cy, 3.2f * scale, 5.0f * scale, startDeg = 48f, endDeg = -48f, segments = 8)
            drawArcStroke(shapes, cx + 1.6f * scale, cy, 6.8f * scale, 8.6f * scale, startDeg = 52f, endDeg = -52f, segments = 10)
        } else {
            drawThickLine(shapes, cx + 3.6f * scale, cy - 4.0f * scale, cx + 9.6f * scale, cy + 4.0f * scale, 2.2f * scale)
            drawThickLine(shapes, cx + 3.6f * scale, cy + 4.0f * scale, cx + 9.6f * scale, cy - 4.0f * scale, 2.2f * scale)
        }
    }

    fun drawMusicNoteIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx - 5.2f * scale, cy - 5.2f * scale, 3.0f * scale, 12)
        shapes.circle(cx + 4.4f * scale, cy - 3.8f * scale, 3.0f * scale, 12)
        shapes.rect(cx - 3.2f * scale, cy - 5.2f * scale, 2.2f * scale, 12.2f * scale)
        shapes.rect(cx + 6.4f * scale, cy - 3.8f * scale, 2.2f * scale, 12.6f * scale)
        drawQuad(
            shapes,
            cx - 3.2f * scale, cy + 7.0f * scale,
            cx + 8.6f * scale, cy + 9.2f * scale,
            cx + 8.6f * scale, cy + 6.4f * scale,
            cx - 3.2f * scale, cy + 4.2f * scale,
        )
        if (muted) {
            drawThickLine(shapes, cx - 9.0f * scale, cy - 8.0f * scale, cx + 9.0f * scale, cy + 8.5f * scale, 2.4f * scale)
        }
    }

    fun drawHapticsIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, bgCutout: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - 4.6f * scale, cy - 8.2f * scale, 9.2f * scale, 16.4f * scale, 2.0f * scale, color)
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - 3.0f * scale, cy - 5.4f * scale, 6.0f * scale, 10.8f * scale, 1.0f * scale, bgCutout)
        shapes.color = color
        if (!muted) {
            shapes.rect(cx - 7.8f * scale, cy - 5.2f * scale, 1.8f * scale, 10.4f * scale)
            shapes.rect(cx + 6.0f * scale, cy - 5.2f * scale, 1.8f * scale, 10.4f * scale)
            shapes.rect(cx - 10.6f * scale, cy - 2.8f * scale, 1.6f * scale, 5.6f * scale)
            shapes.rect(cx + 9.0f * scale, cy - 2.8f * scale, 1.6f * scale, 5.6f * scale)
        } else {
            drawThickLine(shapes, cx - 8.8f * scale, cy - 7.8f * scale, cx + 8.8f * scale, cy + 7.8f * scale, 2.3f * scale)
        }
    }

    fun drawMotionIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, reduced: Boolean, scale: Float = 1f) {
        shapes.color = color
        val r = 5.4f * scale
        shapes.triangle(cx + 3.0f * scale, cy + r, cx + 3.0f * scale + r, cy, cx + 3.0f * scale, cy - r)
        shapes.triangle(cx + 3.0f * scale, cy + r, cx + 3.0f * scale - r, cy, cx + 3.0f * scale, cy - r)
        if (!reduced) {
            shapes.rect(cx - 9.4f * scale, cy + 3.2f * scale, 6.6f * scale, 2.0f * scale)
            shapes.rect(cx - 10.8f * scale, cy - 1.0f * scale, 7.6f * scale, 2.0f * scale)
            shapes.rect(cx - 8.4f * scale, cy - 5.2f * scale, 5.6f * scale, 2.0f * scale)
        } else {
            shapes.rect(cx - 9.2f * scale, cy - 1.0f * scale, 5.8f * scale, 2.0f * scale)
        }
    }

    /**
     * High-contrast split circle icon (left half filled, right half hollow).
     */
    fun drawHighContrastIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, bgCutout: Color, scale: Float = 1f) {
        val rOut = 9.8f * scale
        val rIn = 7.2f * scale
        shapes.color = color
        shapes.circle(cx, cy, rOut, 24)
        shapes.color = bgCutout
        shapes.circle(cx, cy, rIn, 22)
        // Fill left semicircle
        shapes.color = color
        shapes.arc(cx, cy, rIn + 0.4f * scale, 90f, 180f, 14)
    }

    /**
     * Trajectory dotted arc icon for Trajectory Stub setting row.
     */
    fun drawTrajectoryIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        // Three parabolic arc dots rising and curving right
        shapes.circle(cx - 7.8f * scale, cy - 4.4f * scale, 2.2f * scale, 10)
        shapes.circle(cx - 2.4f * scale, cy + 2.8f * scale, 2.2f * scale, 10)
        shapes.circle(cx + 4.4f * scale, cy + 4.4f * scale, 2.2f * scale, 10)
        shapes.circle(cx + 8.6f * scale, cy - 0.6f * scale, 1.8f * scale, 10)
        if (muted) {
            drawThickLine(shapes, cx - 9.0f * scale, cy - 7.8f * scale, cx + 9.0f * scale, cy + 7.8f * scale, 2.2f * scale)
        }
    }

    /**
     * Ghost last-shot icon (hollow ring + subtle trailing arc).
     */
    fun drawGhostArcIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, bgCutout: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        drawArcStroke(shapes, cx + 2.0f * scale, cy - 8.5f * scale, 9.6f * scale, 11.8f * scale, startDeg = 148f, endDeg = 42f, segments = 12)
        shapes.circle(cx + 2.0f * scale, cy + 2.0f * scale, 3.6f * scale, 12)
        shapes.color = bgCutout
        shapes.circle(cx + 2.0f * scale, cy + 2.0f * scale, 1.8f * scale, 10)
        if (muted) {
            shapes.color = color
            drawThickLine(shapes, cx - 9.0f * scale, cy - 7.8f * scale, cx + 9.0f * scale, cy + 7.8f * scale, 2.2f * scale)
        }
    }

    /**
     * Heat-seeker / radar-homing lock reticle icon for the icon-only Guidance rail toggle.
     */
    fun drawHeatGuidanceIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val o = 10.6f * scale
        val len = 4.8f * scale
        val t = 2.2f * scale

        shapes.color = color
        // Four corner target-lock brackets
        shapes.rect(cx - o, cy + o - t, len, t)
        shapes.rect(cx - o, cy + o - len, t, len)
        shapes.rect(cx + o - len, cy + o - t, len, t)
        shapes.rect(cx + o - t, cy + o - len, t, len)
        shapes.rect(cx - o, cy - o, len, t)
        shapes.rect(cx - o, cy - o, t, len)
        shapes.rect(cx + o - len, cy - o, len, t)
        shapes.rect(cx + o - t, cy - o, t, len)

        // Concentric homing ring
        shapes.circle(cx, cy, 6.8f * scale, 20)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 4.6f * scale, 18)

        // Glowing central heat diamond core
        shapes.color = color
        val d = 3.0f * scale
        shapes.triangle(cx, cy + d, cx + d, cy, cx, cy - d)
        shapes.triangle(cx, cy + d, cx - d, cy, cx, cy - d)
    }

    /**
     * Contact-impact detonation spark icon for the icon-only Fuse rail toggle.
     */
    fun drawContactFuseIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val barY = cy - 7.8f * scale
        val impactY = cy - 4.8f * scale

        // Surface contact strike bar at bottom
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 10.4f * scale,
            barY - 1.4f * scale,
            20.8f * scale,
            2.8f * scale,
            1.3f * scale,
            color,
        )

        // 5-ray detonation spark burst radiating upward from impact point (precomputed unit vectors)
        shapes.color = color
        val baseW = 1.9f * scale
        for (i in 0 until 5) {
            val ux = SPARK5_COS[i]
            val uy = SPARK5_SIN[i]
            val px = -uy * baseW
            val py = ux * baseW
            val rayLen = if (i == 2) 14.2f * scale else if (i == 1 || i == 3) 12.6f * scale else 10.8f * scale
            val startR = 3.2f * scale
            val sx = cx + ux * startR
            val sy = impactY + uy * startR
            shapes.triangle(
                sx - px, sy - py,
                sx + px, sy + py,
                cx + ux * rayLen, impactY + uy * rayLen,
            )
        }

        // Detonator core at contact point
        shapes.circle(cx, impactY, 4.0f * scale, 14)
        shapes.color = bgCutout
        shapes.circle(cx, impactY, 1.8f * scale, 10)
    }

    /**
     * Bold minus icon (replaces raw ASCII "-" on Match Setup player stepper).
     */
    fun drawMinusIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val w = 18.0f * scale
        val h = 3.8f * scale
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - w * 0.5f, cy - h * 0.5f, w, h, h * 0.5f, color)
    }

    /**
     * Bold plus icon (replaces raw ASCII "+" on Match Setup player stepper).
     */
    fun drawPlusIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val len = 18.0f * scale
        val thick = 3.8f * scale
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - len * 0.5f, cy - thick * 0.5f, len, thick, thick * 0.5f, color)
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - thick * 0.5f, cy - len * 0.5f, thick, len, thick * 0.5f, color)
    }

    /**
     * Padlock icon for locked Campaign stage tiles (replaces raw "LOCKED" text).
     */
    fun drawPadlockIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val archCy = cy + 4.4f * scale
        val rIn = 3.8f * scale
        val rOut = 6.2f * scale
        val legThick = 2.4f * scale

        shapes.color = color
        // Shackle vertical legs
        shapes.rect(cx - rOut, cy + 0.6f * scale, legThick, 3.8f * scale)
        shapes.rect(cx + rIn, cy + 0.6f * scale, legThick, 3.8f * scale)
        // Semicircular shackle arch (precomputed unit vectors, zero per-frame trig)
        for (i in 0 until 10) {
            val c0 = ARCH_COS[i]
            val s0 = ARCH_SIN[i]
            val c1 = ARCH_COS[i + 1]
            val s1 = ARCH_SIN[i + 1]
            drawQuad(
                shapes,
                cx + c0 * rIn, archCy + s0 * rIn,
                cx + c0 * rOut, archCy + s0 * rOut,
                cx + c1 * rOut, archCy + s1 * rOut,
                cx + c1 * rIn, archCy + s1 * rIn,
            )
        }

        // Solid lock body
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 8.4f * scale,
            cy - 10.0f * scale,
            16.8f * scale,
            11.8f * scale,
            2.2f * scale,
            color,
        )

        // Keyhole cutout
        shapes.color = bgCutout
        shapes.circle(cx, cy - 2.8f * scale, 2.1f * scale, 12)
        shapes.rect(cx - 1.05f * scale, cy - 7.4f * scale, 2.1f * scale, 4.4f * scale)
    }

    /**
     * Terrain mound with falling soil crumbs (Match Setup DIRT toggle & Armory Earth/Eng tab).
     */
    fun drawTerrainMoundIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val baseY = cy - 7.6f * scale
        shapes.color = color
        // Ground baseline
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 10.6f * scale,
            baseY,
            21.2f * scale,
            2.6f * scale,
            1.2f * scale,
            color,
        )
        // Primary sculpted hill mound + secondary shoulder ridge
        shapes.triangle(
            cx - 9.4f * scale, baseY + 2.0f * scale,
            cx + 8.6f * scale, baseY + 2.0f * scale,
            cx - 1.2f * scale, cy + 4.4f * scale,
        )
        shapes.triangle(
            cx - 1.4f * scale, baseY + 2.0f * scale,
            cx + 9.6f * scale, baseY + 2.0f * scale,
            cx + 4.6f * scale, cy + 1.4f * scale,
        )
        // Subtle contour ridge cutout
        shapes.color = bgCutout
        drawThickLine(
            shapes,
            cx - 1.2f * scale, cy + 1.4f * scale,
            cx + 2.4f * scale, baseY + 2.6f * scale,
            1.5f * scale,
        )
        // Falling dirt pebbles above ridge
        shapes.color = color
        shapes.circle(cx - 1.2f * scale, cy + 8.2f * scale, 1.7f * scale, 10)
        shapes.circle(cx + 4.2f * scale, cy + 6.4f * scale, 1.5f * scale, 10)
        shapes.circle(cx - 5.8f * scale, cy + 5.6f * scale, 1.4f * scale, 10)
    }

    /**
     * Cloud and wind/rain streaks icon (Match Setup WX toggle).
     */
    fun drawWeatherCloudIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        // Cloud body
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 8.2f * scale,
            cy - 1.6f * scale,
            16.4f * scale,
            6.2f * scale,
            3.0f * scale,
            color,
        )
        shapes.circle(cx - 4.4f * scale, cy + 3.4f * scale, 4.2f * scale, 14)
        shapes.circle(cx + 1.0f * scale, cy + 5.0f * scale, 5.2f * scale, 16)
        shapes.circle(cx + 5.6f * scale, cy + 2.4f * scale, 3.8f * scale, 14)

        // Angled wind / rain streaks underneath
        val streakT = 2.0f * scale
        drawThickLine(shapes, cx - 4.4f * scale, cy - 3.8f * scale, cx - 6.8f * scale, cy - 8.6f * scale, streakT)
        drawThickLine(shapes, cx + 0.8f * scale, cy - 3.8f * scale, cx - 1.6f * scale, cy - 8.6f * scale, streakT)
        drawThickLine(shapes, cx + 6.0f * scale, cy - 3.8f * scale, cx + 3.6f * scale, cy - 8.6f * scale, streakT)
    }

    /**
     * Coin medallion icon (Match Setup MKT toggle).
     */
    fun drawMarketCoinIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        shapes.circle(cx, cy, 9.6f * scale, 22)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 7.2f * scale, 20)
        shapes.color = color
        shapes.circle(cx, cy, 5.6f * scale, 18)
        // Central currency emblem cutout (vertical bar + diamond)
        shapes.color = bgCutout
        shapes.rect(cx - 1.1f * scale, cy - 4.2f * scale, 2.2f * scale, 8.4f * scale)
        val d = 2.6f * scale
        shapes.triangle(cx, cy + d, cx + d, cy, cx, cy - d)
        shapes.triangle(cx, cy + d, cx - d, cy, cx, cy - d)
    }

    /**
     * Lightning bolt quick-equip icon for Armory Shop AUTO-EQUIP button.
     */
    fun drawAutoEquipBoltIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        // Upper bolt half
        shapes.triangle(
            cx + 2.6f * scale, cy + 10.6f * scale,
            cx - 6.8f * scale, cy - 0.8f * scale,
            cx + 1.2f * scale, cy - 0.8f * scale,
        )
        // Lower bolt half
        shapes.triangle(
            cx - 1.2f * scale, cy + 0.8f * scale,
            cx + 6.8f * scale, cy + 0.8f * scale,
            cx - 2.6f * scale, cy - 10.6f * scale,
        )
        // Accent spark pips
        shapes.circle(cx - 6.6f * scale, cy + 6.8f * scale, 1.5f * scale, 10)
        shapes.circle(cx + 6.8f * scale, cy - 6.4f * scale, 1.5f * scale, 10)
    }

    /**
     * Compact artillery warhead shell icon (Armory Artillery category tab).
     */
    fun drawShellIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        val fx = DIAG_45 * scale
        val fy = DIAG_45 * scale
        val px = -fy
        val py = fx

        shapes.color = color
        // Tail drive band
        drawQuad(
            shapes,
            cx + fx * -9.2f + px * -4.8f, cy + fy * -9.2f + py * -4.8f,
            cx + fx * -9.2f + px * +4.8f, cy + fy * -9.2f + py * +4.8f,
            cx + fx * -6.4f + px * +4.0f, cy + fy * -6.4f + py * +4.0f,
            cx + fx * -6.4f + px * -4.0f, cy + fy * -6.4f + py * -4.0f,
        )
        // Shell body
        drawQuad(
            shapes,
            cx + fx * -6.6f + px * -4.0f, cy + fy * -6.6f + py * -4.0f,
            cx + fx * -6.6f + px * +4.0f, cy + fy * -6.6f + py * +4.0f,
            cx + fx * +3.4f + px * +4.0f, cy + fy * +3.4f + py * +4.0f,
            cx + fx * +3.4f + px * -4.0f, cy + fy * +3.4f + py * -4.0f,
        )
        // Nose cone
        shapes.triangle(
            cx + fx * +3.2f + px * -4.0f, cy + fy * +3.2f + py * -4.0f,
            cx + fx * +3.2f + px * +4.0f, cy + fy * +3.2f + py * +4.0f,
            cx + fx * +10.2f, cy + fy * +10.2f,
        )
        // Collar band cutout
        shapes.color = bgCutout
        drawQuad(
            shapes,
            cx + fx * -0.4f + px * -4.3f, cy + fy * -0.4f + py * -4.3f,
            cx + fx * -0.4f + px * +4.3f, cy + fy * -0.4f + py * +4.3f,
            cx + fx * +1.3f + px * +4.3f, cy + fy * +1.3f + py * +4.3f,
            cx + fx * +1.3f + px * -4.3f, cy + fy * +1.3f + py * -4.3f,
        )
    }

    /**
     * 3-way diverging cluster / MIRV split icon (Armory Cluster/Roll category tab).
     */
    fun drawClusterIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val topY = cy + 7.6f * scale
        val stemT = 2.1f * scale
        // Split apex node
        shapes.circle(cx, topY, 2.3f * scale, 10)
        // Three diverging sub-munition stems
        drawThickLine(shapes, cx, topY, cx - 7.4f * scale, cy - 3.6f * scale, stemT)
        drawThickLine(shapes, cx, topY, cx, cy - 4.8f * scale, stemT)
        drawThickLine(shapes, cx, topY, cx + 7.4f * scale, cy - 3.6f * scale, stemT)
        // Three cluster bomblet heads
        shapes.circle(cx - 7.4f * scale, cy - 4.8f * scale, 3.2f * scale, 12)
        shapes.circle(cx, cy - 6.4f * scale, 3.4f * scale, 12)
        shapes.circle(cx + 7.4f * scale, cy - 4.8f * scale, 3.2f * scale, 12)
    }

    /**
     * Stylized flame / energy icon (Armory Energy/Recon category tab).
     */
    fun drawFlameIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        // Outer rounded flame base + sculpted flame tip
        shapes.circle(cx, cy - 3.2f * scale, 6.4f * scale, 16)
        shapes.triangle(
            cx - 6.3f * scale, cy - 2.4f * scale,
            cx + 6.3f * scale, cy - 2.4f * scale,
            cx + 0.6f * scale, cy + 9.6f * scale,
        )
        shapes.triangle(
            cx - 5.6f * scale, cy - 0.6f * scale,
            cx - 1.0f * scale, cy + 1.0f * scale,
            cx - 4.2f * scale, cy + 6.2f * scale,
        )
        // Inner flame core cutout
        shapes.color = bgCutout
        shapes.circle(cx, cy - 4.4f * scale, 3.1f * scale, 12)
        shapes.triangle(
            cx - 3.0f * scale, cy - 4.0f * scale,
            cx + 3.0f * scale, cy - 4.0f * scale,
            cx, cy + 2.6f * scale,
        )
    }

    /**
     * Armored heraldic shield icon (Armory Defense/Gear category tab).
     */
    fun drawShieldIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        // Upper shield plate
        drawQuad(
            shapes,
            cx - 8.2f * scale, cy + 8.0f * scale,
            cx + 8.2f * scale, cy + 8.0f * scale,
            cx + 7.6f * scale, cy - 1.2f * scale,
            cx - 7.6f * scale, cy - 1.2f * scale,
        )
        // Tapered lower shield point
        shapes.triangle(
            cx - 7.6f * scale, cy - 1.0f * scale,
            cx + 7.6f * scale, cy - 1.0f * scale,
            cx, cy - 9.6f * scale,
        )
        // Inner armored cutout + center crest
        shapes.color = bgCutout
        drawQuad(
            shapes,
            cx - 5.2f * scale, cy + 5.2f * scale,
            cx + 5.2f * scale, cy + 5.2f * scale,
            cx + 4.7f * scale, cy - 0.8f * scale,
            cx - 4.7f * scale, cy - 0.8f * scale,
        )
        shapes.triangle(
            cx - 4.7f * scale, cy - 0.6f * scale,
            cx + 4.7f * scale, cy - 0.6f * scale,
            cx, cy - 6.0f * scale,
        )
        shapes.color = color
        shapes.rect(cx - 1.3f * scale, cy - 4.0f * scale, 2.6f * scale, 8.2f * scale)
        shapes.rect(cx - 3.8f * scale, cy + 0.4f * scale, 7.6f * scale, 2.4f * scale)
    }

    /**
     * Pill toggle switch (replaces ON/OFF text labels on boolean setting rows).
     */
    fun drawToggleSwitch(
        shapes: ShapeRenderer,
        rightX: Float,
        cy: Float,
        enabled: Boolean,
        activeColor: Color = GameUiPalette.ACCENT_PRIMARY,
    ) {
        val w = 48f
        val h = 26f
        val x = rightX - w
        val y = cy - h * 0.5f
        val trackColor = if (enabled) activeColor else GameUiPalette.BORDER_SUBTLE
        GameUiPrimitives.drawRoundedRectFilled(shapes, x, y, w, h, h * 0.5f, trackColor)

        val thumbR = 9.5f
        val thumbCx = if (enabled) x + w - h * 0.5f else x + h * 0.5f
        shapes.color = if (enabled) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_PRIMARY
        shapes.circle(thumbCx, cy, thumbR, 18)
    }

    private fun drawArcStroke(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        rIn: Float,
        rOut: Float,
        startDeg: Float,
        endDeg: Float,
        segments: Int,
    ) {
        val step = (endDeg - startDeg) / segments
        var prevRad = startDeg * DEG_TO_RAD
        var prevCos = cos(prevRad)
        var prevSin = sin(prevRad)
        for (i in 1..segments) {
            val nextRad = (startDeg + step * i) * DEG_TO_RAD
            val nextCos = cos(nextRad)
            val nextSin = sin(nextRad)
            drawQuad(
                shapes,
                cx + prevCos * rIn, cy + prevSin * rIn,
                cx + prevCos * rOut, cy + prevSin * rOut,
                cx + nextCos * rOut, cy + nextSin * rOut,
                cx + nextCos * rIn, cy + nextSin * rIn,
            )
            prevCos = nextCos
            prevSin = nextSin
        }
    }

    private fun drawClockwiseArrowhead(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        rMid: Float,
        angleDeg: Float,
        tipLen: Float,
        backLen: Float,
        barbHalfW: Float,
    ) {
        val rad = angleDeg * DEG_TO_RAD
        val ux = cos(rad)
        val uy = sin(rad)
        val tx = uy
        val ty = -ux
        val ax = cx + ux * rMid
        val ay = cy + uy * rMid
        shapes.triangle(
            ax + tx * tipLen, ay + ty * tipLen,
            ax - tx * backLen + ux * barbHalfW, ay - ty * backLen + uy * barbHalfW,
            ax - tx * backLen - ux * barbHalfW, ay - ty * backLen - uy * barbHalfW,
        )
    }

    private fun drawThickLine(shapes: ShapeRenderer, x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-4f) return
        val nx = -dy / len * (thickness * 0.5f)
        val ny = dx / len * (thickness * 0.5f)
        drawQuad(
            shapes,
            x1 - nx, y1 - ny,
            x1 + nx, y1 + ny,
            x2 + nx, y2 + ny,
            x2 - nx, y2 - ny,
        )
    }

    private fun drawQuad(
        shapes: ShapeRenderer,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        x4: Float, y4: Float,
    ) {
        shapes.triangle(x1, y1, x2, y2, x3, y3)
        shapes.triangle(x1, y1, x3, y3, x4, y4)
    }
}
