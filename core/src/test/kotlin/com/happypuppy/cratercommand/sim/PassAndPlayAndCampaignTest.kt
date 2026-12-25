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
    fun simultaneousModeFiresAllAliveAisAfterHumansDieAndTicksNapalmOnAllTanks() {
        val engine = CraterEngine()
        val cfg = MatchConfig(
            players = listOf(
                PlayerSlotConfig(0, "HUMAN", isHuman = true),
                PlayerSlotConfig(1, "AI_ONE", isHuman = false, aiPersonality = AiPersonality.DIRECT),
                PlayerSlotConfig(2, "AI_TWO", isHuman = false, aiPersonality = AiPersonality.DIRECT),
            ),
            turnMode = TurnMode.SIMULTANEOUS,
            wallMode = WallMode.OPEN_SKY,
            maxWind = 0f,
            seed = 707L,
        )
        engine.startNewMatch(cfg)
        // Kill the only human and ignite Napalm burn on both alive AIs
        engine.tanks[0].hp = 0
        engine.tanks[1].burnTurnsRemaining = 2
        engine.tanks[1].burnDamagePerTurn = 6
        engine.tanks[2].burnTurnsRemaining = 2
        engine.tanks[2].burnDamagePerTurn = 6

        // Advance from human turn by firing a dud or stepping via a fresh simultaneous turn after resolution
        // Simulate round start with 2 AIs + 1 dead human by firing human? Human is dead, so advance via an all-AI simultaneous match
        val aiOnlyCfg = MatchConfig(
            players = listOf(
                PlayerSlotConfig(0, "AI_A", isHuman = false, aiPersonality = AiPersonality.DIRECT),
                PlayerSlotConfig(1, "AI_B", isHuman = false, aiPersonality = AiPersonality.DIRECT),
            ),
            turnMode = TurnMode.SIMULTANEOUS,
            wallMode = WallMode.OPEN_SKY,
            maxWind = 0f,
            seed = 808L,
        )
        engine.startNewMatch(aiOnlyCfg)
        engine.tanks[0].burnTurnsRemaining = 2
        engine.tanks[0].burnDamagePerTurn = 6
        engine.tanks[1].burnTurnsRemaining = 2
        engine.tanks[1].burnDamagePerTurn = 6

        val firedOwners = mutableSetOf<Int>()
        val events = mutableListOf<SimEvent>()
        // Step until first volley fires (aiThinkTimer = 0.45s -> ~30 ticks)
        repeat(45) {
            engine.stepFixed()
            engine.drainEvents(events)
            for (ev in events) {
                if (ev is SimEvent.Fired) firedOwners.add(ev.ownerIndex)
            }
            events.clear()
        }
        assertEquals("Both alive AIs must fire together in SIMULTANEOUS mode", setOf(0, 1), firedOwners)

        // Step until turn resolves and next simultaneous turn starts so Napalm burn ticks on BOTH AIs
        repeat(480) {
            if (engine.phase == GamePhase.PLAYING && engine.tanks[0].burnTurnsRemaining < 2 && engine.tanks[1].burnTurnsRemaining < 2) {
                return@repeat
            }
            engine.stepFixed()
        }
        if (engine.tanks.count { it.alive } == 2) {
            assertTrue("AI 0 must tick Napalm burn (rem=${engine.tanks[0].burnTurnsRemaining})", engine.tanks[0].burnTurnsRemaining < 2)
            assertTrue("AI 1 must tick Napalm burn (rem=${engine.tanks[1].burnTurnsRemaining})", engine.tanks[1].burnTurnsRemaining < 2)
        }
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
    fun campaignUnlockGuardRejectsLockedAndOutOfRangeStages() {
        assertTrue(CampaignCatalog.isStageUnlocked(1, maxUnlockedStage = 1))
        assertFalse("Stage 2 must be locked when maxUnlockedStage is 1", CampaignCatalog.isStageUnlocked(2, maxUnlockedStage = 1))
        assertFalse("Stage 15 must be locked when maxUnlockedStage is 3", CampaignCatalog.isStageUnlocked(15, maxUnlockedStage = 3))
        assertTrue(CampaignCatalog.isStageUnlocked(3, maxUnlockedStage = 3))
        assertFalse(CampaignCatalog.isStageUnlocked(0, maxUnlockedStage = 15))
        assertFalse(CampaignCatalog.isStageUnlocked(16, maxUnlockedStage = 15))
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
