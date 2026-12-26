package com.happypuppy.cratercommand.sim

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Explicit 1-finger battlefield swipe mode.
 * - [AIM_GUN]: 1-finger swipe aims the active tank's turret (at full view anywhere in the sky;
 *   when zoomed in, inside the visible glowing Aim Ring / Handle while outside pans the map).
 * - [PAN_MAP]: 1-finger swipe anywhere moves the camera without risking accidental aim changes.
 */
enum class ArenaSwipeMode {
    AIM_GUN,
    PAN_MAP,
}

/**
 * Resolved intent for the currently active touch gesture in the battlefield arena.
 */
enum class ActiveSwipeIntent {
    NONE,
    AIM_GUN,
    PAN_MAP,
    PINCH_ZOOM,
}

/**
 * Pure-Kotlin geometry and gesture-routing logic for distinguishing map panning from gun aiming.
 * Zero libGDX or Android imports so unit tests verify every spatial and mode rule on the JVM.
 */
object ArenaSwipeLogic {
    const val AIM_RING_RADIUS_WORLD = 92f
    const val AIM_HANDLE_HIT_RADIUS_WORLD = 52f
    const val AIM_HANDLE_MIN_DIST = 52f
    const val AIM_HANDLE_MAX_DIST = 180f
    const val MIN_DRAG_POWER = 8
    const val ZOOMED_IN_THRESHOLD_RATIO = 0.94f
    const val ZOOMED_OUT_THRESHOLD_RATIO = 1.04f
    const val MAP_MODE_INSPECT_ZOOM_RATIO = 0.72f
    const val AIM_COMMIT_DEADZONE_UI = 6f

    /**
     * Maps power (0..[TankState.MAX_POWER]) proportionally onto the handle travel range
     * so every power increment visibly extends the aim reticle up to max power.
     */
    fun aimHandleDistance(power: Int): Float {
        val ratio = (power.toFloat() / TankState.MAX_POWER.toFloat()).coerceIn(0f, 1f)
        return AIM_HANDLE_MIN_DIST + ratio * (AIM_HANDLE_MAX_DIST - AIM_HANDLE_MIN_DIST)
    }

    /**
     * World position of the visible draggable Aim Reticle Handle along the tank's aim vector.
     */
    fun aimHandleWorldPos(
        tankX: Float,
        tankY: Float,
        angleDeg: Int,
        power: Int,
    ): Pair<Float, Float> {
        val rad = angleDeg.toFloat() * (PI.toFloat() / 180f)
        val dist = aimHandleDistance(power)
        val pivotY = tankY + 14f
        val hx = (tankX + cos(rad) * dist).coerceIn(16f, TerrainField.WORLD_W - 16f)
        val hy = (pivotY + sin(rad) * dist).coerceIn(16f, TerrainField.WORLD_H - 16f)
        return hx to hy
    }

    /**
     * Returns true when a world touch lands inside the visible Aim Ring around the active tank
     * or on the Aim Reticle Handle at the end of its sightline.
     */
    fun isWithinAimZone(
        worldX: Float,
        worldY: Float,
        tankX: Float,
        tankY: Float,
        angleDeg: Int,
        power: Int,
    ): Boolean {
        val pivotY = tankY + 14f
        val distTank = hypot(worldX - tankX, worldY - pivotY)
        if (distTank <= AIM_RING_RADIUS_WORLD) return true
        val (hx, hy) = aimHandleWorldPos(tankX, tankY, angleDeg, power)
        val distHandle = hypot(worldX - hx, worldY - hy)
        return distHandle <= AIM_HANDLE_HIT_RADIUS_WORLD
    }

    /**
     * Resolves whether a new 1-finger battlefield touch should aim the gun or pan the map.
     */
    fun resolveSingleFingerIntent(
        swipeMode: ArenaSwipeMode,
        humanCanAim: Boolean,
        isZoomedIn: Boolean,
        worldX: Float,
        worldY: Float,
        tankX: Float,
        tankY: Float,
        angleDeg: Int,
        power: Int,
    ): ActiveSwipeIntent {
        if (!humanCanAim) return ActiveSwipeIntent.PAN_MAP
        if (swipeMode == ArenaSwipeMode.PAN_MAP) return ActiveSwipeIntent.PAN_MAP
        if (!isZoomedIn) return ActiveSwipeIntent.AIM_GUN
        return if (isWithinAimZone(worldX, worldY, tankX, tankY, angleDeg, power)) {
            ActiveSwipeIntent.AIM_GUN
        } else {
            ActiveSwipeIntent.PAN_MAP
        }
    }

    /**
     * Converts a battlefield world drag point into clamped turret (angleDeg, power) using an
     * exact 1:1 inverse of [aimHandleDistance] so grabbing the visible Aim Reticle Handle never
     * jumps power and full 0..100 power stays reachable even when zoomed in.
     */
    fun computeSkyVectorAim(
        worldX: Float,
        worldY: Float,
        tankX: Float,
        tankY: Float,
        maxAllowedPower: Int,
    ): Pair<Int, Int> {
        val dx = worldX - tankX
        val dy = (worldY - (tankY + 14f)).coerceAtLeast(8f)
        val deg = (atan2(dy, dx) * (180f / PI.toFloat())).roundToInt().coerceIn(5, 175)
        val dist = hypot(dx, dy)
        val ratio = ((dist - AIM_HANDLE_MIN_DIST) / (AIM_HANDLE_MAX_DIST - AIM_HANDLE_MIN_DIST)).coerceIn(0f, 1f)
        val rawPower = (ratio * TankState.MAX_POWER.toFloat()).roundToInt()
        val pwr = rawPower.coerceIn(MIN_DRAG_POWER, maxAllowedPower.coerceAtLeast(MIN_DRAG_POWER))
        return deg to pwr
    }

    /**
     * Maps a horizontal UI touch X inside the bottom-rail power slider track [trackLeftX..trackRightX]
     * into a clamped power value in [TankState.MIN_POWER..maxAllowedPower].
     */
    fun computeSliderPower(
        touchUiX: Float,
        trackLeftX: Float,
        trackRightX: Float,
        maxAllowedPower: Int,
    ): Int {
        val span = (trackRightX - trackLeftX).coerceAtLeast(1f)
        val ratio = ((touchUiX - trackLeftX) / span).coerceIn(0f, 1f)
        val raw = (ratio * TankState.MAX_POWER.toFloat()).roundToInt()
        val cap = maxAllowedPower.coerceIn(TankState.MIN_POWER, TankState.MAX_POWER)
        return raw.coerceIn(TankState.MIN_POWER, cap)
    }
}
