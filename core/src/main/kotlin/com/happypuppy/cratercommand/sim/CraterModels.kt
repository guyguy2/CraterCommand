package com.happypuppy.cratercommand.sim

import kotlin.math.roundToInt

/**
 * Deterministic 64-bit SplitMix64 PRNG for reproducible terrain, wind, crates, and AI variance.
 */
class SplitMix64(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += -7046029254386353131L // 0x9E3779B97F4A7C15UL
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        val raw = (nextLong() ushr 1) % bound.toLong()
        return raw.toInt()
    }

    fun nextInt(minInclusive: Int, maxInclusive: Int): Int {
        if (maxInclusive <= minInclusive) return minInclusive
        return minInclusive + nextInt(maxInclusive - minInclusive + 1)
    }

    fun nextFloat(): Float {
        val bits = (nextLong() ushr 40).toInt()
        return bits / 16777216.0f
    }

    fun nextFloat(min: Float, max: Float): Float = min + (max - min) * nextFloat()

    fun nextBool(probability: Float = 0.5f): Boolean = nextFloat() < probability
}

enum class GamePhase {
    INTRO,
    READY,
    MATCH_SETUP,
    PASS_CURTAIN,
    PLAYING,
    PAUSED,
    ROUND_SUMMARY,
    ARMORY_SHOP,
    MATCH_OVER,
}

enum class TurnMode(val label: String) {
    SEQUENTIAL("Sequential"),
    SIMULTANEOUS("Simultaneous"),
}

enum class WallMode(val label: String, val shortLabel: String, val accentHex: String) {
    OPEN_SKY("Open Sky", "OPEN", "#94A3B8"),
    CONCRETE("Concrete", "CONCRETE", "#F8FAFC"),
    PADDED("Padded", "PADDED", "#34D399"),
    RUBBER("Rubber", "RUBBER", "#FB7185"),
    SPRING("Spring", "SPRING", "#22D3EE"),
    WRAP("Wraparound", "WRAP", "#F59E0B"),
    RANDOM("Random", "RANDOM", "#A78BFA"),
}

enum class Biome(val label: String, val backdropKey: String) {
    ALPINE("Alpine Peaks", "bg_biome_alpine"),
    CANYON("Red Canyon", "bg_biome_canyon"),
    VOLCANO("Volcanic Caldera", "bg_biome_volcano"),
    GLACIER("Arctic Glacier", "bg_biome_glacier"),
    NEON("Neon Wasteland", "bg_biome_neon"),
}

enum class WeatherFront(val label: String) {
    CLEAR("Calm Clear"),
    CROSSWIND_GUST("Crosswind Gust"),
    ION_STATIC("Ion Static"),
    ASH_FALL("Ash Fall"),
}

enum class ScoringMode(val label: String) {
    STANDARD("Standard"),
    SURVIVOR("Survivor"),
    NET_WORTH("Net Worth"),
}

enum class AiPersonality(val label: String, val classicName: String) {
    ROOKIE("Rookie", "Moron"),
    DIRECT("Direct", "Shooter"),
    RICOCHET("Ricochet", "Poolshark"),
    BRACKET("Bracket", "Tosser"),
    TACTICIAN("Tactician", "Chooser"),
    CALCULATOR("Calculator", "Spoiler"),
    OVERLORD("Overlord", "Cyborg"),
    MYSTERY("Mystery", "Unknown"),
}

enum class TankSymbol(val label: String) {
    CHEVRON("Chevron"),
    DIAMOND("Diamond"),
    STAR("Star"),
    CROSS("Cross"),
    TRIANGLE("Triangle"),
    HEXAGON("Hexagon"),
}

enum class ShieldType(
    val label: String,
    val maxHp: Int,
    val deflectsOverhead: Boolean,
    val ricochetsShells: Boolean,
    val laserImmune: Boolean,
) {
    NONE("None", 0, false, false, false),
    MAG_DEFLECTOR("Magnetic Arc", 40, true, false, false),
    BARRIER("Barrier Dome", 65, false, false, false),
    MIRROR("Mirror Dome", 90, false, true, false),
    BASTION("Bastion Dome", 150, false, false, false),
    AEGIS("Aegis Core", 140, true, false, true),
}

enum class ShopTab(val label: String) {
    ARTILLERY("Artillery"),
    CLUSTER_ROLL("Cluster/Roll"),
    EARTH_ENG("Earth & Eng"),
    ENERGY_RECON("Energy/Recon"),
    DEFENSE_GEAR("Defense/Gear"),
}

enum class WeaponId {
    LIGHT_SHELL,
    HEAVY_SHELL,
    TACTICAL_WARHEAD,
    MEGATON_CORE,
    SPLIT_MIRV,
    HYDRA_SALVO,
    CHAOS_BURST,
    HILL_ROLLER,
    SIEGE_ROLLER,
    SKIPPER_CHARGE,
    TUNNEL_AUGER,
    DRILL_TORPEDO,
    EXCAVATOR_BLAST,
    MOUND_MORTAR,
    MUD_SURGE,
    SPAN_BRIDGE,
    SELF_UNBURY,
    FIRESTORM_CANISTER,
    INFERNO_GEL,
    BEAM_CANNON,
    ARC_PLASMA,
    SPOTTER_FLARE,
}

enum class GearId {
    MAG_DEFLECTOR,
    BARRIER_DOME,
    MIRROR_DOME,
    BASTION_DOME,
    AEGIS_CORE,
    CHUTE_PACK,
    DRIVE_FUEL,
    POWER_CELL,
    HEAT_GUIDANCE,
    CONTACT_TRIGGER,
}

enum class WeaponBehavior {
    STANDARD_BLAST,
    MIRV_SPLIT,
    CHAOS_SPLIT,
    ROLLER,
    SKIPPER,
    TUNNEL_DIGGER,
    SANDHOG_DRILL,
    TERRAIN_VAPORIZE,
    DIRT_MOUND,
    LIQUID_DIRT,
    BRIDGE_DEPLOY,
    SELF_CLEARING,
    NAPALM,
    LASER_BEAM,
    PLASMA_ORB,
    TRACER,
}

data class WeaponSpec(
    val id: WeaponId,
    val name: String,
    val shortName: String,
    val classicHomage: String,
    val tab: ShopTab,
    val iconKey: String,
    val basePrice: Int,
    val packCount: Int,
    val blastRadius: Float,
    val maxDamage: Int,
    val behavior: WeaponBehavior,
    val subMunitions: Int = 0,
    val bounces: Int = 0,
    val burrowDist: Float = 0f,
    val burnTurns: Int = 0,
    val description: String,
    val infinite: Boolean = false,
    val windScale: Float = 1.0f,
    val knockbackImpulse: Float = 1.0f,
)

data class GearSpec(
    val id: GearId,
    val name: String,
    val shortName: String,
    val iconKey: String,
    val basePrice: Int,
    val packCount: Int,
    val shieldType: ShieldType = ShieldType.NONE,
    val description: String,
)

data class PlayerSlotConfig(
    val slotIndex: Int,
    val name: String,
    val isHuman: Boolean,
    val aiPersonality: AiPersonality = AiPersonality.TACTICIAN,
    val colorRgb: Int = TANK_COLORS[slotIndex % TANK_COLORS.size],
    val symbol: TankSymbol = TankSymbol.entries[slotIndex % TankSymbol.entries.size],
)

data class MatchConfig(
    val presetId: String = "blitz_4",
    val players: List<PlayerSlotConfig>,
    val totalRounds: Int = 3,
    val turnMode: TurnMode = TurnMode.SEQUENTIAL,
    val biome: Biome = Biome.ALPINE,
    val wallMode: WallMode = WallMode.OPEN_SKY,
    val fallingDirtEnabled: Boolean = true,
    val weatherFrontsEnabled: Boolean = true,
    val freeMarketEnabled: Boolean = false,
    val gravity: Float = 260f,
    val maxWind: Float = 55f,
    val viscosity: Float = 0.012f,
    val interestRate: Float = 0.05f,
    val scoringMode: ScoringMode = ScoringMode.STANDARD,
    val startingCash: Int = 6_000,
    val campaignStageId: Int = 0,
    val seed: Long = 1991_05_15L,
)

data class GhostPoint(val x: Float, val y: Float)

data class TankState(
    val index: Int,
    val name: String,
    val isHuman: Boolean,
    val aiPersonality: AiPersonality,
    val resolvedAiPersonality: AiPersonality,
    val colorRgb: Int,
    val symbol: TankSymbol,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var hullAngleDeg: Float = 0f,
    var recoilTimer: Float = 0f,
    var muzzleFlashTimer: Float = 0f,
    var wheelPhase: Float = 0f,
    var falling: Boolean = false,
    var fallStartY: Float = 0f,
    var parachuteOpen: Boolean = false,
    var hp: Int = 100,
    val maxHp: Int = 100,
    var maxPowerBonus: Int = 0,
    var shieldType: ShieldType = ShieldType.NONE,
    var shieldHp: Int = 0,
    var angleDeg: Int = 45,
    var power: Int = 50,
    var selectedWeapon: WeaponId = WeaponId.LIGHT_SHELL,
    var guidanceActive: Boolean = false,
    var contactFuseActive: Boolean = false,
    var cash: Int = 6_000,
    var damageDealt: Int = 0,
    var kills: Int = 0,
    var roundWins: Int = 0,
    var score: Int = 0,
    var burnTurnsRemaining: Int = 0,
    var burnDamagePerTurn: Int = 0,
    var lastAttackerIndex: Int = -1,
    val weaponAmmo: MutableMap<WeaponId, Int> = mutableMapOf(),
    val gearCounts: MutableMap<GearId, Int> = mutableMapOf(),
    val ghostArc: MutableList<GhostPoint> = mutableListOf(),
    // AI bracketing memory per target index
    val aiLastAngleByTarget: MutableMap<Int, Int> = mutableMapOf(),
    val aiLastPowerByTarget: MutableMap<Int, Int> = mutableMapOf(),
    val aiLastMissDxByTarget: MutableMap<Int, Float> = mutableMapOf(),
) {
    val alive: Boolean get() = hp > 0

    val maxAllowedPower: Int
        get() = (hp + maxPowerBonus).coerceIn(15, MAX_POWER)

    fun clampAim() {
        angleDeg = angleDeg.coerceIn(0, 180)
        power = power.coerceIn(MIN_POWER, maxAllowedPower)
    }

    companion object {
        const val MIN_POWER = 2
        const val MAX_POWER = 100
    }

    fun ammoOf(weapon: WeaponId): Int =
        if (weapon == WeaponId.LIGHT_SHELL) Int.MAX_VALUE else (weaponAmmo[weapon] ?: 0)

    fun gearOf(gear: GearId): Int = gearCounts[gear] ?: 0

    fun activeShieldMaxHp(): Int = if (shieldType == ShieldType.NONE) 0 else shieldType.maxHp

    fun netWorth(marketPrices: Map<String, Int>): Int {
        var total = cash
        for ((w, count) in weaponAmmo) {
            if (w == WeaponId.LIGHT_SHELL || count <= 0) continue
            val spec = OrdnanceCatalog.weapon(w)
            val unitVal = ((marketPrices[w.name] ?: spec.basePrice) / spec.packCount.coerceAtLeast(1))
            total += unitVal * count
        }
        for ((g, count) in gearCounts) {
            if (count <= 0) continue
            val spec = OrdnanceCatalog.gear(g)
            val unitVal = ((marketPrices[g.name] ?: spec.basePrice) / spec.packCount.coerceAtLeast(1))
            total += unitVal * count
        }
        return total
    }
}

data class ProjectileState(
    val id: Int,
    val ownerIndex: Int,
    val weaponId: WeaponId,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var age: Float = 0f,
    var bouncesRemaining: Int = 0,
    var hopsRemaining: Int = 0,
    var burrowRemaining: Float = 0f,
    var burrowing: Boolean = false,
    var rolling: Boolean = false,
    var hasSplit: Boolean = false,
    var isSubmunition: Boolean = false,
    var guidance: Boolean = false,
    var contactFuse: Boolean = false,
    var alive: Boolean = true,
    var recordGhost: Boolean = true,
    var whistled: Boolean = false,
    var rollAngleDeg: Float = 0f,
    var burrowSfxTimer: Float = 0f,
    val trail: MutableList<GhostPoint> = mutableListOf(),
) {
    var prevVy: Float = vy
}

data class SupplyCrate(
    val id: Int,
    var x: Float,
    var y: Float,
    var vy: Float = -55f,
    var landed: Boolean = false,
    val rewardCash: Int,
    val bonusWeapon: WeaponId?,
    val bonusGear: GearId?,
    var alive: Boolean = true,
)

data class NapalmEmber(
    var x: Float,
    var y: Float,
    var vx: Float,
    var life: Float,
    val damagePerTick: Int,
    val ownerIndex: Int,
    var tickTimer: Float = 0f,
)

data class LaserBeamFx(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    var life: Float = 0.35f,
    val colorRgb: Int = 0x22D3EE,
)

data class ShockwaveFx(
    val x: Float,
    val y: Float,
    val maxRadius: Float,
    var life: Float,
    val maxLife: Float,
    val colorRgb: Int,
)

sealed class SimEvent {
    data class Fired(
        val ownerIndex: Int,
        val weaponId: WeaponId,
        val heavy: Boolean,
        val x: Float = 0f,
        val y: Float = 0f,
        val angleDeg: Int = 45,
    ) : SimEvent()
    data class ShellWhistle(val x: Float, val y: Float) : SimEvent()
    data class MirvSplit(val x: Float, val y: Float) : SimEvent()
    data class Explosion(val x: Float, val y: Float, val radius: Float, val isNuke: Boolean) : SimEvent()
    data class Bounce(val x: Float, val y: Float) : SimEvent()
    data class Burrow(val x: Float, val y: Float) : SimEvent()
    data class LaserZap(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : SimEvent()
    data class DirtSlump(val columnsMoved: Int) : SimEvent()
    data class DirtMound(val x: Float, val y: Float) : SimEvent()
    data class BridgeDeployed(val x: Float, val y: Float) : SimEvent()
    data class NapalmSplash(val x: Float, val y: Float) : SimEvent()
    data class ShieldHit(
        val tankIndex: Int,
        val ricochet: Boolean,
        val x: Float = 0f,
        val y: Float = 0f,
    ) : SimEvent()
    data class ShieldBroken(val tankIndex: Int, val x: Float, val y: Float) : SimEvent()
    data class ParachuteOpen(val tankIndex: Int, val x: Float = 0f, val y: Float = 0f) : SimEvent()
    data class TankLanded(
        val tankIndex: Int,
        val x: Float,
        val y: Float,
        val impactSpeed: Float,
        val fallDamage: Int,
    ) : SimEvent()
    data class TankKnocked(val tankIndex: Int, val x: Float, val y: Float, val impulse: Float) : SimEvent()
    data class DamagePopup(val x: Float, val y: Float, val text: String, val colorRgb: Int) : SimEvent()
    data class CrateCollected(
        val tankIndex: Int,
        val label: String,
        val x: Float = 0f,
        val y: Float = 0f,
    ) : SimEvent()
    data class TankDestroyed(
        val tankIndex: Int,
        val killerIndex: Int,
        val x: Float = 0f,
        val y: Float = 0f,
    ) : SimEvent()
    data class TurnChanged(val tankIndex: Int, val isHuman: Boolean) : SimEvent()
    data class RoundEnded(val winnerIndex: Int) : SimEvent()
    data class MatchEnded(val winnerIndex: Int) : SimEvent()
}

data class CampaignStage(
    val stageNumber: Int,
    val title: String,
    val subtitle: String,
    val biome: Biome,
    val wallMode: WallMode,
    val weather: WeatherFront,
    val aiOpponents: List<AiPersonality>,
    val rounds: Int,
    val windMax: Float,
    val gravity: Float,
    val fallingDirt: Boolean = true,
    val startingCash: Int = 5500,
    val parCashTarget: Int = 14000,
)

data class QuickPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val config: MatchConfig,
)

data class SaveState(
    val highScoresByMode: Map<String, Int> = emptyMap(),
    val campaignStars: Map<Int, Int> = emptyMap(),
    val maxUnlockedStage: Int = 1,
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val trajectoryPreview: Boolean = true,
    val ghostShotEnabled: Boolean = true,
    val autoFastForwardAi: Boolean = true,
    val reducedMotion: Boolean = false,
    val highContrastSymbols: Boolean = true,
)

val TANK_COLORS = listOf(
    0x22D3EE, // Cyan (Slot 1)
    0xFB7185, // Coral Rose (Slot 2)
    0x34D399, // Emerald (Slot 3)
    0xF59E0B, // Amber (Slot 4)
    0xA78BFA, // Violet (Slot 5)
    0xF8FAFC, // Frost White (Slot 6)
)

fun formatCurrency(amount: Int): String {
    val sign = if (amount < 0) "-" else ""
    val abs = kotlin.math.abs(amount)
    val s = abs.toString()
    val sb = StringBuilder()
    for (i in s.indices) {
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
        sb.append(s[i])
    }
    return "$sign$$sb"
}

fun wcagContrastRatio(fgRgb: Int, bgRgb: Int): Double {
    fun linearize(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    fun lum(rgb: Int): Double {
        val r = linearize((rgb ushr 16) and 0xFF)
        val g = linearize((rgb ushr 8) and 0xFF)
        val b = linearize(rgb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
    val l1 = lum(fgRgb)
    val l2 = lum(bgRgb)
    val hi = maxOf(l1, l2)
    val lo = minOf(l1, l2)
    return ((hi + 0.05) / (lo + 0.05) * 100.0).roundToInt() / 100.0
}
