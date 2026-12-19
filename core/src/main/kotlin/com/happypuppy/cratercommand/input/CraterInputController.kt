package com.happypuppy.cratercommand.input

import com.happypuppy.cratercommand.render.BattlefieldRenderer
import com.happypuppy.cratercommand.sim.CraterEngine
import com.happypuppy.cratercommand.sim.GamePhase
import com.happypuppy.cratercommand.sim.GearId
import com.happypuppy.cratercommand.ui.HitRect
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Multi-touch isolated controller for Crater Command:
 * - Arena sky 1-finger drag aims turret without firing on release
 * - Arena 2-finger pinch/pan zooms (0.45x..1.45x) and pans across 1280x720 world
 * - Optional CAM mode lets 1 finger pan/inspect craters safely
 * - Bottom command rail (>= 48 u buttons, >= 8 u gaps) with explicit FIRE gate
 */
class CraterInputController(
    private val engine: CraterEngine,
    private val battlefieldRenderer: BattlefieldRenderer,
    private val onTapAudio: () -> Unit,
    private val onAimDetent: () -> Unit,
    private val onTreadMove: () -> Unit,
    private val onOpenWeaponDrawer: () -> Unit,
) {
    val ammoRect = HitRect()
    val guideRect = HitRect()
    val fuseRect = HitRect()

    val angMinus5Rect = HitRect()
    val angMinus1Rect = HitRect()
    val angPlus1Rect = HitRect()
    val angPlus5Rect = HitRect()

    val pwrMinus25Rect = HitRect()
    val pwrMinus5Rect = HitRect()
    val pwrPlus5Rect = HitRect()
    val pwrPlus25Rect = HitRect()

    val driveLeftRect = HitRect()
    val driveRightRect = HitRect()
    val fireRect = HitRect()

    var inputEnabled: Boolean = false
    var weaponDrawerOpen: Boolean = false

    private var railTopY: Float = 84f
    private var hudBottomY: Float = 488f
    private var viewW: Float = 960f
    private var viewH: Float = 540f

    private var pointerA: Int = -1
    private var pointerB: Int = -1
    private var ax: Float = 0f
    private var ay: Float = 0f
    private var bx: Float = 0f
    private var by: Float = 0f
    private var lastPinchDist: Float = 0f
    private var draggingSkyAim: Boolean = false
    private var draggingCamera: Boolean = false
    private var firePointer: Int = -1
    private var lastDetentAngle: Int = -1

    fun updateLayout(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ) {
        viewW = worldW
        viewH = worldH
        val baseY = safeBottom + 8f
        railTopY = baseY + 68f
        hudBottomY = worldH - safeTop - 52f

        val margin = 12f
        val leftX = safeLeft + margin
        val rightX = worldW - safeRight - margin
        val usableW = (rightX - leftX).coerceAtLeast(480f)
        val btnH = 52f

        val tank = engine.activeTank()
        val hasGear = (tank?.gearOf(GearId.HEAT_GUIDANCE) ?: 0) > 0 ||
            (tank?.gearOf(GearId.CONTACT_TRIGGER) ?: 0) > 0
        val hasFuel = (tank?.gearOf(GearId.DRIVE_FUEL) ?: 0) > 0

        val normalRequired = 128f +
            (if (hasGear) 8f + 50f + 6f + 50f + 10f else 14f) +
            (48f * 4 + 6f * 4 + 68f) * 2 + 14f +
            (if (hasFuel) 48f * 2 + 6f + 10f else 10f) +
            100f
        val compact = usableW < normalRequired

        val ammoW = if (compact) 106f else 128f
        val fireW = if (compact) 86f else 100f
        val gearW = if (compact) 48f else 50f
        val stepW = 48f
        val readoutW = if (compact) 54f else 68f
        val gap = if (compact) 3f else 6f
        val sectionGap = if (compact) 6f else 10f
        val deckGap = if (compact) 8f else 14f

        // Left: Ammo drawer pill
        ammoRect.set(leftX, baseY, ammoW, btnH)

        // Fire CTA on far right
        fireRect.set(rightX - fireW, baseY, fireW, btnH + 2f)

        // Drive buttons left of Fire when Fuel > 0
        val driveRightX = fireRect.x - sectionGap
        driveRightRect.set(driveRightX - stepW, baseY, stepW, btnH)
        driveLeftRect.set(driveRightRect.x - gap - stepW, baseY, stepW, btnH)

        // Optional Guidance/Fuse badges next to Ammo
        guideRect.set(ammoRect.x + ammoRect.w + sectionGap, baseY, gearW, btnH)
        fuseRect.set(guideRect.x + guideRect.w + gap, baseY, gearW, btnH)

        // Center Angle & Power stepper decks
        val centerLeft = if (hasGear) {
            fuseRect.x + fuseRect.w + sectionGap
        } else {
            ammoRect.x + ammoRect.w + deckGap
        }
        val centerRight = if (hasFuel) driveLeftRect.x - sectionGap else fireRect.x - sectionGap
        val deckW = stepW * 4 + gap * 4 + readoutW
        val totalDecksW = deckW * 2 + deckGap
        val decksStart = (centerLeft + (centerRight - centerLeft - totalDecksW) * 0.5f)
            .coerceAtLeast(centerLeft)

        // Angle deck on left
        angMinus5Rect.set(decksStart, baseY, stepW, btnH)
        angMinus1Rect.set(angMinus5Rect.x + stepW + gap, baseY, stepW, btnH)
        val angReadoutEnd = angMinus1Rect.x + stepW + readoutW
        angPlus1Rect.set(angReadoutEnd, baseY, stepW, btnH)
        angPlus5Rect.set(angPlus1Rect.x + stepW + gap, baseY, stepW, btnH)

        // Power deck on right
        val pwrStart = angPlus5Rect.x + stepW + deckGap
        pwrMinus25Rect.set(pwrStart, baseY, stepW, btnH)
        pwrMinus5Rect.set(pwrMinus25Rect.x + stepW + gap, baseY, stepW, btnH)
        val pwrReadoutEnd = pwrMinus5Rect.x + stepW + readoutW
        pwrPlus5Rect.set(pwrReadoutEnd, baseY, stepW, btnH)
        pwrPlus25Rect.set(pwrPlus5Rect.x + stepW + gap, baseY, stepW, btnH)
    }

    fun reset() {
        pointerA = -1
        pointerB = -1
        draggingSkyAim = false
        draggingCamera = false
        firePointer = -1
        lastPinchDist = 0f
    }

    fun onTouchDown(pointer: Int, uiX: Float, uiY: Float, battleWorldX: Float, battleWorldY: Float): Boolean {
        if (!inputEnabled || engine.phase != GamePhase.PLAYING) return false
        val tank = engine.activeTank()
        val humanActive = tank != null && tank.isHuman && tank.alive && engine.projectiles.isEmpty()

        // Bottom command rail hit-tests
        if (uiY <= railTopY) {
            if (!humanActive) return true
            when {
                ammoRect.contains(uiX, uiY) -> {
                    onTapAudio()
                    weaponDrawerOpen = !weaponDrawerOpen
                    return true
                }
                fireRect.contains(uiX, uiY) -> {
                    firePointer = pointer
                    return true
                }
                angMinus5Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(+5, 0); onAimDetent(); return true
                }
                angMinus1Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(+1, 0); onAimDetent(); return true
                }
                angPlus1Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(-1, 0); onAimDetent(); return true
                }
                angPlus5Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(-5, 0); onAimDetent(); return true
                }
                pwrMinus25Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(0, -25); onAimDetent(); return true
                }
                pwrMinus5Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(0, -5); onAimDetent(); return true
                }
                pwrPlus5Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(0, +5); onAimDetent(); return true
                }
                pwrPlus25Rect.contains(uiX, uiY) -> {
                    engine.adjustActiveAim(0, +25); onAimDetent(); return true
                }
                tank.gearOf(GearId.DRIVE_FUEL) > 0 && driveLeftRect.contains(uiX, uiY) -> {
                    if (engine.driveActiveTank(-1)) onTreadMove()
                    return true
                }
                tank.gearOf(GearId.DRIVE_FUEL) > 0 && driveRightRect.contains(uiX, uiY) -> {
                    if (engine.driveActiveTank(+1)) onTreadMove()
                    return true
                }
                tank.gearOf(GearId.HEAT_GUIDANCE) > 0 && guideRect.contains(uiX, uiY) -> {
                    engine.toggleActiveGuidance(); onTapAudio(); return true
                }
                tank.gearOf(GearId.CONTACT_TRIGGER) > 0 && fuseRect.contains(uiX, uiY) -> {
                    engine.toggleActiveContactFuse(); onTapAudio(); return true
                }
            }
            return true
        }

        // Arena sky / camera gestures
        if (uiY in railTopY..hudBottomY) {
            if (weaponDrawerOpen) {
                weaponDrawerOpen = false
                return true
            }
            if (pointerA == -1) {
                pointerA = pointer
                ax = uiX
                ay = uiY
                if (battlefieldRenderer.manualCameraMode || !humanActive) {
                    draggingCamera = true
                    draggingSkyAim = false
                } else {
                    draggingSkyAim = true
                    draggingCamera = false
                    applySkyVectorAim(battleWorldX, battleWorldY)
                }
            } else if (pointerB == -1 && pointer != pointerA) {
                // Second finger down -> switch cleanly to 2-finger pinch-zoom & pan
                pointerB = pointer
                bx = uiX
                by = uiY
                draggingSkyAim = false
                draggingCamera = true
                lastPinchDist = hypot(ax - bx, ay - by).coerceAtLeast(10f)
            }
            return true
        }
        return false
    }

    fun onTouchDragged(pointer: Int, uiX: Float, uiY: Float, battleWorldX: Float, battleWorldY: Float): Boolean {
        if (!inputEnabled || engine.phase != GamePhase.PLAYING) return false
        if (pointer == firePointer) return true

        if (pointerA != -1 && pointerB != -1) {
            val prevMidX = (ax + bx) * 0.5f
            val prevMidY = (ay + by) * 0.5f
            if (pointer == pointerA) {
                ax = uiX; ay = uiY
            } else if (pointer == pointerB) {
                bx = uiX; by = uiY
            }
            val newMidX = (ax + bx) * 0.5f
            val newMidY = (ay + by) * 0.5f
            val newDist = hypot(ax - bx, ay - by).coerceAtLeast(10f)
            val zoomFactor = if (lastPinchDist > 10f) (lastPinchDist / newDist).coerceIn(0.85f, 1.18f) else 1f
            lastPinchDist = newDist
            battlefieldRenderer.manualCameraMode = true
            battlefieldRenderer.adjustCamera(
                deltaZoom = zoomFactor,
                deltaWorldX = -(newMidX - prevMidX) * battlefieldRenderer.cameraZoom,
                deltaWorldY = -(newMidY - prevMidY) * battlefieldRenderer.cameraZoom,
                viewW = viewW,
                viewH = viewH,
            )
            return true
        }

        if (pointer == pointerA) {
            val dx = uiX - ax
            val dy = uiY - ay
            ax = uiX
            ay = uiY
            if (draggingCamera || battlefieldRenderer.manualCameraMode) {
                battlefieldRenderer.adjustCamera(
                    deltaZoom = 0f,
                    deltaWorldX = -dx * battlefieldRenderer.cameraZoom,
                    deltaWorldY = -dy * battlefieldRenderer.cameraZoom,
                    viewW = viewW,
                    viewH = viewH,
                )
            } else if (draggingSkyAim) {
                applySkyVectorAim(battleWorldX, battleWorldY)
            }
            return true
        }
        return false
    }

    fun onTouchUp(pointer: Int, uiX: Float, uiY: Float): Boolean {
        if (pointer == firePointer) {
            firePointer = -1
            if (inputEnabled && engine.phase == GamePhase.PLAYING && fireRect.contains(uiX, uiY)) {
                weaponDrawerOpen = false
                engine.fireCurrentTank()
            }
            return true
        }
        if (pointer == pointerA) {
            pointerA = pointerB
            ax = bx
            ay = by
            pointerB = -1
            draggingSkyAim = false
            draggingCamera = false
            return true
        }
        if (pointer == pointerB) {
            pointerB = -1
            draggingCamera = false
            return true
        }
        return false
    }

    private fun applySkyVectorAim(worldX: Float, worldY: Float) {
        val tank = engine.activeTank() ?: return
        if (!tank.isHuman || !tank.alive) return
        val dx = worldX - tank.x
        val dy = (worldY - (tank.y + 12f)).coerceAtLeast(8f)
        val deg = (atan2(dy, dx) * (180f / PI.toFloat())).roundToInt().coerceIn(5, 175)
        val dist = hypot(dx, dy)
        val pwr = (dist * 1.95f).roundToInt().coerceIn(80, tank.maxAllowedPower)
        engine.setActiveAim(deg, pwr)
        if (kotlin.math.abs(deg - lastDetentAngle) >= 4) {
            lastDetentAngle = deg
            onAimDetent()
        }
    }
}
