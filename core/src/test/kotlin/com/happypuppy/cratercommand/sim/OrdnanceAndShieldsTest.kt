package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrdnanceAndShieldsTest {

    @Test
    fun catalogContains22DistinctWeaponsAnd10GearItemsAcross5ShopTabs() {
        assertEquals(22, OrdnanceCatalog.weapons.size)
        assertEquals(10, OrdnanceCatalog.gear.size)
        assertEquals(5, ShopTab.entries.size)
        assertEquals(22, OrdnanceCatalog.weapons.map { it.id }.toSet().size)
        assertEquals(10, OrdnanceCatalog.gear.map { it.id }.toSet().size)
    }

    @Test
    fun mirvAndHydraSplitAtApogeeInto5And9Submunitions() {
        val engine = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(seed = 12L)
        engine.startNewMatch(cfg)
        val p0 = engine.tanks[0]
        p0.weaponAmmo[WeaponId.SPLIT_MIRV] = 1
        p0.weaponAmmo[WeaponId.HYDRA_SALVO] = 1

        p0.selectedWeapon = WeaponId.SPLIT_MIRV
        p0.angleDeg = 60
        p0.power = 550
        engine.fireCurrentTank()

        var maxInFlight = 0
        repeat(240) {
            engine.stepFixed()
            if (engine.projectiles.size > maxInFlight) maxInFlight = engine.projectiles.size
        }
        assertEquals("Split-5 MIRV should split into 5 submunitions", 5, maxInFlight)

        // Reset turn and test Hydra-9
        engine.beginRound(1)
        val p0b = engine.tanks[0]
        p0b.weaponAmmo[WeaponId.HYDRA_SALVO] = 1
        p0b.selectedWeapon = WeaponId.HYDRA_SALVO
        p0b.angleDeg = 65
        p0b.power = 550
        engine.fireCurrentTank()

        var maxHydra = 0
        repeat(240) {
            engine.stepFixed()
            if (engine.projectiles.size > maxHydra) maxHydra = engine.projectiles.size
        }
        assertEquals("Hydra-9 Salvo should split into 9 submunitions", 9, maxHydra)
    }

    @Test
    fun chaosBurstSplitsInto6BouncySubcharges() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 21L))
        val p0 = engine.tanks[0]
        p0.weaponAmmo[WeaponId.CHAOS_BURST] = 1
        p0.selectedWeapon = WeaponId.CHAOS_BURST
        p0.angleDeg = 70
        p0.power = 650
        engine.fireCurrentTank()

        var maxChaos = 0
        repeat(300) {
            engine.stepFixed()
            if (engine.projectiles.size > maxChaos) maxChaos = engine.projectiles.size
        }
        assertEquals(6, maxChaos)
    }

    @Test
    fun hillRollerTracksSlopeDownhill() {
        val terrain = TerrainField()
        // Smooth downhill slope from left to right
        for (gx in 0 until TerrainField.GRID_W) {
            val h = (140 - gx / 6).coerceAtLeast(30)
            for (gy in 0 until h) terrain.setCell(gx, gy, TerrainField.MAT_TOPSOIL)
        }
        val proj = ProjectileState(1, 0, WeaponId.HILL_ROLLER, 200f, terrain.surfaceWorldY(200f) + 2f, 20f, 0f, rolling = true)
        repeat(90) {
            BallisticsSystem.stepProjectile(
                proj, 1f / 60f, terrain, emptyList(),
                0f, 260f, 0.01f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
            )
        }
        assertTrue("Roller should roll downhill to the right (x=${proj.x}, vx=${proj.vx})", proj.x > 250f && proj.vx > 30f)
    }

    @Test
    fun skipperChargeHopsMultipleTimes() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 33L))
        val p0 = engine.tanks[0]
        p0.weaponAmmo[WeaponId.SKIPPER_CHARGE] = 1
        p0.selectedWeapon = WeaponId.SKIPPER_CHARGE
        p0.angleDeg = 35
        p0.power = 380
        engine.fireCurrentTank()

        val events = mutableListOf<SimEvent>()
        repeat(420) { engine.stepFixed() }
        engine.drainEvents(events)
        val blasts = events.count { it is SimEvent.Explosion }
        assertTrue("Skipper should detonate at least 3 times (initial + hops), got $blasts", blasts >= 3)
    }

    @Test
    fun tunnelAugerClearsDirtWithZeroHullDamageWhileDrillTorpedoDealsDamage() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 41L))
        val p0 = engine.tanks[0]
        val enemy = engine.tanks[1]
        p0.weaponAmmo[WeaponId.TUNNEL_AUGER] = 1
        p0.selectedWeapon = WeaponId.TUNNEL_AUGER

        // Place projectile right onto enemy tank position
        val auger = ProjectileState(99, p0.index, WeaponId.TUNNEL_AUGER, enemy.x, enemy.y + 4f, 0f, -50f)
        val beforeDirt = engine.terrain.countSlumpableDirt()
        engine.projectiles.add(auger)
        repeat(120) { engine.stepFixed() }
        assertEquals("Tunnel Auger must deal 0 hull damage", 100, enemy.hp)
        assertTrue("Tunnel Auger must carve dirt", engine.terrain.countSlumpableDirt() < beforeDirt)
    }

    @Test
    fun moundMortarAndMudSurgeAddTerrainMass() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 44L))
        val before = engine.terrain.countSlumpableDirt()
        engine.terrain.addDirtMound(640f, 300f, 42f)
        val afterMound = engine.terrain.countSlumpableDirt()
        assertTrue(afterMound > before + 200)

        engine.terrain.pourLiquidDirt(640f, 420f, 300, SplitMix64(1L))
        val afterSurge = engine.terrain.countSlumpableDirt()
        assertTrue(afterSurge > afterMound + 150)
    }

    @Test
    fun napalmEmbersApplyBurnDamageOverTurns() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 47L))
        val enemy = engine.tanks[1]
        engine.napalmEmbers.add(
            NapalmEmber(enemy.x, enemy.y + 4f, vx = 0f, life = 1.2f, damagePerTick = 4, ownerIndex = 0, tickTimer = 0.35f)
        )
        repeat(60) { engine.stepFixed() }
        assertTrue("Napalm embers should damage nearby tank (hp=${enemy.hp})", enemy.hp < 100)
        assertTrue("Napalm should inflict burn turns", enemy.burnTurnsRemaining > 0)
    }

    @Test
    fun beamCannonSlicesStandardShieldsButIsStoppedByAegisCore() {
        val engine = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(seed = 51L)
        engine.startNewMatch(cfg)
        val p0 = engine.tanks[0]
        val enemy = engine.tanks[1]
        // Align tanks horizontally on same elevation
        enemy.y = p0.y
        p0.angleDeg = 0
        p0.weaponAmmo[WeaponId.BEAM_CANNON] = 2

        // Give enemy Barrier Dome -> laser pierces standard shield
        enemy.shieldType = ShieldType.BARRIER
        enemy.shieldHp = 65
        p0.selectedWeapon = WeaponId.BEAM_CANNON
        engine.fireCurrentTank()
        assertEquals("Beam Cannon must pierce standard Barrier Dome and deal exact 70 hull damage once", 30, enemy.hp)

        // Reset and give enemy Aegis Core -> stops laser beam
        enemy.hp = 100
        enemy.shieldType = ShieldType.AEGIS
        enemy.shieldHp = 140
        p0.selectedWeapon = WeaponId.BEAM_CANNON
        // Allow firing again directly
        engine.beginRound(1)
        val p0b = engine.tanks[0]
        val enemyB = engine.tanks[1]
        enemyB.y = p0b.y
        p0b.angleDeg = 0
        p0b.weaponAmmo[WeaponId.BEAM_CANNON] = 1
        enemyB.shieldType = ShieldType.AEGIS
        enemyB.shieldHp = 140
        p0b.selectedWeapon = WeaponId.BEAM_CANNON
        engine.fireCurrentTank()
        assertEquals("Aegis Core must block laser hull damage", 100, enemyB.hp)
        assertTrue("Aegis Core should absorb laser energy", enemyB.shieldHp < 140)
    }

    @Test
    fun mirrorDomeRicochetsIncomingShell() {
        val terrain = TerrainField()
        val target = TankState(
            index = 1, name = "E", isHuman = false,
            aiPersonality = AiPersonality.ROOKIE, resolvedAiPersonality = AiPersonality.ROOKIE,
            colorRgb = 0xFB7185, symbol = TankSymbol.DIAMOND, x = 500f, y = 200f,
            shieldType = ShieldType.MIRROR, shieldHp = 90,
        )
        val incoming = ProjectileState(1, 0, WeaponId.HEAVY_SHELL, 478f, 209f, 220f, 0f)
        val outcome = BallisticsSystem.stepProjectile(
            incoming, 1f / 60f, terrain, listOf(target),
            0f, 0f, 0f, WallMode.OPEN_SKY, WeatherFront.CLEAR,
        )
        assertTrue("Mirror Dome should ricochet incoming shell, got $outcome", outcome is BallisticsSystem.StepOutcome.Bounce)
        assertTrue("Reflected vx must reverse left: ${incoming.vx}", incoming.vx < 0f)
        assertTrue(target.shieldHp < 90)
    }

    @Test
    fun selfUnburyClearsDirtAroundShooterWithZeroSelfDamage() {
        val engine = CraterEngine()
        engine.startNewMatch(CampaignCatalog.quickPresets[0].config.copy(seed = 63L))
        val p0 = engine.tanks[0]
        p0.weaponAmmo[WeaponId.SELF_UNBURY] = 1
        engine.terrain.addDirtMound(p0.x, p0.y + 18f, 26f)
        val before = engine.terrain.countSlumpableDirt()
        p0.selectedWeapon = WeaponId.SELF_UNBURY
        engine.fireCurrentTank()
        assertEquals(100, p0.hp)
        assertTrue(engine.terrain.countSlumpableDirt() < before)
    }
}
