package com.happypuppy.cratercommand.sim

import kotlin.math.abs
import kotlin.math.max

/**
 * Pure-Kotlin battlefield camera controller (zero libGDX / Android imports so `:core:test`
 * verifies zoom-out, sky pan-up, smart framing, and projectile tracking deterministically).
 *
 * Allocation-free in all per-frame update paths.
 */
class BattlefieldCameraState {
    var cameraZoom: Float = 1.0f
    var cameraX: Float = TerrainField.WORLD_W * 0.5f
    var cameraY: Float = TerrainField.WORLD_H * 0.45f
    var swipeMode: ArenaSwipeMode = ArenaSwipeMode.AIM_GUN
    var manualCameraView: Boolean = false

    private var lastDefaultCenterY: Float = TerrainField.WORLD_H * 0.45f

    fun isZoomedIn(viewW: Float, viewH: Float): Boolean {
        val fitZoom = computeFitZoom(viewW, viewH)
        return cameraZoom < fitZoom * ArenaSwipeLogic.ZOOMED_IN_THRESHOLD_RATIO
    }

    fun isZoomedOut(viewW: Float, viewH: Float): Boolean {
        val fitZoom = computeFitZoom(viewW, viewH)
        return cameraZoom > fitZoom * ArenaSwipeLogic.ZOOMED_OUT_THRESHOLD_RATIO
    }

    fun canZoomOut(viewW: Float, viewH: Float): Boolean =
        cameraZoom < computeMaxZoom(viewW, viewH) - 0.01f

    fun canZoomIn(viewW: Float, viewH: Float): Boolean =
        cameraZoom > computeMinZoom(viewW, viewH) + 0.01f

    fun isPannedFromDefault(viewW: Float, viewH: Float, lowestAliveTankY: Float = NO_TANK_Y): Boolean {
        val fitZoom = computeFitZoom(viewW, viewH)
        val defaultY = if (!lowestAliveTankY.isNaN()) {
            computeSmartDefaultCenterY(viewH, fitZoom, lowestAliveTankY)
        } else {
            lastDefaultCenterY
        }
        return abs(cameraX - TerrainField.WORLD_W * 0.5f) > PAN_DEADZONE_WORLD ||
            abs(cameraY - defaultY) > PAN_DEADZONE_WORLD
    }

    fun isCameraModified(viewW: Float, viewH: Float, lowestAliveTankY: Float = NO_TANK_Y): Boolean =
        isZoomedIn(viewW, viewH) ||
            isZoomedOut(viewW, viewH) ||
            isPannedFromDefault(viewW, viewH, lowestAliveTankY)

    fun zoomDisplayRatio(viewW: Float, viewH: Float): Float =
        computeZoomDisplayRatio(viewW, viewH, cameraZoom)

    fun resetCamera(viewW: Float, viewH: Float, lowestAliveTankY: Float = NO_TANK_Y) {
        swipeMode = ArenaSwipeMode.AIM_GUN
        manualCameraView = false
        cameraZoom = computeFitZoom(viewW, viewH)
        cameraX = TerrainField.WORLD_W * 0.5f
        val defaultY = computeSmartDefaultCenterY(viewH, cameraZoom, lowestAliveTankY)
        lastDefaultCenterY = defaultY
        cameraY = defaultY
        clampToWorld(viewW, viewH)
    }

    fun onShotFired(viewW: Float, viewH: Float) {
        swipeMode = ArenaSwipeMode.AIM_GUN
        // Preserve an explicit zoomed-out sky overview so the player can watch the whole arc;
        // otherwise release manual lock so auto-follow smoothly tracks the fired shell.
        if (!isZoomedOut(viewW, viewH)) {
            manualCameraView = false
        }
    }

    fun onTurnChanged(viewW: Float, viewH: Float, lowestAliveTankY: Float = NO_TANK_Y) {
        swipeMode = ArenaSwipeMode.AIM_GUN
        manualCameraView = isCameraModified(viewW, viewH, lowestAliveTankY)
    }

    fun toggleSwipeMode(
        activeTankX: Float?,
        activeTankY: Float?,
        viewW: Float,
        viewH: Float,
        lowestAliveTankY: Float = NO_TANK_Y,
    ) {
        if (swipeMode == ArenaSwipeMode.AIM_GUN) {
            swipeMode = ArenaSwipeMode.PAN_MAP
            manualCameraView = true
            // Preserve current zoom so tapping MAP immediately lets the player pan straight up
            // into the upper sky or tap zoom out without forcing an unwanted zoom-in.
            clampToWorld(viewW, viewH)
        } else {
            swipeMode = ArenaSwipeMode.AIM_GUN
            if (activeTankX != null && activeTankY != null) {
                val halfVisW = viewW * cameraZoom * 0.5f
                val halfVisH = viewH * cameraZoom * 0.5f
                val visibleBottom = cameraY - halfVisH + (BOTTOM_RAIL_WORLD_H + 10f) * cameraZoom
                val visibleTop = cameraY + halfVisH - (TOP_HUD_WORLD_H + 10f) * cameraZoom
                val tankHorizVisible = abs(activeTankX - cameraX) <= halfVisW * 0.94f
                val tankVertVisible = (activeTankY + 14f) in visibleBottom..visibleTop
                if (!tankHorizVisible || !tankVertVisible) {
                    if (isZoomedOut(viewW, viewH)) {
                        // Keep the player's zoomed-out sky view and only shift vertically to reveal the active tank
                        val maxCamYForTankAboveRail = activeTankY + halfVisH - (BOTTOM_RAIL_WORLD_H + 24f) * cameraZoom
                        val minCamYForTankBelowHud = activeTankY + 14f - halfVisH + (TOP_HUD_WORLD_H + 24f) * cameraZoom
                        if (cameraY > maxCamYForTankAboveRail) {
                            cameraY = maxCamYForTankAboveRail
                        } else if (cameraY < minCamYForTankBelowHud) {
                            cameraY = minCamYForTankBelowHud
                        }
                        clampToWorld(viewW, viewH)
                    } else {
                        resetCamera(viewW, viewH, lowestAliveTankY)
                        return
                    }
                }
            }
            manualCameraView = isCameraModified(viewW, viewH, lowestAliveTankY)
        }
    }

    fun adjustCamera(
        deltaZoom: Float,
        deltaWorldX: Float,
        deltaWorldY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val prevMinCamY = computeMinCamY(viewH, cameraZoom)
        val wasSittingOnMinCamY = cameraY <= prevMinCamY + 1.5f
        val minZoom = computeMinZoom(viewW, viewH)
        val maxZoom = computeMaxZoom(viewW, viewH)
        if (deltaZoom != 0f) {
            cameraZoom = (cameraZoom * deltaZoom).coerceIn(minZoom, maxZoom)
        }
        cameraX += deltaWorldX
        cameraY += deltaWorldY
        if (deltaZoom in 0.001f..0.999f && deltaWorldY == 0f && wasSittingOnMinCamY) {
            // Avoid ratcheting cameraY upward when zooming out (which raises minCamY) and back in
            val newMinCamY = computeMinCamY(viewH, cameraZoom)
            val floorY = maxOf(newMinCamY, lastDefaultCenterY)
            if (cameraY > floorY) {
                cameraY = floorY
            }
        }
        clampToWorld(viewW, viewH)
        manualCameraView = isCameraModified(viewW, viewH) || swipeMode == ArenaSwipeMode.PAN_MAP
    }

    fun zoomStep(zoomOut: Boolean, viewW: Float, viewH: Float) {
        val factor = if (zoomOut) ZOOM_STEP_OUT_FACTOR else ZOOM_STEP_IN_FACTOR
        adjustCamera(
            deltaZoom = factor,
            deltaWorldX = 0f,
            deltaWorldY = 0f,
            viewW = viewW,
            viewH = viewH,
        )
    }

    fun clampToWorld(viewW: Float, viewH: Float) {
        val halfVisW = viewW * cameraZoom * 0.5f
        val minCamX = halfVisW.coerceAtMost(TerrainField.WORLD_W * 0.5f)
        val maxCamX = (TerrainField.WORLD_W - halfVisW).coerceAtLeast(TerrainField.WORLD_W * 0.5f)
        val minCamY = computeMinCamY(viewH, cameraZoom)
        val maxCamY = computeMaxCamY(viewH, cameraZoom)
        cameraX = cameraX.coerceIn(minCamX, maxCamX)
        cameraY = cameraY.coerceIn(minCamY, maxCamY)
    }

    /**
     * Gentle auto-follow when not in manual camera view. Tracks high-altitude projectiles up
     * into the upper sky instead of capping below the ceiling, and frames elevated terrain cleanly.
     */
    fun stepAutoFollow(
        dt: Float,
        viewW: Float,
        viewH: Float,
        reducedMotion: Boolean,
        hasProjectile: Boolean,
        projX: Float,
        projY: Float,
        hasActiveTank: Boolean,
        activeTankX: Float,
        activeTankY: Float,
        lowestAliveTankY: Float,
    ) {
        val fitZoom = computeFitZoom(viewW, viewH)
        val smartDefaultY = computeSmartDefaultCenterY(viewH, fitZoom, lowestAliveTankY)
        lastDefaultCenterY = smartDefaultY

        if (manualCameraView || swipeMode != ArenaSwipeMode.AIM_GUN) return

        val targetZoom: Float
        val targetX: Float
        val targetY: Float
        if (hasProjectile) {
            targetZoom = computeAutoFollowZoom(fitZoom)
            val halfVisW = viewW * targetZoom * 0.5f
            val minCamX = halfVisW.coerceAtMost(TerrainField.WORLD_W * 0.5f)
            val maxCamX = (TerrainField.WORLD_W - halfVisW).coerceAtLeast(TerrainField.WORLD_W * 0.5f)
            val minCamY = computeMinCamY(viewH, targetZoom)
            val maxCamY = computeMaxCamY(viewH, targetZoom)
            targetX = projX.coerceIn(minCamX, maxCamX)
            targetY = projY.coerceIn(minCamY, maxCamY)
        } else if (hasActiveTank && cameraZoom < fitZoom * 0.9f) {
            targetZoom = cameraZoom
            val halfVisW = viewW * targetZoom * 0.5f
            val minCamX = halfVisW.coerceAtMost(TerrainField.WORLD_W * 0.5f)
            val maxCamX = (TerrainField.WORLD_W - halfVisW).coerceAtLeast(TerrainField.WORLD_W * 0.5f)
            val minCamY = computeMinCamY(viewH, targetZoom)
            val maxCamY = computeMaxCamY(viewH, targetZoom)
            targetX = activeTankX.coerceIn(minCamX, maxCamX)
            targetY = (activeTankY + 80f).coerceIn(minCamY, maxCamY)
        } else {
            targetX = TerrainField.WORLD_W * 0.5f
            targetY = smartDefaultY
            targetZoom = fitZoom
        }

        val lerpRate = if (reducedMotion) 0.25f else (dt * 4.5f).coerceIn(0f, 0.35f)
        cameraX += (targetX - cameraX) * lerpRate
        cameraY += (targetY - cameraY) * lerpRate
        cameraZoom += (targetZoom - cameraZoom) * lerpRate
    }

    companion object {
        const val NO_TANK_Y = Float.NaN
        const val MIN_ZOOM = 0.45f
        const val SKY_PAN_HEADROOM_WORLD = 420f
        const val BOTTOM_RAIL_WORLD_H = 72f
        const val TOP_HUD_WORLD_H = 68f
        const val ZOOM_STEP_OUT_FACTOR = 1.24f
        const val ZOOM_STEP_IN_FACTOR = 0.80f
        private const val PAN_DEADZONE_WORLD = 12f
        private const val MIN_GROUND_BELOW_LOWEST_TANK = 120f
        private const val MAX_AUTO_GROUND_CROP = 120f

        fun computeFitZoom(viewW: Float, viewH: Float): Float {
            val zx = TerrainField.WORLD_W / viewW.coerceAtLeast(1f)
            val zy = TerrainField.WORLD_H / viewH.coerceAtLeast(1f)
            return zx.coerceIn(0.65f, max(zx, zy))
        }

        fun computeMinZoom(viewW: Float, viewH: Float): Float =
            minOf(MIN_ZOOM, computeFitZoom(viewW, viewH))

        /**
         * Maximum zoom-out factor: always allows zooming out far enough to see the full
         * vertical battlefield plus generous sky headroom unobstructed between top and bottom HUDs.
         */
        fun computeMaxZoom(viewW: Float, viewH: Float): Float {
            val fitZoom = computeFitZoom(viewW, viewH)
            val unobstructedH = (viewH - (BOTTOM_RAIL_WORLD_H + TOP_HUD_WORLD_H)).coerceAtLeast(240f)
            val skyOverviewZoom = (TerrainField.WORLD_H + 120f) / unobstructedH
            return maxOf(fitZoom * 1.65f, skyOverviewZoom)
        }

        fun computeAutoFollowZoom(fitZoom: Float): Float {
            val minZoom = minOf(0.75f, fitZoom)
            return (fitZoom * 0.94f).coerceIn(minZoom, fitZoom)
        }

        fun computeFitCenterY(viewH: Float, zoom: Float): Float {
            val visibleH = viewH * zoom
            return (visibleH * 0.38f).coerceIn(180f, TerrainField.WORLD_H * 0.5f)
        }

        /**
         * Lowest camera center Y allowed so bedrock bottom (y = 0) never lifts off the bottom rail
         * leaving empty void underneath when zoomed out, while still allowing crater inspection when zoomed in.
         */
        fun computeMinCamY(viewH: Float, zoom: Float): Float {
            val halfVisH = viewH * zoom * 0.5f
            val railAlignedY = halfVisH - BOTTOM_RAIL_WORLD_H * zoom
            return maxOf(railAlignedY, 110f)
        }

        /**
         * Highest camera center Y allowed so the player can scroll/pan freely up into the upper sky
         * (including OPEN_SKY / WRAP high trajectories above WORLD_H and clearing the top HUD bar).
         */
        fun computeMaxCamY(viewH: Float, zoom: Float): Float {
            val halfVisH = viewH * zoom * 0.5f
            val minCamY = computeMinCamY(viewH, zoom)
            val skyCeiling = TerrainField.WORLD_H + SKY_PAN_HEADROOM_WORLD
            return (skyCeiling - halfVisH).coerceAtLeast(minCamY)
        }

        /**
         * Smart default camera Y for fit view: lifts framing upward when all alive tanks sit on
         * elevated terrain (e.g., Canyon mesas) so tanks stay near the middle with ample sky above,
         * while staying low whenever any tank sits in a deep crater.
         */
        fun computeSmartDefaultCenterY(viewH: Float, zoom: Float, lowestAliveTankY: Float): Float {
            val baseY = computeFitCenterY(viewH, zoom).coerceAtLeast(computeMinCamY(viewH, zoom))
            if (lowestAliveTankY.isNaN()) return baseY
            val cropBudget = (lowestAliveTankY - MIN_GROUND_BELOW_LOWEST_TANK)
                .coerceIn(0f, MAX_AUTO_GROUND_CROP)
            if (cropBudget <= 0f) return baseY
            val halfVisH = viewH * zoom * 0.5f
            val desiredRailWorldY = cropBudget
            val liftedY = desiredRailWorldY + halfVisH - BOTTOM_RAIL_WORLD_H * zoom
            val maxSmartY = (TerrainField.WORLD_H - halfVisH + TOP_HUD_WORLD_H * zoom)
                .coerceIn(baseY, computeMaxCamY(viewH, zoom))
            return liftedY.coerceIn(baseY, maxSmartY)
        }

        fun computeZoomDisplayRatio(viewW: Float, viewH: Float, cameraZoom: Float): Float {
            val fitZoom = computeFitZoom(viewW, viewH)
            return (fitZoom / cameraZoom.coerceAtLeast(0.1f)).coerceIn(0.4f, 3.5f)
        }
    }
}
