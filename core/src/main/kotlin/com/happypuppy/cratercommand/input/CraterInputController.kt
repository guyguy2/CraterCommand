package com.happypuppy.cratercommand.input

import com.happypuppy.cratercommand.render.BattlefieldRenderer
import com.happypuppy.cratercommand.sim.ActiveSwipeIntent
import com.happypuppy.cratercommand.sim.ArenaSwipeLogic
import com.happypuppy.cratercommand.sim.CraterEngine
import com.happypuppy.cratercommand.sim.GamePhase
import com.happypuppy.cratercommand.sim.GearId
import com.happypuppy.cratercommand.ui.CraterUiLayout
import com.happypuppy.cratercommand.ui.HitRect
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Multi-touch isolated controller for Crater Command:
 * - Explicit AIM vs MAP swipe mode plus zoomed-in spatial zone clarity (visible tank Aim Ring/Handle)
 * - 2-finger pinch/pan ALWAYS zooms & pans without corrupting dialed-in aim (snapshots & restores aim)
 * - Bottom command rail (>= 48 u buttons, >= 8 u gaps) with explicit FIRE gate (drag release never fires)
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

    var activeIntent: ActiveSwipeIntent = ActiveSwipeIntent.NONE
        private set
    val isActivelyAiming: Boolean
        get() = activeIntent == ActiveSwipeIntent.AIM_GUN && aimDragCommitted
    val isActivelyPanning: Boolean
        get() = activeIntent == ActiveSwipeIntent.PAN_MAP || activeIntent == ActiveSwipeIntent.PINCH_ZOOM

    private var railTopY: Float = 84f
    private var hudBottomY: Float = 488f
    private var gearElevated: Boolean = false
    private var fuelElevated: Boolean = false
    private var viewW: Float = 960f
    private var viewH: Float = 540f
    private var lastLayoutKeyW: Float = -1f
    private var lastLayoutKeyH: Float = -1f
    private var lastSafeTop: Float = -1f
    private var lastSafeBottom: Float = -1f
    private var lastSafeLeft: Float = -1f
    private var lastSafeRight: Float = -1f
    private var lastHasGear: Boolean = false
    private var lastHasFuel: Boolean = false

    private var pointerA: Int = -1
    private var pointerB: Int = -1
    private var ax: Float = 0f
    private var ay: Float = 0f
    private var downUiX: Float = 0f
    private var downUiY: Float = 0f
    private var downBattleX: Float = 0f
    private var downBattleY: Float = 0f
    private var bx: Float = 0f
    private var by: Float = 0f
    private var lastPinchDist: Float = 0f
    private var firePointer: Int = -1
    private var lastDetentAngle: Int = -1

    // Pinch-aim protection: snapshot aim on finger-1 down so a fast 2-finger pinch never nudges aim
    private var aimSnapshotAngle: Int = -1
    private var aimSnapshotPower: Int = -1
    private var aimDragCommitted: Boolean = false
    private var hadSecondPointer: Boolean = false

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

        val tank = engine.activeTank()
        val hasGear = (tank?.gearOf(GearId.HEAT_GUIDANCE) ?: 0) > 0 ||
            (tank?.gearOf(GearId.CONTACT_TRIGGER) ?: 0) > 0
        val hasFuel = (tank?.gearOf(GearId.DRIVE_FUEL) ?: 0) > 0

        if (worldW == lastLayoutKeyW &&
            worldH == lastLayoutKeyH &&
            safeTop == lastSafeTop &&
            safeBottom == lastSafeBottom &&
            safeLeft == lastSafeLeft &&
            safeRight == lastSafeRight &&
            hasGear == lastHasGear &&
            hasFuel == lastHasFuel
        ) {
            return
        }
        lastLayoutKeyW = worldW
        lastLayoutKeyH = worldH
        lastSafeTop = safeTop
        lastSafeBottom = safeBottom
        lastSafeLeft = safeLeft
        lastSafeRight = safeRight
        lastHasGear = hasGear
        lastHasFuel = hasFuel

        val rail = CraterUiLayout.bottomRail(
            worldW = worldW,
            worldH = worldH,
            safeTop = safeTop,
            safeBottom = safeBottom,
            safeLeft = safeLeft,
            safeRight = safeRight,
            hasGear = hasGear,
            hasFuel = hasFuel,
        )
        railTopY = rail.railTopY
        hudBottomY = rail.hudBottomY
        gearElevated = rail.gearElevated
        fuelElevated = rail.fuelElevated
        ammoRect.set(rail.ammo)
        guideRect.set(rail.guide)
        fuseRect.set(rail.fuse)
        angMinus5Rect.set(rail.angMinus5)
        angMinus1Rect.set(rail.angMinus1)
        angPlus1Rect.set(rail.angPlus1)
        angPlus5Rect.set(rail.angPlus5)
        pwrMinus25Rect.set(rail.pwrMinus25)
        pwrMinus5Rect.set(rail.pwrMinus5)
        pwrPlus5Rect.set(rail.pwrPlus5)
        pwrPlus25Rect.set(rail.pwrPlus25)
        driveLeftRect.set(rail.driveLeft)
        driveRightRect.set(rail.driveRight)
        fireRect.set(rail.fire)
    }

    fun reset() {
        pointerA = -1
        pointerB = -1
        activeIntent = ActiveSwipeIntent.NONE
        firePointer = -1
        lastPinchDist = 0f
        aimSnapshotAngle = -1
        aimSnapshotPower = -1
        aimDragCommitted = false
        hadSecondPointer = false
    }

    fun onTouchDown(pointer: Int, uiX: Float, uiY: Float, battleWorldX: Float, battleWorldY: Float): Boolean {
        if (!inputEnabled || engine.phase != GamePhase.PLAYING) return false
        val tank = engine.activeTank()
        val humanActive = tank != null && tank.isHuman && tank.alive && engine.projectiles.isEmpty()

        // Secondary elevated strip controls (narrow/cutout landscape when gear or fuel lifts above rail)
        if (humanActive && !weaponDrawerOpen) {
            when {
                fuelElevated && tank.gearOf(GearId.DRIVE_FUEL) > 0 && driveLeftRect.contains(uiX, uiY) -> {
                    if (engine.driveActiveTank(-1)) onTreadMove()
                    return true
                }
                fuelElevated && tank.gearOf(GearId.DRIVE_FUEL) > 0 && driveRightRect.contains(uiX, uiY) -> {
                    if (engine.driveActiveTank(+1)) onTreadMove()
                    return true
                }
                gearElevated && tank.gearOf(GearId.HEAT_GUIDANCE) > 0 && guideRect.contains(uiX, uiY) -> {
                    engine.toggleActiveGuidance(); onTapAudio(); return true
                }
                gearElevated && tank.gearOf(GearId.CONTACT_TRIGGER) > 0 && fuseRect.contains(uiX, uiY) -> {
                    engine.toggleActiveContactFuse(); onTapAudio(); return true
                }
            }
        }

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
                downUiX = uiX
                downUiY = uiY
                downBattleX = battleWorldX
                downBattleY = battleWorldY
                hadSecondPointer = false
                aimDragCommitted = false

                val resolved = if (tank != null) {
                    ArenaSwipeLogic.resolveSingleFingerIntent(
                        swipeMode = battlefieldRenderer.swipeMode,
                        humanCanAim = humanActive,
                        isZoomedIn = battlefieldRenderer.isZoomedIn(viewW, viewH),
                        worldX = battleWorldX,
                        worldY = battleWorldY,
                        tankX = tank.x,
                        tankY = tank.y,
                        angleDeg = tank.angleDeg,
                        power = tank.power,
                    )
                } else {
                    ActiveSwipeIntent.PAN_MAP
                }
                activeIntent = resolved
                if (resolved == ActiveSwipeIntent.AIM_GUN && tank != null) {
                    aimSnapshotAngle = tank.angleDeg
                    aimSnapshotPower = tank.power
                } else {
                    aimSnapshotAngle = -1
                    aimSnapshotPower = -1
                }
            } else if (pointerB == -1 && pointer != pointerA) {
                // Second finger down -> cleanly switch to 2-finger pinch-zoom & pan,
                // restoring snapshotted aim so pinch startup never nudges the turret!
                pointerB = pointer
                bx = uiX
                by = uiY
                hadSecondPointer = true
                if (activeIntent == ActiveSwipeIntent.AIM_GUN && aimSnapshotAngle >= 0 && aimSnapshotPower >= 0) {
                    engine.setActiveAim(aimSnapshotAngle, aimSnapshotPower)
                }
                aimDragCommitted = false
                activeIntent = ActiveSwipeIntent.PINCH_ZOOM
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
            activeIntent = ActiveSwipeIntent.PINCH_ZOOM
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
            when (activeIntent) {
                ActiveSwipeIntent.PAN_MAP -> {
                    battlefieldRenderer.adjustCamera(
                        deltaZoom = 0f,
                        deltaWorldX = -dx * battlefieldRenderer.cameraZoom,
                        deltaWorldY = -dy * battlefieldRenderer.cameraZoom,
                        viewW = viewW,
                        viewH = viewH,
                    )
                }
                ActiveSwipeIntent.AIM_GUN -> {
                    if (!aimDragCommitted) {
                        val moved = hypot(uiX - downUiX, uiY - downUiY)
                        if (moved >= ArenaSwipeLogic.AIM_COMMIT_DEADZONE_UI) {
                            aimDragCommitted = true
                        }
                    }
                    if (aimDragCommitted) {
                        applySkyVectorAim(battleWorldX, battleWorldY)
                    }
                }
                else -> Unit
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
                battlefieldRenderer.onShotFired()
                engine.fireCurrentTank()
            }
            return true
        }
        if (pointer == pointerA) {
            // Single-finger tap in sky (without pinch) still aims toward the tapped point cleanly
            if (activeIntent == ActiveSwipeIntent.AIM_GUN && !aimDragCommitted && !hadSecondPointer && pointerB == -1) {
                applySkyVectorAim(downBattleX, downBattleY)
            }
            pointerA = pointerB
            ax = bx
            ay = by
            pointerB = -1
            if (pointerA == -1) {
                activeIntent = ActiveSwipeIntent.NONE
                aimDragCommitted = false
                aimSnapshotAngle = -1
                aimSnapshotPower = -1
                hadSecondPointer = false
            } else {
                // Remaining finger after pinch stays in PAN_MAP until lifted so lifting 1 finger never aims
                activeIntent = ActiveSwipeIntent.PAN_MAP
            }
            return true
        }
        if (pointer == pointerB) {
            pointerB = -1
            // Remaining finger after pinch stays in PAN_MAP until lifted
            activeIntent = ActiveSwipeIntent.PAN_MAP
            return true
        }
        return false
    }

    private fun applySkyVectorAim(worldX: Float, worldY: Float) {
        val tank = engine.activeTank() ?: return
        if (!tank.isHuman || !tank.alive) return
        val (deg, pwr) = ArenaSwipeLogic.computeSkyVectorAim(
            worldX = worldX,
            worldY = worldY,
            tankX = tank.x,
            tankY = tank.y,
            maxAllowedPower = tank.maxAllowedPower,
        )
        engine.setActiveAim(deg, pwr)
        if (abs(deg - lastDetentAngle) >= 4) {
            lastDetentAngle = deg
            onAimDetent()
        }
    }
}
