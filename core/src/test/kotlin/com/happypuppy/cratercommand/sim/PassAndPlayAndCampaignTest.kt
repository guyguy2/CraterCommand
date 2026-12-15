package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassAndPlayAndCampaignTest {

    @Test
    fun all15CampaignStagesAnd5QuickPresetsInstantiateCleanly() {
        assertEquals(15, CampaignCatalog.stages.size)
        assertEquals(5, CampaignCatalog.quickPresets.size)
        val engine = CraterEngine()
        for (stage in CampaignCatalog.stages) {
            val cfg = CampaignCatalog.configForStage(stage.stageNumber)
            engine.startNewMatch(cfg)
            assertEquals(1 + stage.aiOpponents.size, engine.tanks.size)
            assertEquals(stage.biome, engine.terrain.currentBiome)
        }
        for (preset in CampaignCatalog.quickPresets) {
            engine.startNewMatch(preset.config)
            assertTrue(engine.tanks.size >= 2)
        }
    }

    @Test
    fun passAndPlayTriggersPrivacyCurtainBetweenHumanTurnsAndPreservesAcrossPause() {
        val engine = CraterEngine()
        val partyCfg = CampaignCatalog.quickPresets.first { it.id == "pass_party" }.config
        engine.startNewMatch(partyCfg)
        assertEquals(GamePhase.PASS_CURTAIN, engine.phase)

        engine.pause()
        assertEquals(GamePhase.PAUSED, engine.phase)
        engine.resume()
        assertEquals(GamePhase.PASS_CURTAIN, engine.phase)

        engine.dismissPassCurtain()
        assertEquals(GamePhase.PLAYING, engine.phase)

        // Fire P1 shot high and out / settle
        engine.setActiveAim(85, 900)
        assertTrue(engine.fireCurrentTank())
        repeat(420) { engine.stepFixed() }
        // Next human player should see privacy curtain (unless round ended)
        if (engine.tanks.count { it.alive } > 1) {
            assertEquals(GamePhase.PASS_CURTAIN, engine.phase)
        }
    }

    @Test
    fun singleHumanMatchSkipsPrivacyCurtain() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config)
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun simultaneousTurnModeQueuesBothHumansBeforeFiringVolley() {
        val engine = CraterEngine()
        val simCfg = CampaignCatalog.quickPresets.first { it.id == "pass_party" }.config.copy(
            turnMode = TurnMode.SIMULTANEOUS,
        )
        engine.startNewMatch(simCfg)
        engine.dismissPassCurtain()
        assertEquals(0, engine.activeTankIndex)

        engine.setActiveAim(45, 500)
        assertTrue(engine.fireCurrentTank())
        // Should still have 0 projectiles in flight while Player 2 sets aim
        assertTrue(engine.projectiles.isEmpty())
        assertEquals(1, engine.activeTankIndex)
        assertEquals(GamePhase.PASS_CURTAIN, engine.phase)

        engine.dismissPassCurtain()
        engine.setActiveAim(135, 500)
        assertTrue(engine.fireCurrentTank())
        // Both tanks fire simultaneously!
        assertEquals(2, engine.projectiles.size)
    }

    @Test
    fun campaignStarRatingAwards1To3StarsFairly() {
        val stage = CampaignCatalog.stage(1)
        val tank = TankState(
            index = 0, name = "C", isHuman = true,
            aiPersonality = AiPersonality.ROOKIE, resolvedAiPersonality = AiPersonality.ROOKIE,
            colorRgb = 0x22D3EE, symbol = TankSymbol.CHEVRON, hp = 30, cash = 8000, kills = 0,
        )
        assertEquals(0, CampaignCatalog.computeCampaignStars(stage, tank, wonMatch = false))
        assertEquals(1, CampaignCatalog.computeCampaignStars(stage, tank, wonMatch = true))

        tank.hp = 75
        assertEquals(2, CampaignCatalog.computeCampaignStars(stage, tank, wonMatch = true))

        tank.cash = stage.parCashTarget + 500
        assertEquals(3, CampaignCatalog.computeCampaignStars(stage, tank, wonMatch = true))
    }

    @Test
    fun supplyCrateCollectsViaTankDrivingWithFuel() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 88L))
        val p0 = engine.tanks[0]
        p0.gearCounts[GearId.DRIVE_FUEL] = 10
        val startCash = p0.cash
        engine.crates.add(
            SupplyCrate(
                id = 500, x = p0.x + 12f, y = p0.y,
                rewardCash = 1500, bonusWeapon = WeaponId.HEAVY_SHELL, bonusGear = null,
            )
        )
        assertTrue(engine.driveActiveTank(1))
        assertTrue(engine.driveActiveTank(1))
        assertTrue(engine.driveActiveTank(1))
        assertEquals(startCash + 1500, p0.cash)
        assertEquals(1, p0.ammoOf(WeaponId.HEAVY_SHELL))
        assertTrue(engine.crates.isEmpty())
    }

    @Test
    fun fixedStepAccumulatorClampsLargeDeltaTimeSafely() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config)
        engine.setActiveAim(60, 450)
        engine.fireCurrentTank()
        // Huge 5-second spike must be clamped to MAX_RAW_DT (0.05s -> 3 ticks)
        val beforeX = engine.projectiles.first().x
        engine.stepFrame(5.0f)
        val afterX = engine.projectiles.firstOrNull()?.x ?: beforeX
        assertTrue("Clamped frame step should advance smoothly, delta=${afterX - beforeX}", afterX - beforeX < 40f)
    }

    @Test
    fun fastForwardTogglesThrough1x2x3x() {
        val engine = CraterEngine()
        assertEquals(1, engine.fastForwardMultiplier)
        assertEquals(2, engine.toggleFastForward())
        assertEquals(3, engine.toggleFastForward())
        assertEquals(1, engine.toggleFastForward())
        assertFalse(engine.phase == GamePhase.PAUSED)
    }
}
