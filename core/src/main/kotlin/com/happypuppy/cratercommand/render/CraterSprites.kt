package com.happypuppy.cratercommand.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.happypuppy.cratercommand.sim.Biome
import com.happypuppy.cratercommand.sim.GearId
import com.happypuppy.cratercommand.sim.OrdnanceCatalog
import com.happypuppy.cratercommand.sim.WeaponId

/**
 * Centralized sprite & backdrop loader with guaranteed dispose() cleanup.
 */
class CraterSprites {
    private val textures = HashMap<String, Texture>(48)

    val happyPuppyLogo: Texture? = loadOptional("images/happy_puppy_logo.png")

    val tankHullBase: Texture = loadSprite("tank_hull_base")
    val tankTurretBarrel: Texture = loadSprite("tank_turret_barrel")
    val tankHullHeavy: Texture = loadSprite("tank_hull_heavy")
    val tankWreckCharred: Texture = loadSprite("tank_wreck_charred")
    val propParachute: Texture = loadSprite("prop_parachute")
    val propSupplyCrate: Texture = loadSprite("prop_supply_crate")
    val propBridgeTruss: Texture = loadSprite("prop_bridge_truss")
    val propAmmoCache: Texture = loadSprite("prop_ammo_cache")

    val projShell: Texture = loadSprite("proj_shell")
    val projNuke: Texture = loadSprite("proj_nuke")
    val projMirv: Texture = loadSprite("proj_mirv")
    val projRoller: Texture = loadSprite("proj_roller")
    val projDrill: Texture = loadSprite("proj_drill")
    val projDirtClod: Texture = loadSprite("proj_dirt_clod")
    val projNapalm: Texture = loadSprite("proj_napalm")
    val fxExplosion1: Texture = loadSprite("fx_explosion_1")
    val fxExplosion2: Texture = loadSprite("fx_explosion_2")
    val fxSmokePuff: Texture = loadSprite("fx_smoke_puff")

    private val backdrops: Map<Biome, Texture> = Biome.entries.associateWith { biome ->
        loadSprite(biome.backdropKey)
    }

    init {
        val iconKeys = listOf(
            "icon_shell_light", "icon_shell_heavy", "icon_nuke", "icon_mirv",
            "icon_chaos", "icon_roller", "icon_skipper", "icon_drill",
            "icon_excavator", "icon_dirt", "icon_bridge", "icon_napalm",
            "icon_laser", "icon_shield", "icon_parachute", "icon_fuel",
        )
        for (k in iconKeys) {
            loadSprite(k)
        }
    }

    fun backdropForBiome(biome: Biome): Texture = backdrops.getValue(biome)

    fun iconForWeapon(id: WeaponId): Texture? = textures[OrdnanceCatalog.weapon(id).iconKey]

    fun iconForGear(id: GearId): Texture? = textures[OrdnanceCatalog.gear(id).iconKey]

    fun projectileForWeapon(id: WeaponId): Texture = when (id) {
        WeaponId.TACTICAL_WARHEAD, WeaponId.MEGATON_CORE -> projNuke
        WeaponId.SPLIT_MIRV, WeaponId.HYDRA_SALVO, WeaponId.CHAOS_BURST -> projMirv
        WeaponId.HILL_ROLLER, WeaponId.SIEGE_ROLLER, WeaponId.SKIPPER_CHARGE -> projRoller
        WeaponId.TUNNEL_AUGER, WeaponId.DRILL_TORPEDO -> projDrill
        WeaponId.MOUND_MORTAR, WeaponId.MUD_SURGE -> projDirtClod
        WeaponId.FIRESTORM_CANISTER, WeaponId.INFERNO_GEL -> projNapalm
        else -> projShell
    }

    private fun loadSprite(key: String): Texture {
        textures[key]?.let { return it }
        val file = Gdx.files.internal("sprites/$key.png")
        val tex = Texture(file).apply {
            setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        }
        textures[key] = tex
        return tex
    }

    private fun loadOptional(path: String): Texture? {
        val f = Gdx.files.internal(path)
        if (!f.exists()) return null
        return Texture(f).apply {
            setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        }
    }

    fun dispose() {
        happyPuppyLogo?.dispose()
        textures.values.forEach { it.dispose() }
        textures.clear()
    }
}
