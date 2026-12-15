package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomyAndShopTest {

    private fun tankWithCash(cash: Int): TankState = TankState(
        index = 0, name = "Tester", isHuman = true,
        aiPersonality = AiPersonality.ROOKIE, resolvedAiPersonality = AiPersonality.ROOKIE,
        colorRgb = 0x22D3EE, symbol = TankSymbol.CHEVRON, cash = cash,
    )

    @Test
    fun damageAndKillRewardsComputeCorrectly() {
        val econ = EconomySystem()
        val attacker = tankWithCash(1000)
        econ.awardDamageCash(attacker, hullDmg = 40, shieldDmg = 20)
        // 40*45 + 20*65 = 1800 + 1300 = 3100
        assertEquals(4100, attacker.cash)
        assertEquals(60, attacker.damageDealt)

        econ.awardKillBounty(attacker)
        assertEquals(6600, attacker.cash)
        assertEquals(1, attacker.kills)
    }

    @Test
    fun roundEndCompoundsInterestAndAddsSurvivalAndWinBonuses() {
        val econ = EconomySystem()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(interestRate = 0.05f, freeMarketEnabled = false)
        val winner = tankWithCash(10000).apply { hp = 80 }
        val loser = tankWithCash(2000).copy(index = 1, hp = 0)
        econ.endRoundEconomy(listOf(winner, loser), winnerIndex = 0, config = cfg)
        // winner: 10000 + 3000 (survival) + 1500 (win) = 14500 * 1.05 = 15225
        assertEquals(15225, winner.cash)
        // loser: 2000 * 1.05 = 2100
        assertEquals(2100, loser.cash)
    }

    @Test
    fun freeMarketShiftsPricesUpOnDemandAndDownOnUnusedItems() {
        val econ = EconomySystem()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(freeMarketEnabled = true)
        val buyer = tankWithCash(20000)
        val baseHeavy = econ.priceOf(WeaponId.HEAVY_SHELL, freeMarket = true)
        val baseNuke = econ.priceOf(WeaponId.MEGATON_CORE, freeMarket = true)

        assertTrue(econ.buyWeapon(buyer, WeaponId.HEAVY_SHELL, freeMarket = true))
        assertTrue(econ.buyWeapon(buyer, WeaponId.HEAVY_SHELL, freeMarket = true))
        econ.endRoundEconomy(listOf(buyer), 0, cfg)

        val nextHeavy = econ.priceOf(WeaponId.HEAVY_SHELL, freeMarket = true)
        val nextNuke = econ.priceOf(WeaponId.MEGATON_CORE, freeMarket = true)
        assertTrue("Bought weapon price should increase ($nextHeavy > $baseHeavy)", nextHeavy > baseHeavy)
        assertTrue("Unbought weapon price should decrease ($nextNuke < $baseNuke)", nextNuke < baseNuke)
    }

    @Test
    fun scoringModesDistinguishStandardSurvivorAndNetWorth() {
        val econ = EconomySystem()
        val t = tankWithCash(5000).apply {
            damageDealt = 100
            kills = 2
            roundWins = 1
            weaponAmmo[WeaponId.HEAVY_SHELL] = 5 // worth 1200
        }
        val prices = econ.currentPriceMap(false)
        assertEquals(100 * 2 + 2 * 500 + 300, econ.computeScore(t, ScoringMode.STANDARD, prices))
        assertEquals(2 * 600 + 1000, econ.computeScore(t, ScoringMode.SURVIVOR, prices))
        assertEquals(6200, econ.computeScore(t, ScoringMode.NET_WORTH, prices))
    }

    @Test
    fun autoEquipRespectsBudgetAndEquipsBalancedLoadout() {
        val econ = EconomySystem()
        val rich = tankWithCash(16000)
        val bought = econ.autoEquip(rich, freeMarket = false)
        assertTrue(bought >= 4)
        assertTrue(rich.cash >= 0)
        assertTrue(rich.gearOf(GearId.CHUTE_PACK) > 0)
        assertTrue(rich.ammoOf(WeaponId.SPLIT_MIRV) > 0)

        val broke = tankWithCash(200)
        assertEquals(0, econ.autoEquip(broke, freeMarket = false))
        assertEquals(200, broke.cash)
    }

    @Test
    fun insufficientFundsPreventsPurchaseCleanly() {
        val econ = EconomySystem()
        val poor = tankWithCash(500)
        assertFalse(econ.buyWeapon(poor, WeaponId.MEGATON_CORE, freeMarket = false))
        assertEquals(500, poor.cash)
        assertEquals(0, poor.ammoOf(WeaponId.MEGATON_CORE))
    }

    @Test
    fun powerCellIncreasesMaxPowerCap() {
        val econ = EconomySystem()
        val t = tankWithCash(5000).apply { hp = 50 } // normal maxAllowedPower = 500
        assertEquals(500, t.maxAllowedPower)
        assertTrue(econ.buyGear(t, GearId.POWER_CELL, false))
        assertEquals(520, t.maxAllowedPower)
    }

    @Test
    fun currencyFormattingIncludesCommas() {
        assertEquals("$0", formatCurrency(0))
        assertEquals("$1,200", formatCurrency(1200))
        assertEquals("$15,000", formatCurrency(15000))
    }
}
