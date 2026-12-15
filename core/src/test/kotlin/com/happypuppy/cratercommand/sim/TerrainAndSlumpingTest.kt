package com.happypuppy.cratercommand.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerrainAndSlumpingTest {

    @Test
    fun allFiveBiomesGeneratePlayableElevationAndDistinctSpawns() {
        val terrain = TerrainField()
        val rng = SplitMix64(101L)
        for (biome in Biome.entries) {
            terrain.generate(biome, rng)
            for (gx in 0 until TerrainField.GRID_W step 16) {
                val h = terrain.surfaceCellY(gx)
                assertTrue(
                    "Biome $biome height $h out of bounds",
                    h in TerrainField.MIN_HEIGHT_CELL..TerrainField.MAX_HEIGHT_CELL + 4,
                )
            }
            val spawns = terrain.computeTankSpawns(4, rng)
            assertEquals(4, spawns.size)
            for (i in 0 until spawns.size - 1) {
                assertTrue("Spawns too close in $biome", spawns[i + 1].first - spawns[i].first > 120f)
            }
        }
    }

    @Test
    fun craterCarvingReducesTerrainMassAndMarksDirtyRect() {
        val terrain = TerrainField()
        terrain.generate(Biome.ALPINE, SplitMix64(7L))
        terrain.clearDirty()
        val before = terrain.countSlumpableDirt() + terrain.countMaterial(TerrainField.MAT_BEDROCK)
        val cy = terrain.surfaceWorldY(640f) - 10f
        val removed = terrain.carveCrater(640f, cy, 40f, vaporizeBedrock = true)
        val after = terrain.countSlumpableDirt() + terrain.countMaterial(TerrainField.MAT_BEDROCK)
        assertTrue(removed > 0)
        assertTrue(after < before)
        assertTrue(terrain.dirty)
    }

    @Test
    fun bedrockResistsLightBlastRimWhileVaporizedByHeavyBlast() {
        val terrain = TerrainField()
        for (gx in 100..140) {
            for (gy in 20..60) {
                terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
            }
        }
        val before = terrain.countMaterial(TerrainField.MAT_BEDROCK)
        val lightRemoved = terrain.carveCrater(240f, 80f, 22f, vaporizeBedrock = false)
        val afterLight = terrain.countMaterial(TerrainField.MAT_BEDROCK)
        assertTrue("Light blast only cracks core of bedrock", lightRemoved < 120)
        assertEquals(before - lightRemoved, afterLight)

        val heavyRemoved = terrain.carveCrater(240f, 80f, 38f, vaporizeBedrock = true)
        assertTrue("Heavy blast vaporizes full radius of bedrock", heavyRemoved > 400)
    }

    @Test
    fun fallingDirtSlumpingConservesCellCountsAndSettlesOverhangs() {
        val terrain = TerrainField()
        // Solid bedrock floor at gy=0..9
        for (gx in 40..60) {
            for (gy in 0..9) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
            // Floating topsoil/subsoil shelf at gy=30..39 leaving air gap at gy=10..29
            for (gy in 30..39) terrain.setCell(gx, gy, if (gy >= 37) TerrainField.MAT_TOPSOIL else TerrainField.MAT_SUBSOIL)
        }
        val initialDirt = terrain.countSlumpableDirt()
        terrain.markSlumpColumns(40, 60)

        var ticks = 0
        while (terrain.hasActiveSlump && ticks < 200) {
            terrain.stepFallingDirt(cellsPerTick = 2)
            ticks++
        }
        assertFalse("Slump should complete within 200 ticks", terrain.hasActiveSlump)
        assertEquals("Falling dirt must conserve 100% of topsoil+subsoil cells", initialDirt, terrain.countSlumpableDirt())
        // Bottom of fallen dirt must now rest directly on bedrock at gy=10
        assertEquals(TerrainField.MAT_SUBSOIL, terrain.getCell(50, 10))
        assertEquals(TerrainField.MAT_EMPTY, terrain.getCell(50, 35))
    }

    @Test
    fun tankFallingOver28UnitsTakesDamageUnlessParachuteDeploys() {
        val engineNoChute = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(seed = 55L, fallingDirtEnabled = true)
        engineNoChute.startNewMatch(cfg)
        val tankA = engineNoChute.tanks[0]
        // Carve deep pit directly beneath tankA
        engineNoChute.terrain.carveCrater(tankA.x, tankA.y - 44f, 44f, vaporizeBedrock = true)
        val startHp = tankA.hp
        repeat(150) { engineNoChute.stepFixed() }
        assertTrue("Tank falling > 28u without parachute must take fall damage (hp=${tankA.hp})", tankA.hp < startHp)

        val engineWithChute = CraterEngine()
        engineWithChute.startNewMatch(cfg)
        val tankB = engineWithChute.tanks[0]
        tankB.gearCounts[GearId.CHUTE_PACK] = 1
        engineWithChute.terrain.carveCrater(tankB.x, tankB.y - 44f, 44f, vaporizeBedrock = true)
        val events = mutableListOf<SimEvent>()
        repeat(180) { engineWithChute.stepFixed() }
        engineWithChute.drainEvents(events)
        assertEquals("Parachute must prevent all fall damage", 100, tankB.hp)
        assertEquals(0, tankB.gearOf(GearId.CHUTE_PACK))
        assertTrue(events.any { it is SimEvent.ParachuteOpen })
    }

    @Test
    fun spanBridgeDeploysSolidGirderSupportingTankAboveCanyon() {
        val terrain = TerrainField()
        // Canyon cliffs on left and right, empty gap at x=600..680
        for (gx in 260..300) {
            for (gy in 0..80) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        for (gx in 340..380) {
            for (gy in 0..80) terrain.setCell(gx, gy, TerrainField.MAT_BEDROCK)
        }
        assertEquals(0f, terrain.supportYUnderTank(640f, 162f), 0.1f)

        val placed = terrain.deployBridge(640f, 160f, halfWidthWorld = 48f)
        assertTrue(placed > 40)
        val support = terrain.supportYUnderTank(640f, 164f)
        assertTrue("Bridge must support tank around y=160, got $support", support in 158f..164f)
    }

    @Test
    fun buriedAmmoCacheTriggersChainExplosionWhenBreached() {
        val engine = CraterEngine()
        val cfg = CampaignCatalog.quickPresets[0].config.copy(seed = 99L)
        engine.startNewMatch(cfg)
        // Place a cache near enemy tank and carve it with a shot
        val target = engine.tanks[1]
        val cx = (target.x / TerrainField.CELL_SIZE).toInt()
        val cy = ((target.y - 6f) / TerrainField.CELL_SIZE).toInt().coerceAtLeast(5)
        engine.terrain.setCell(cx, cy, TerrainField.MAT_CACHE)

        val caches = mutableListOf<Pair<Float, Float>>()
        engine.terrain.carveCrater(target.x, target.y - 6f, 12f, vaporizeBedrock = true, breachedCaches = caches)
        assertEquals(1, caches.size)
    }
}
