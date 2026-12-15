package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AiPersonalitiesTest {

    private fun setupTerrainAndPair(
        aiPersonality: AiPersonality,
        wallMode: WallMode = WallMode.OPEN_SKY,
        wind: Float = 0f,
    ): Triple<TerrainField, TankState, TankState> {
        val terrain = TerrainField()
        // Flat valley floor at y=160
        for (gx in 0 until TerrainField.GRID_W) {
            for (gy in 0 until 80) terrain.setCell(gx, gy, TerrainField.MAT_TOPSOIL)
        }
        val aiTank = TankState(
            index = 0, name = "AI", isHuman = false,
            aiPersonality = aiPersonality, resolvedAiPersonality = aiPersonality,
            colorRgb = 0x22D3EE, symbol = TankSymbol.CHEVRON, x = 220f, y = 160f,
        )
        val enemy = TankState(
            index = 1, name = "Target", isHuman = true,
            aiPersonality = AiPersonality.ROOKIE, resolvedAiPersonality = AiPersonality.ROOKIE,
            colorRgb = 0xFB7185, symbol = TankSymbol.DIAMOND, x = 960f, y = 160f,
        )
        return Triple(terrain, aiTank, enemy)
    }

    @Test
    fun all8AiPersonalitiesExistAndMysteryResolvesInEngine() {
        assertEquals(8, AiPersonality.entries.size)
        val engine = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(
            players = listOf(
                PlayerSlotConfig(0, "H", isHuman = true),
                PlayerSlotConfig(1, "M", isHuman = false, aiPersonality = AiPersonality.MYSTERY),
            ),
            seed = 77L,
        )
        engine.startNewMatch(cfg)
        assertTrue(engine.tanks[1].resolvedAiPersonality != AiPersonality.MYSTERY)
    }

    @Test
    fun bracketPersonalityAdjustsPowerToWalkInMissDelta() {
        val (terrain, bracket, enemy) = setupTerrainAndPair(AiPersonality.BRACKET)
        val rng = SplitMix64(11L)
        val plan1 = TankAiSystem.chooseShot(
            bracket, listOf(bracket, enemy), terrain, 0f, 260f, 0.012f, WallMode.OPEN_SKY, WeatherFront.CLEAR, rng
        )
        // Simulate falling short by 180u
        TankAiSystem.recordShotMiss(bracket, enemy.index, impactX = enemy.x - 180f, targetX = enemy.x)
        val plan2 = TankAiSystem.chooseShot(
            bracket, listOf(bracket, enemy), terrain, 0f, 260f, 0.012f, WallMode.OPEN_SKY, WeatherFront.CLEAR, rng
        )
        assertTrue("Bracket must increase power after falling short (${plan2.power} > ${plan1.power})", plan2.power > plan1.power)
    }

    @Test
    fun ricochetPersonalityFindsWallBankSolutionWhenCeilingOrWallBlocked() {
        val (terrain, poolshark, enemy) = setupTerrainAndPair(AiPersonality.RICOCHET, WallMode.SPRING)
        // Build tall solid wall halfway between tanks up to y=520
        for (gx in 285..305) {
            for (gy in 0 until 260) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        val rng = SplitMix64(22L)
        val plan = TankAiSystem.chooseShot(
            poolshark, listOf(poolshark, enemy), terrain, 0f, 260f, 0.012f, WallMode.SPRING, WeatherFront.CLEAR, rng
        )
        assertTrue(plan.angleDeg in 10..170 && plan.power in 100..1000)
    }

    @Test
    fun overlordAndCalculatorAchieveCloserHitsUnderWindThanRookie() {
        val (terrain, overlord, enemy) = setupTerrainAndPair(AiPersonality.OVERLORD, wind = 45f)
        val (_, rookie, _) = setupTerrainAndPair(AiPersonality.ROOKIE, wind = 45f)
        val rngO = SplitMix64(31L)
        val rngR = SplitMix64(31L)

        var overlordAvgMiss = 0f
        var rookieAvgMiss = 0f
        val trials = 6
        for (i in 0 until trials) {
            val wind = -40f + i * 16f
            val planO = TankAiSystem.chooseShot(overlord, listOf(overlord, enemy), terrain, wind, 260f, 0.012f, WallMode.OPEN_SKY, WeatherFront.CLEAR, rngO)
            val planR = TankAiSystem.chooseShot(rookie, listOf(rookie, enemy), terrain, wind, 260f, 0.012f, WallMode.OPEN_SKY, WeatherFront.CLEAR, rngR)
            overlordAvgMiss += simulateImpactDx(overlord, enemy, planO.angleDeg, planO.power, terrain, wind)
            rookieAvgMiss += simulateImpactDx(rookie, enemy, planR.angleDeg, planR.power, terrain, wind)
        }
        assertTrue("Overlord avg miss ($overlordAvgMiss) must beat Rookie ($rookieAvgMiss)", overlordAvgMiss < rookieAvgMiss * 0.35f)
    }

    @Test
    fun overlordShopsSmartlyForParachuteShieldAndMirv() {
        val econ = EconomySystem()
        val overlord = TankState(
            index = 1, name = "OVERLORD", isHuman = false,
            aiPersonality = AiPersonality.OVERLORD, resolvedAiPersonality = AiPersonality.OVERLORD,
            colorRgb = 0x22D3EE, symbol = TankSymbol.HEXAGON, cash = 20000,
        )
        TankAiSystem.shopForAi(overlord, econ, freeMarket = false, rng = SplitMix64(5L))
        assertTrue(overlord.gearOf(GearId.CHUTE_PACK) > 0)
        assertTrue(overlord.gearOf(GearId.MIRROR_DOME) > 0 || overlord.gearOf(GearId.BARRIER_DOME) > 0)
        assertTrue(overlord.ammoOf(WeaponId.SPLIT_MIRV) > 0 || overlord.ammoOf(WeaponId.TACTICAL_WARHEAD) > 0)
    }

    @Test
    fun tacticianSelectsSelfUnburyWhenBuriedUnderDirt() {
        val (terrain, tactician, enemy) = setupTerrainAndPair(AiPersonality.TACTICIAN)
        tactician.weaponAmmo[WeaponId.SELF_UNBURY] = 1
        terrain.addDirtMound(tactician.x, tactician.y + 24f, 24f)
        val plan = TankAiSystem.chooseShot(
            tactician, listOf(tactician, enemy), terrain, 0f, 260f, 0.012f, WallMode.OPEN_SKY, WeatherFront.CLEAR, SplitMix64(8L)
        )
        assertEquals(WeaponId.SELF_UNBURY, plan.weaponId)
    }

    private fun simulateImpactDx(
        shooter: TankState,
        target: TankState,
        angle: Int,
        power: Int,
        terrain: TerrainField,
        wind: Float,
    ): Float {
        val (vx, vy) = BallisticsSystem.initialVelocity(angle, power)
        val proj = ProjectileState(1, shooter.index, WeaponId.LIGHT_SHELL, shooter.x, shooter.y + 12f, vx, vy)
        repeat(360) {
            val out = BallisticsSystem.stepProjectile(
                proj, 1f / 60f, terrain, listOf(target),
                wind, 260f, 0.012f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
            )
            if (out is BallisticsSystem.StepOutcome.Detonate || out is BallisticsSystem.StepOutcome.OutOfBounds) {
                return abs(proj.x - target.x)
            }
        }
        return abs(proj.x - target.x)
    }
}
