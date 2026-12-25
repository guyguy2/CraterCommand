package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SixteenBitPhysicsTest {

    @Test
    fun surfaceNormalAndHullSlopeReflectAngledHillside() {
        val terrain = TerrainField()
        // Smooth upward slope from left to right (height rises by 1 cell per 2 columns -> ~26.5 deg)
        for (gx in 0 until TerrainField.GRID_W) {
            val h = (60 + gx / 2).coerceAtMost(TerrainField.GRID_H - 10)
            for (gy in 0 until h) {
                terrain.setCell(gx, gy, TerrainField.MAT_TOPSOIL)
            }
        }
        val wx = 200f
        val wy = terrain.surfaceWorldY(wx)
        val slopeDeg = terrain.terrainSlopeAngleDeg(wx, wy)
        assertTrue("Expected positive uphill slope around +26 deg, got $slopeDeg", slopeDeg in 18f..34f)

        val (nx, ny) = terrain.surfaceNormal(wx, wy - 2f)
        assertTrue("Outward normal on uphill slope should lean left-up (nx=$nx, ny=$ny)", nx < -0.15f && ny > 0.5f)
    }

    @Test
    fun sheerDirtSpireCascadesDiagonallyWhileConservingMass() {
        val terrain = TerrainField()
        // Flat bedrock floor at gy=0..9
        for (gx in 80..120) {
            for (gy in 0..9) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        // Build a tall 1-cell narrow dirt spire at gx=100, gy=10..34 (25 cells high)
        for (gy in 10..34) {
            terrain.setCell(100, gy, TerrainField.MAT_TOPSOIL)
        }
        val initialDirt = terrain.countSlumpableDirt()
        assertEquals(25, initialDirt)
        terrain.markSlumpColumns(95, 105)

        var ticks = 0
        while (terrain.hasActiveSlump && ticks < 200) {
            terrain.stepFallingDirt(cellsPerTick = 2)
            ticks++
        }
        assertEquals("Angle-of-repose avalanche must conserve 100% of dirt cells", initialDirt, terrain.countSlumpableDirt())
        val peakHeightAfter = terrain.surfaceCellY(100)
        assertTrue("Sheer spire should slump lower than 35 (was $peakHeightAfter)", peakHeightAfter < 30)
        assertTrue(
            "Adjacent columns should receive cascaded talus dirt",
            terrain.surfaceCellY(99) > 10 || terrain.surfaceCellY(101) > 10,
        )
    }

    @Test
    fun heavyCraterAppliesMultiZoneScorchAndEmberRim() {
        val terrain = TerrainField()
        terrain.generate(Biome.ALPINE, SplitMix64(19L))
        val wy = terrain.surfaceWorldY(640f) - 4f
        terrain.carveCrater(640f, wy, 56f, vaporizeBedrock = true)

        var emberCount = 0
        var singeCount = 0
        for (s in terrain.scorch) {
            if (s == TerrainField.SCORCH_EMBER) emberCount++
            if (s == TerrainField.SCORCH_SINGE) singeCount++
        }
        assertTrue("Heavy crater must leave hot ember inner rim (count=$emberCount)", emberCount > 10)
        assertTrue("Heavy crater must leave outer singed ring (count=$singeCount)", singeCount > 10)
    }

    @Test
    fun blastShockwaveAppliesKnockbackAndPopups() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 77L))
        val shooter = engine.tanks[0]
        val target = engine.tanks[1]
        val startX = target.x

        // Detonate a heavy shell slightly to the left of target so shockwave pushes target right
        shooter.weaponAmmo[WeaponId.TACTICAL_WARHEAD] = 1
        engine.projectiles.add(
            ProjectileState(
                id = 500,
                ownerIndex = shooter.index,
                weaponId = WeaponId.TACTICAL_WARHEAD,
                x = target.x - 22f,
                y = target.y + 4f,
                vx = 0f,
                vy = -80f,
            )
        )
        val events = mutableListOf<SimEvent>()
        repeat(90) {
            engine.stepFixed()
            engine.drainEvents(events)
        }
        assertTrue("Shockwave should emit TankKnocked event", events.any { it is SimEvent.TankKnocked && it.tankIndex == target.index })
        assertTrue("Blast damage should emit DamagePopup event", events.any { it is SimEvent.DamagePopup })
        assertTrue("Target should be pushed away from blast center (startX=$startX, now=${target.x})", target.x > startX + 3f)
    }

    @Test
    fun descendingShellEmitsWhistleAndBurrowingDrillEmitsBurrow() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 88L))
        val shooter = engine.tanks[0]

        // 1. High-arc heavy shell should emit ShellWhistle during rapid descent
        shooter.weaponAmmo[WeaponId.HEAVY_SHELL] = 1
        shooter.selectedWeapon = WeaponId.HEAVY_SHELL
        shooter.angleDeg = 72
        shooter.power = 640
        engine.fireCurrentTank()

        val events = mutableListOf<SimEvent>()
        repeat(240) {
            engine.stepFixed()
            engine.drainEvents(events)
        }
        assertTrue("Descending shell should emit ShellWhistle", events.any { it is SimEvent.ShellWhistle })

        // 2. Drill torpedo boring into terrain should emit Burrow
        events.clear()
        val drillY = engine.terrain.surfaceWorldY(640f) + 6f
        engine.projectiles.add(
            ProjectileState(
                id = 601,
                ownerIndex = shooter.index,
                weaponId = WeaponId.DRILL_TORPEDO,
                x = 640f,
                y = drillY,
                vx = 40f,
                vy = -120f,
            )
        )
        repeat(40) {
            engine.stepFixed()
            engine.drainEvents(events)
        }
        assertTrue("Drill torpedo entering dirt should emit Burrow", events.any { it is SimEvent.Burrow })
    }

    @Test
    fun rollerLaunchesBallisticallyOffSheerCliffEdge() {
        val terrain = TerrainField()
        // High plateau on left (gx 0..149 at height 160), deep valley on right (gx 150..639 at height 40)
        for (gx in 0 until 150) {
            for (gy in 0 until 160) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        for (gx in 150 until TerrainField.GRID_W) {
            for (gy in 0 until 40) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        // Start roller near cliff edge rolling right
        val proj = ProjectileState(
            id = 700,
            ownerIndex = 0,
            weaponId = WeaponId.HILL_ROLLER,
            x = 294f,
            y = 322f,
            vx = 90f,
            vy = 0f,
            rolling = true,
        )
        var wentAirborne = false
        repeat(15) {
            BallisticsSystem.stepProjectile(
                proj, 1f / 60f, terrain, emptyList(),
                0f, 260f, 0.01f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
            )
            if (!proj.rolling) wentAirborne = true
        }
        assertTrue("Roller must detach into ballistic flight off a sheer cliff", wentAirborne)
        assertTrue("Roller should fall gradually rather than teleporting to y=80 (y=${proj.y})", proj.y > 220f)
    }

    @Test
    fun chaosSubmunitionBouncesPhysicallyOffTerrainNormal() {
        val terrain = TerrainField()
        for (gx in 0 until TerrainField.GRID_W) {
            for (gy in 0 until 100) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        val sub = ProjectileState(
            id = 701,
            ownerIndex = 0,
            weaponId = WeaponId.CHAOS_BURST,
            x = 400f,
            y = 201f,
            vx = 80f,
            vy = -160f,
            bouncesRemaining = 2,
            hasSplit = true,
            isSubmunition = true,
        )
        val outcome = BallisticsSystem.stepProjectile(
            sub, 1f / 60f, terrain, emptyList(),
            0f, 260f, 0f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
        )
        assertTrue("Chaos submunition should bounce off terrain while bouncesRemaining > 0, got $outcome", outcome is BallisticsSystem.StepOutcome.Bounce)
        assertTrue("Reflected vy must rebound upward (vy=${sub.vy})", sub.vy > 40f)
        assertEquals(1, sub.bouncesRemaining)
    }

    @Test
    fun tankLandingEmitsTankLandedEventAndHullTiltFollowsTerrain() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 55L))
        val tank = engine.tanks[0]
        engine.terrain.carveCrater(tank.x, tank.y - 44f, 44f, vaporizeBedrock = true)
        val events = mutableListOf<SimEvent>()
        repeat(150) {
            engine.stepFixed()
            engine.drainEvents(events)
        }
        val landed = events.filterIsInstance<SimEvent.TankLanded>().firstOrNull { it.tankIndex == tank.index }
        assertTrue("Tank landing after fall must emit TankLanded", landed != null)
        assertTrue("Landing speed must be positive", (landed?.impactSpeed ?: 0f) > 80f)
        assertTrue("Tank hull angle must stay bounded within +-36 deg", abs(tank.hullAngleDeg) <= 36.1f)
    }
}
