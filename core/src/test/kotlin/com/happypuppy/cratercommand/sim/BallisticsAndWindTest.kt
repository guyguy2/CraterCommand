package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BallisticsAndWindTest {
    private fun emptyTerrain(): TerrainField = TerrainField()

    private fun testTank(idx: Int, x: Float, y: Float): TankState = TankState(
        index = idx,
        name = "T$idx",
        isHuman = true,
        aiPersonality = AiPersonality.ROOKIE,
        resolvedAiPersonality = AiPersonality.ROOKIE,
        colorRgb = 0x22D3EE,
        symbol = TankSymbol.CHEVRON,
        x = x,
        y = y,
    )

    @Test
    fun gravityPullsShellDownwardDeterministically() {
        val terrain = emptyTerrain()
        val proj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, 200f, 300f, 150f, 200f)
        repeat(60) {
            BallisticsSystem.stepProjectile(
                proj, 1f / 60f, terrain, emptyList(),
                valleyWind = 0f, gravity = 260f, viscosity = 0f,
                wallMode = WallMode.OPEN_SKY, weather = WeatherFront.CLEAR,
            )
        }
        // After 1s under g=260, vy should be ~ 200 - 260 = -60
        assertTrue("Expected vy near -60, was ${proj.vy}", proj.vy in -65f..-55f)
        assertTrue("Expected x near 350, was ${proj.x}", proj.x in 348f..352f)
    }

    @Test
    fun windAndJetstreamAccelerateShellHorizontally() {
        val terrain = emptyTerrain()
        val lowProj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, 200f, 200f, 0f, 0f)
        val highProj = ProjectileState(2, 0, WeaponId.LIGHT_SHELL, 200f, 620f, 0f, 0f)
        repeat(30) {
            BallisticsSystem.stepProjectile(
                lowProj, 1f / 60f, terrain, emptyList(),
                valleyWind = 40f, gravity = 0f, viscosity = 0f,
                wallMode = WallMode.OPEN_SKY, weather = WeatherFront.CROSSWIND_GUST,
            )
            BallisticsSystem.stepProjectile(
                highProj, 1f / 60f, terrain, emptyList(),
                valleyWind = 40f, gravity = 0f, viscosity = 0f,
                wallMode = WallMode.OPEN_SKY, weather = WeatherFront.CROSSWIND_GUST,
            )
        }
        assertTrue("Valley wind should push shell right", lowProj.vx > 18f)
        assertTrue("Jetstream above 430u should push harder than valley wind", highProj.vx > lowProj.vx * 1.3f)
    }

    @Test
    fun atmosphericViscosityDampsVelocity() {
        val terrain = emptyTerrain()
        val proj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, 200f, 300f, 500f, 0f)
        repeat(60) {
            BallisticsSystem.stepProjectile(
                proj, 1f / 60f, terrain, emptyList(),
                valleyWind = 0f, gravity = 0f, viscosity = 0.4f,
                wallMode = WallMode.OPEN_SKY, weather = WeatherFront.CLEAR,
            )
        }
        assertTrue("Expected damped vx < 360, got ${proj.vx}", proj.vx < 360f)
    }

    @Test
    fun openSkyAllowsExtendedOffScreenFlightBeforeOutOfBounds() {
        val terrain = emptyTerrain()
        val proj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, -100f, 300f, -200f, 0f)
        val outcome = BallisticsSystem.stepProjectile(
            proj, 1f / 60f, terrain, emptyList(),
            0f, 0f, 0f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
        )
        assertTrue(outcome is BallisticsSystem.StepOutcome.InFlight)

        proj.x = -650f
        val farOutcome = BallisticsSystem.stepProjectile(
            proj, 1f / 60f, terrain, emptyList(),
            0f, 0f, 0f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
        )
        assertTrue(farOutcome is BallisticsSystem.StepOutcome.OutOfBounds)
    }

    @Test
    fun concreteWallDetonatesImmediatelyOnBorderHit() {
        val terrain = emptyTerrain()
        val proj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, TerrainField.WORLD_W - 2f, 300f, 300f, 0f)
        val outcome = BallisticsSystem.stepProjectile(
            proj, 1f / 60f, terrain, emptyList(),
            0f, 0f, 0f, WallMode.CONCRETE, WeatherFront.CLEAR,
        )
        assertTrue(outcome is BallisticsSystem.StepOutcome.Detonate)
    }

    @Test
    fun paddedRubberAndSpringWallsReflectWithDistinctMultipliers() {
        val terrain = emptyTerrain()
        val padded = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, 2f, 300f, -400f, 0f, bouncesRemaining = 4)
        val rubber = ProjectileState(2, 0, WeaponId.LIGHT_SHELL, 2f, 300f, -400f, 0f, bouncesRemaining = 6)
        val spring = ProjectileState(3, 0, WeaponId.LIGHT_SHELL, 2f, 300f, -400f, 0f, bouncesRemaining = 6)

        val oPad = BallisticsSystem.stepProjectile(padded, 1f / 60f, terrain, emptyList(), 0f, 0f, 0f, WallMode.PADDED, WeatherFront.CLEAR)
        val oRub = BallisticsSystem.stepProjectile(rubber, 1f / 60f, terrain, emptyList(), 0f, 0f, 0f, WallMode.RUBBER, WeatherFront.CLEAR)
        val oSpr = BallisticsSystem.stepProjectile(spring, 1f / 60f, terrain, emptyList(), 0f, 0f, 0f, WallMode.SPRING, WeatherFront.CLEAR)

        assertTrue(oPad is BallisticsSystem.StepOutcome.Bounce)
        assertTrue(oRub is BallisticsSystem.StepOutcome.Bounce)
        assertTrue(oSpr is BallisticsSystem.StepOutcome.Bounce)

        assertTrue("Padded should damp (< 300): ${padded.vx}", padded.vx in 240f..255f)
        assertTrue("Rubber should retain (~376): ${rubber.vx}", rubber.vx in 370f..382f)
        assertTrue("Spring should boost (> 450): ${spring.vx}", spring.vx > 450f)
    }

    @Test
    fun wrapWallWrapsLeftAndRightEdgesSeamlessly() {
        val terrain = emptyTerrain()
        val proj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, TerrainField.WORLD_W - 1f, 300f, 300f, 0f)
        val outcome = BallisticsSystem.stepProjectile(
            proj, 1f / 60f, terrain, emptyList(),
            0f, 0f, 0f, WallMode.WRAP, WeatherFront.CLEAR,
        )
        assertTrue(outcome is BallisticsSystem.StepOutcome.InFlight)
        assertTrue("Expected wrapped x near left edge, got ${proj.x}", proj.x in 0f..15f)
    }

    @Test
    fun randomWallModeResolvesToConcreteBehaviorOnRoundStart() {
        val engine = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(wallMode = WallMode.RANDOM, seed = 42L)
        engine.startNewMatch(cfg)
        assertTrue("Resolved wall mode should never remain RANDOM", engine.currentWallMode != WallMode.RANDOM)
    }

    @Test
    fun subStepped240HzPreventsTunnelingThroughThinWall() {
        val terrain = emptyTerrain()
        // Build a 1-cell (2u) thick vertical wall at x=300
        for (gy in 0 until 220) {
            terrain.setCell(150, gy, TerrainField.MAT_TOPSOIL)
        }
        // Fire max-power (760 u/s) shell right at the 2u wall
        val proj = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, 294f, 200f, 760f, 0f)
        val outcome = BallisticsSystem.stepProjectile(
            proj, 1f / 60f, terrain, emptyList(),
            0f, 0f, 0f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
        )
        assertTrue("Max-speed shell must hit 2u wall without tunneling, got $outcome", outcome is BallisticsSystem.StepOutcome.Detonate)
    }

    @Test
    fun ionStaticScramblesGuidanceAbovePeakHeight() {
        val terrain = emptyTerrain()
        val target = testTank(1, 600f, 390f)
        val guidedClear = ProjectileState(1, 0, WeaponId.LIGHT_SHELL, 550f, 500f, 0f, -20f, guidance = true)
        val guidedIon = ProjectileState(2, 0, WeaponId.LIGHT_SHELL, 550f, 500f, 0f, -20f, guidance = true)

        repeat(15) {
            BallisticsSystem.stepProjectile(guidedClear, 1f / 60f, terrain, listOf(target), 0f, 0f, 0f, WallMode.OPEN_SKY, WeatherFront.CLEAR)
            BallisticsSystem.stepProjectile(guidedIon, 1f / 60f, terrain, listOf(target), 0f, 0f, 0f, WallMode.OPEN_SKY, WeatherFront.ION_STATIC)
        }
        assertTrue("Guidance in clear weather should steer toward target", guidedClear.vx > 10f)
        assertEquals("Ion static above 420u should disable guidance steering", 0f, guidedIon.vx, 0.01f)
    }

    @Test
    fun all7WallModesExistAndHaveDistinctShortLabels() {
        assertEquals(7, WallMode.entries.size)
        assertEquals(7, WallMode.entries.map { it.shortLabel }.toSet().size)
    }

    @Test
    fun maxAllowedPowerScalesWithHullDamageAndCapsAt100() {
        val tank = testTank(0, 100f, 100f)
        assertEquals(100, tank.maxAllowedPower)
        tank.hp = 40
        assertEquals(40, tank.maxAllowedPower)
        tank.maxPowerBonus = 10
        assertEquals(50, tank.maxAllowedPower)

        val (vx, vy) = BallisticsSystem.initialVelocity(0, TankState.MAX_POWER)
        assertEquals(760f, vx, 0.01f)
        assertEquals(0f, vy, 0.01f)
    }
}
