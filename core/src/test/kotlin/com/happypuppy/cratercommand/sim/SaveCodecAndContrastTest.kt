package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCodecAndContrastTest {

    @Test
    fun saveCodecRoundTripsScoresStarsAndSettings() {
        val original = SaveState(
            highScoresByMode = mapOf("BLITZ" to 4250, "CLASSIC" to 9800),
            campaignStars = mapOf(1 to 3, 2 to 2, 3 to 1),
            maxUnlockedStage = 4,
            soundEnabled = false,
            musicEnabled = true,
            hapticsEnabled = false,
            trajectoryPreview = false,
            ghostShotEnabled = true,
            autoFastForwardAi = false,
            reducedMotion = true,
            highContrastSymbols = true,
        )
        val encoded = CraterSaveCodec.encode(original)
        val decoded = CraterSaveCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun saveCodecRecoversSafelyFromNullEmptyOrCorruptPayloads() {
        val defaults = SaveState()
        assertEquals(defaults, CraterSaveCodec.decode(null))
        assertEquals(defaults, CraterSaveCodec.decode(""))
        assertEquals(defaults, CraterSaveCodec.decode("CORRUPT_HEADER\nmaxStage=abc\nscores=bad"))
        val partial = CraterSaveCodec.decode("CCSAVE1\nmaxStage=999\nstars=1:5,2:3\nsound=notbool")
        assertEquals(15, partial.maxUnlockedStage)
        assertEquals(3, partial.campaignStars[2])
        assertTrue(partial.soundEnabled)
    }

    @Test
    fun optionADarkPaletteMeetsWcagContrastFloors() {
        val bgCanvas = 0x0B1020
        val surfaceHud = 0x11182C
        val surfaceElevated = 0x18223D
        val textPrimary = 0xF8FAFC
        val textSecondary = 0x94A3B8
        val accentPrimary = 0x22D3EE
        val accentWarn = 0xF59E0B
        val accentDanger = 0xFB7185
        val accentSuccess = 0x34D399

        assertTrue(wcagContrastRatio(textPrimary, bgCanvas) >= 12.0)
        assertTrue(wcagContrastRatio(textPrimary, surfaceHud) >= 12.0)
        assertTrue(wcagContrastRatio(textSecondary, surfaceHud) >= 4.5)
        assertTrue(wcagContrastRatio(textSecondary, surfaceElevated) >= 4.5)

        for (accent in listOf(accentPrimary, accentWarn, accentDanger, accentSuccess)) {
            assertTrue("Accent ${accent.toString(16)} on HUD >= 4.5", wcagContrastRatio(accent, surfaceHud) >= 4.5)
            assertTrue("Accent ${accent.toString(16)} on canvas >= 4.5", wcagContrastRatio(accent, bgCanvas) >= 4.5)
        }
    }

    @Test
    fun allTankPlayerColorsMeetUiContrastAgainstDarkSky() {
        val bgCanvas = 0x0B1020
        for ((idx, color) in TANK_COLORS.withIndex()) {
            val ratio = wcagContrastRatio(color, bgCanvas)
            assertTrue("Tank slot $idx color contrast $ratio must be >= 4.5", ratio >= 4.5)
        }
    }

    @Test
    fun tankSymbolsCoverAllSixPlayerSlotsUniquely() {
        assertEquals(6, TankSymbol.entries.size)
        assertEquals(6, TANK_COLORS.size)
    }

    @Test
    fun splitMix64ProducesReproducibleSequencesAcrossReseeds() {
        val a = SplitMix64(1991L)
        val b = SplitMix64(1991L)
        repeat(20) {
            assertEquals(a.nextLong(), b.nextLong())
        }
    }

    @Test
    fun shopTabsCoverAllWeaponsAndGearWithNonEmptyLists() {
        val weaponTabs = OrdnanceCatalog.weapons.map { it.tab }.toSet()
        assertTrue(weaponTabs.contains(ShopTab.ARTILLERY))
        assertTrue(weaponTabs.contains(ShopTab.CLUSTER_ROLL))
        assertTrue(weaponTabs.contains(ShopTab.EARTH_ENG))
        assertTrue(weaponTabs.contains(ShopTab.ENERGY_RECON))
        assertEquals(10, OrdnanceCatalog.gear.size)
    }

    @Test
    fun roundSummaryAndArmoryTransitionsAdvanceRoundAndPreserveCarryoverInventory() {
        val engine = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(totalRounds = 2, seed = 10L)
        engine.startNewMatch(cfg)
        engine.tanks[0].weaponAmmo[WeaponId.HEAVY_SHELL] = 3
        // Eliminate tank 1 to finish round 1
        engine.tanks[1].hp = 0
        engine.setActiveAim(45, 300)
        engine.fireCurrentTank()
        repeat(300) { engine.stepFixed() }
        assertEquals(GamePhase.ROUND_SUMMARY, engine.phase)

        engine.openArmoryFromRoundSummary()
        assertEquals(GamePhase.ARMORY_SHOP, engine.phase)
        assertEquals(3, engine.tanks[0].ammoOf(WeaponId.HEAVY_SHELL))

        engine.finishArmoryForCurrentHuman()
        assertEquals(2, engine.currentRound)
        assertEquals(3, engine.tanks[0].ammoOf(WeaponId.HEAVY_SHELL))
    }

    @Test
    fun spanBridgeProjectileDeploysGirderOnImpact() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 15L))
        val p0 = engine.tanks[0]
        p0.weaponAmmo[WeaponId.SPAN_BRIDGE] = 1
        p0.selectedWeapon = WeaponId.SPAN_BRIDGE
        engine.setActiveAim(55, 450)
        engine.fireCurrentTank()
        val beforeBridge = engine.terrain.countMaterial(TerrainField.MAT_BRIDGE)
        repeat(300) { engine.stepFixed() }
        val afterBridge = engine.terrain.countMaterial(TerrainField.MAT_BRIDGE)
        assertTrue("Span Bridge projectile should add bridge cells", afterBridge > beforeBridge)
    }
}
