package com.happypuppy.cratercommand.sim

import kotlin.math.roundToInt

/**
 * Pure-Kotlin economy, pricing, Free Market supply/demand, scoring, and Auto-Equip logic.
 */
class EconomySystem {
    val marketMultipliers: MutableMap<String, Float> = mutableMapOf()
    private val purchaseCountsThisRound: MutableMap<String, Int> = mutableMapOf()

    fun reset() {
        marketMultipliers.clear()
        purchaseCountsThisRound.clear()
    }

    fun priceOf(weapon: WeaponId, freeMarket: Boolean): Int {
        val base = OrdnanceCatalog.weapon(weapon).basePrice
        if (!freeMarket || base == 0) return base
        val mult = marketMultipliers[weapon.name] ?: 1.0f
        return ((base * mult) / 50f).roundToInt() * 50
    }

    fun priceOf(gear: GearId, freeMarket: Boolean): Int {
        val base = OrdnanceCatalog.gear(gear).basePrice
        if (!freeMarket) return base
        val mult = marketMultipliers[gear.name] ?: 1.0f
        return ((base * mult) / 50f).roundToInt() * 50
    }

    fun currentPriceMap(freeMarket: Boolean): Map<String, Int> {
        val map = HashMap<String, Int>(32)
        for (w in OrdnanceCatalog.weapons) map[w.id.name] = priceOf(w.id, freeMarket)
        for (g in OrdnanceCatalog.gear) map[g.id.name] = priceOf(g.id, freeMarket)
        return map
    }

    fun buyWeapon(tank: TankState, weapon: WeaponId, freeMarket: Boolean): Boolean {
        val spec = OrdnanceCatalog.weapon(weapon)
        if (spec.infinite) return true
        val price = priceOf(weapon, freeMarket)
        if (tank.cash < price) return false
        tank.cash -= price
        tank.weaponAmmo[weapon] = (tank.weaponAmmo[weapon] ?: 0) + spec.packCount
        purchaseCountsThisRound[weapon.name] = (purchaseCountsThisRound[weapon.name] ?: 0) + 1
        if (tank.selectedWeapon == WeaponId.LIGHT_SHELL) {
            tank.selectedWeapon = weapon
        }
        return true
    }

    fun buyGear(tank: TankState, gear: GearId, freeMarket: Boolean): Boolean {
        val spec = OrdnanceCatalog.gear(gear)
        val price = priceOf(gear, freeMarket)
        if (tank.cash < price) return false
        tank.cash -= price
        tank.gearCounts[gear] = (tank.gearCounts[gear] ?: 0) + spec.packCount
        purchaseCountsThisRound[gear.name] = (purchaseCountsThisRound[gear.name] ?: 0) + 1
        if (gear == GearId.POWER_CELL) {
            tank.maxPowerBonus = (tank.maxPowerBonus + 20).coerceAtMost(200)
        }
        return true
    }

    /**
     * One-tap tactical loadout purchasing balanced ordnance and defense within cash budget.
     */
    fun autoEquip(tank: TankState, freeMarket: Boolean): Int {
        var bought = 0
        if (tank.gearOf(GearId.CHUTE_PACK) == 0 && buyGear(tank, GearId.CHUTE_PACK, freeMarket)) bought++
        if (tank.gearOf(GearId.BARRIER_DOME) == 0 && tank.gearOf(GearId.MIRROR_DOME) == 0) {
            if (tank.cash >= priceOf(GearId.MIRROR_DOME, freeMarket) + 3000) {
                if (buyGear(tank, GearId.MIRROR_DOME, freeMarket)) bought++
            } else if (buyGear(tank, GearId.BARRIER_DOME, freeMarket)) {
                bought++
            }
        }
        if (tank.ammoOf(WeaponId.SPLIT_MIRV) == 0 && buyWeapon(tank, WeaponId.SPLIT_MIRV, freeMarket)) bought++
        if (tank.ammoOf(WeaponId.TACTICAL_WARHEAD) == 0 && buyWeapon(tank, WeaponId.TACTICAL_WARHEAD, freeMarket)) bought++
        if (tank.ammoOf(WeaponId.DRILL_TORPEDO) == 0 && buyWeapon(tank, WeaponId.DRILL_TORPEDO, freeMarket)) bought++
        if (tank.ammoOf(WeaponId.HEAVY_SHELL) < 5 && buyWeapon(tank, WeaponId.HEAVY_SHELL, freeMarket)) bought++
        if (tank.ammoOf(WeaponId.SPAN_BRIDGE) == 0 && tank.cash >= 4000 && buyWeapon(tank, WeaponId.SPAN_BRIDGE, freeMarket)) bought++
        if (tank.gearOf(GearId.DRIVE_FUEL) < 5 && buyGear(tank, GearId.DRIVE_FUEL, freeMarket)) bought++

        // Auto-select strongest offensive ordnance in inventory
        val priority = listOf(
            WeaponId.SPLIT_MIRV,
            WeaponId.TACTICAL_WARHEAD,
            WeaponId.HEAVY_SHELL,
            WeaponId.LIGHT_SHELL,
        )
        for (w in priority) {
            if (tank.ammoOf(w) > 0) {
                tank.selectedWeapon = w
                break
            }
        }
        return bought
    }

    fun awardDamageCash(attacker: TankState, hullDmg: Int, shieldDmg: Int) {
        attacker.cash += hullDmg * CASH_PER_HULL_DMG + shieldDmg * CASH_PER_SHIELD_DMG
        attacker.damageDealt += hullDmg + shieldDmg
    }

    fun awardKillBounty(killer: TankState) {
        killer.kills++
        killer.cash += KILL_BOUNTY
    }

    fun endRoundEconomy(
        tanks: List<TankState>,
        winnerIndex: Int,
        config: MatchConfig,
    ) {
        for (tank in tanks) {
            if (tank.alive) {
                tank.cash += SURVIVAL_BONUS
            }
            if (tank.index == winnerIndex) {
                tank.roundWins++
                tank.cash += ROUND_WIN_BONUS
            }
            // Compound interest on unspent cash
            val interest = (tank.cash * config.interestRate).roundToInt().coerceAtLeast(0)
            tank.cash += interest
        }

        val priceMap = currentPriceMap(config.freeMarketEnabled)
        for (tank in tanks) {
            tank.score = computeScore(tank, config.scoringMode, priceMap)
        }

        if (config.freeMarketEnabled) {
            updateFreeMarketMultipliers()
        }
        purchaseCountsThisRound.clear()
    }

    fun computeScore(
        tank: TankState,
        mode: ScoringMode,
        marketPrices: Map<String, Int>,
    ): Int = when (mode) {
        ScoringMode.STANDARD -> tank.damageDealt * 2 + tank.kills * 500 + tank.roundWins * 300
        ScoringMode.SURVIVOR -> tank.kills * 600 + tank.roundWins * 1000
        ScoringMode.NET_WORTH -> tank.netWorth(marketPrices)
    }

    private fun updateFreeMarketMultipliers() {
        for (w in OrdnanceCatalog.weapons) {
            if (w.infinite) continue
            val key = w.id.name
            val bought = purchaseCountsThisRound[key] ?: 0
            val cur = marketMultipliers[key] ?: 1.0f
            val next = if (bought > 0) {
                (cur + bought * 0.08f).coerceIn(0.65f, 1.60f)
            } else {
                (cur - 0.05f).coerceIn(0.65f, 1.60f)
            }
            marketMultipliers[key] = next
        }
        for (g in OrdnanceCatalog.gear) {
            val key = g.id.name
            val bought = purchaseCountsThisRound[key] ?: 0
            val cur = marketMultipliers[key] ?: 1.0f
            val next = if (bought > 0) {
                (cur + bought * 0.08f).coerceIn(0.65f, 1.60f)
            } else {
                (cur - 0.05f).coerceIn(0.65f, 1.60f)
            }
            marketMultipliers[key] = next
        }
    }

    companion object {
        const val CASH_PER_HULL_DMG = 45
        const val CASH_PER_SHIELD_DMG = 65
        const val KILL_BOUNTY = 2_500
        const val SURVIVAL_BONUS = 3_000
        const val ROUND_WIN_BONUS = 1_500
    }
}
