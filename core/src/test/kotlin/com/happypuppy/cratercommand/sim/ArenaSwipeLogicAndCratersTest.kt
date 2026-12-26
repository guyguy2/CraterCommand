package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArenaSwipeLogicAndCratersTest {

    @Test
    fun fullViewAimModeAimsAnywhereWhilePanModeAlwaysPans() {
        val tankX = 200f
        val tankY = 240f
        // At full view in AIM_GUN mode, dragging far across the sky still aims the gun
        val skyAim = ArenaSwipeLogic.resolveSingleFingerIntent(
            swipeMode = ArenaSwipeMode.AIM_GUN,
            humanCanAim = true,
            isZoomedIn = false,
            worldX = 950f,
            worldY = 480f,
            tankX = tankX,
            tankY = tankY,
            angleDeg = 45,
            power = 48,
        )
        assertEquals(ActiveSwipeIntent.AIM_GUN, skyAim)

        // In PAN_MAP mode, dragging even directly on top of the active tank pans the map safely
        val panOverTank = ArenaSwipeLogic.resolveSingleFingerIntent(
            swipeMode = ArenaSwipeMode.PAN_MAP,
            humanCanAim = true,
            isZoomedIn = false,
            worldX = tankX,
            worldY = tankY + 14f,
            tankX = tankX,
            tankY = tankY,
            angleDeg = 45,
            power = 48,
        )
        assertEquals(ActiveSwipeIntent.PAN_MAP, panOverTank)

        // During AI turn or projectile flight, dragging always pans safely
        val aiTurnPan = ArenaSwipeLogic.resolveSingleFingerIntent(
            swipeMode = ArenaSwipeMode.AIM_GUN,
            humanCanAim = false,
            isZoomedIn = false,
            worldX = tankX,
            worldY = tankY + 14f,
            tankX = tankX,
            tankY = tankY,
            angleDeg = 45,
            power = 48,
        )
        assertEquals(ActiveSwipeIntent.PAN_MAP, aiTurnPan)
    }

    @Test
    fun zoomedInAimModeUsesVisibleTankRingAndHandleForAimAndOutsideForMapPan() {
        val tankX = 240f
        val tankY = 220f
        val angle = 50
        val power = 32
        val (hx, hy) = ArenaSwipeLogic.aimHandleWorldPos(tankX, tankY, angle, power)

        // Touch inside tank Aim Ring -> aims gun
        assertEquals(
            ActiveSwipeIntent.AIM_GUN,
            ArenaSwipeLogic.resolveSingleFingerIntent(
                swipeMode = ArenaSwipeMode.AIM_GUN,
                humanCanAim = true,
                isZoomedIn = true,
                worldX = tankX + 40f,
                worldY = tankY + 40f,
                tankX = tankX,
                tankY = tankY,
                angleDeg = angle,
                power = power,
            ),
        )

        // Touch on Aim Reticle Handle -> aims gun
        assertEquals(
            ActiveSwipeIntent.AIM_GUN,
            ArenaSwipeLogic.resolveSingleFingerIntent(
                swipeMode = ArenaSwipeMode.AIM_GUN,
                humanCanAim = true,
                isZoomedIn = true,
                worldX = hx + 12f,
                worldY = hy - 8f,
                tankX = tankX,
                tankY = tankY,
                angleDeg = angle,
                power = power,
            ),
        )

        // Touch far outside Aim Ring/Handle while zoomed in -> pans map without moving gun
        assertEquals(
            ActiveSwipeIntent.PAN_MAP,
            ArenaSwipeLogic.resolveSingleFingerIntent(
                swipeMode = ArenaSwipeMode.AIM_GUN,
                humanCanAim = true,
                isZoomedIn = true,
                worldX = 820f,
                worldY = 340f,
                tankX = tankX,
                tankY = tankY,
                angleDeg = angle,
                power = power,
            ),
        )
    }

    @Test
    fun aimHandleRadiusScalesProportionallyAcrossFullPowerRangeWithoutEarlyPlateau() {
        val tankX = 400f
        val tankY = 200f
        val pivotY = tankY + 14f
        val angle = 45
        val powers = listOf(10, 30, 60, 80, 100)
        val distances = powers.map { p ->
            val (hx, hy) = ArenaSwipeLogic.aimHandleWorldPos(tankX, tankY, angle, p)
            kotlin.math.hypot(hx - tankX, hy - pivotY)
        }

        // Every higher power value must sit visibly farther out (specifically 60 < 80 < 100)
        for (i in 0 until distances.size - 1) {
            assertTrue(
                "Handle radius at power ${powers[i + 1]} (${distances[i + 1]}) must exceed power ${powers[i]} (${distances[i]})",
                distances[i + 1] > distances[i] + 10f,
            )
        }
        assertEquals(ArenaSwipeLogic.AIM_HANDLE_MAX_DIST, distances.last(), 0.5f)

        // Dragging outward scales power within 8..maxAllowedPower (0..100 scale)
        val (_, lowPwr) = ArenaSwipeLogic.computeSkyVectorAim(tankX + 20f, tankY + 20f, tankX, tankY, maxAllowedPower = 100)
        val (_, midPwr) = ArenaSwipeLogic.computeSkyVectorAim(tankX + 250f, tankY + 200f, tankX, tankY, maxAllowedPower = 100)
        val (_, maxPwr) = ArenaSwipeLogic.computeSkyVectorAim(tankX + 600f, tankY + 400f, tankX, tankY, maxAllowedPower = 100)
        assertEquals(ArenaSwipeLogic.MIN_DRAG_POWER, lowPwr)
        assertTrue("Mid drag should sit in mid 0..100 range, got $midPwr", midPwr in 50..75)
        assertEquals(100, maxPwr)
    }

    @Test
    fun directTankHitCarvesScorchedEarthCraterIntoGroundBeneathTank() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 77L, fallingDirtEnabled = false))
        val shooter = engine.tanks[0]
        val target = engine.tanks[1]
        val surfaceBefore = engine.terrain.surfaceWorldY(target.x)
        val totalBefore = engine.terrain.countSlumpableDirt() + engine.terrain.countMaterial(TerrainField.MAT_BEDROCK)

        // Spawn a Light Shell hitting the upper hull of the target tank (tank.y + 21f)
        engine.projectiles.add(
            ProjectileState(
                id = 900,
                ownerIndex = shooter.index,
                weaponId = WeaponId.LIGHT_SHELL,
                x = target.x,
                y = target.y + 21f,
                vx = 0f,
                vy = -120f,
            )
        )
        repeat(60) { engine.stepFixed() }

        val surfaceAfter = engine.terrain.surfaceWorldY(target.x)
        val totalAfter = engine.terrain.countSlumpableDirt() + engine.terrain.countMaterial(TerrainField.MAT_BEDROCK)
        assertTrue(
            "Direct Light Shell hit on upper tank hull must carve visible crater below surface (before=$surfaceBefore, after=$surfaceAfter)",
            surfaceAfter < surfaceBefore - 10f,
        )
        assertTrue("Direct hit must remove substantial terrain cells (before=$totalBefore, after=$totalAfter)", totalAfter < totalBefore - 80)

        val scorchedCount = engine.terrain.scorch.count { it > TerrainField.SCORCH_NONE }
        assertTrue("Crater rim must show scorched-earth charring (scorched=$scorchedCount)", scorchedCount > 25)
    }

    @Test
    fun destroyedTankCarvesWreckCraterIntoGround() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 83L, fallingDirtEnabled = false))
        val shooter = engine.tanks[0]
        val target = engine.tanks[1]
        target.hp = 10
        val surfaceBefore = engine.terrain.surfaceWorldY(target.x)

        // Destroy tank via a direct hit
        engine.projectiles.add(
            ProjectileState(
                id = 901,
                ownerIndex = shooter.index,
                weaponId = WeaponId.LIGHT_SHELL,
                x = target.x,
                y = target.y + 18f,
                vx = 0f,
                vy = -100f,
            )
        )
        repeat(60) { engine.stepFixed() }

        assertFalse("Target tank should be destroyed", target.alive)
        val surfaceAfter = engine.terrain.surfaceWorldY(target.x)
        assertTrue(
            "Destroyed tank must leave a pronounced crater beneath its wreck (before=$surfaceBefore, after=$surfaceAfter)",
            surfaceAfter < surfaceBefore - 16f,
        )
    }

    @Test
    fun grazingScorchMarksTerrainDirtyEvenWhenNoCellsRemoved() {
        val terrain = TerrainField()
        // Flat bedrock slab at gy = 0..40 (world y = 0..80)
        for (gx in 100..150) {
            for (gy in 0..40) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        terrain.clearDirty()

        // Light blast centered just above bedrock so outer rim singes bedrock without vaporizing it
        val removed = terrain.carveCrater(250f, 104f, 20f, vaporizeBedrock = false)
        assertEquals(0, removed)
        assertTrue("Grazing scorch must mark terrain dirty so renderer updates scorch pixels", terrain.dirty)
    }

    @Test
    fun terrainPixmapRendererDisablesBlendingSoCarvedCratersErasePixels() {
        val candidates = listOf(
            File("core/src/main/kotlin/com/happypuppy/cratercommand/render/TerrainPixmapRenderer.kt"),
            File("src/main/kotlin/com/happypuppy/cratercommand/render/TerrainPixmapRenderer.kt"),
            File("../core/src/main/kotlin/com/happypuppy/cratercommand/render/TerrainPixmapRenderer.kt"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("TerrainPixmapRenderer.kt not found from ${File(".").absolutePath}")
        val src = file.readText()
        assertTrue(
            "TerrainPixmapRenderer MUST set Pixmap.Blending.None so drawPixel(..., 0x00000000) erases carved crater cells instead of no-op alpha blending",
            src.contains("Pixmap.Blending.None"),
        )
    }
}
