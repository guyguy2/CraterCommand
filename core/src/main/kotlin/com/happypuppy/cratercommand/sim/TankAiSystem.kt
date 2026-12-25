package com.happypuppy.cratercommand.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin AI targeting, shot-solution search, and armory decision making for all 8 personalities.
 */
object TankAiSystem {

    data class AiShotPlan(
        val targetIndex: Int,
        val angleDeg: Int,
        val power: Int,
        val weaponId: WeaponId,
        val useGuidance: Boolean = false,
    )

    fun chooseShot(
        shooter: TankState,
        tanks: List<TankState>,
        terrain: TerrainField,
        wind: Float,
        gravity: Float,
        viscosity: Float,
        wallMode: WallMode,
        weather: WeatherFront,
        rng: SplitMix64,
    ): AiShotPlan {
        val enemies = tanks.filter { it.alive && it.index != shooter.index }
        if (enemies.isEmpty()) {
            return AiShotPlan(shooter.index, shooter.angleDeg, shooter.power, WeaponId.LIGHT_SHELL)
        }

        val personality = if (shooter.resolvedAiPersonality == AiPersonality.MYSTERY) {
            AiPersonality.TACTICIAN
        } else {
            shooter.resolvedAiPersonality
        }

        val target = selectTarget(shooter, enemies, personality, rng)
        val weapon = selectWeapon(shooter, target, enemies, terrain, personality)

        val (angle, power) = when (personality) {
            AiPersonality.ROOKIE -> {
                rng.nextInt(20, 160) to rng.nextInt(240, minOf(900, shooter.maxAllowedPower))
            }
            AiPersonality.DIRECT -> {
                solveDirectWindFree(shooter, target, gravity, rng, jitterDeg = 4, jitterPower = 35)
            }
            AiPersonality.RICOCHET -> {
                solveRicochetOrDirect(shooter, target, terrain, wind, gravity, viscosity, wallMode, weather, rng)
            }
            AiPersonality.BRACKET -> {
                solveBracket(shooter, target, gravity, rng)
            }
            AiPersonality.TACTICIAN -> {
                val direct = solveDirectWindFree(shooter, target, gravity, rng, jitterDeg = 2, jitterPower = 20)
                if (hasClearSkyArc(shooter, target, direct.first, direct.second, terrain, gravity, wind, viscosity, wallMode, weather)) {
                    direct
                } else if (wallMode == WallMode.PADDED || wallMode == WallMode.RUBBER || wallMode == WallMode.SPRING) {
                    solveRicochetOrDirect(shooter, target, terrain, wind, gravity, viscosity, wallMode, weather, rng)
                } else {
                    solveBracket(shooter, target, gravity, rng)
                }
            }
            AiPersonality.CALCULATOR -> {
                solveExactSimulated(shooter, target, terrain, wind, gravity, viscosity, wallMode, weather, rng, jitterPower = 18, weaponId = weapon)
            }
            AiPersonality.OVERLORD -> {
                solveExactSimulated(shooter, target, terrain, wind, gravity, viscosity, wallMode, weather, rng, jitterPower = 5, weaponId = weapon)
            }
            AiPersonality.MYSTERY -> {
                solveBracket(shooter, target, gravity, rng)
            }
        }

        val useGuidance = (personality == AiPersonality.OVERLORD || personality == AiPersonality.CALCULATOR) &&
            shooter.gearOf(GearId.HEAT_GUIDANCE) > 0 &&
            weather != WeatherFront.ION_STATIC

        return AiShotPlan(
            targetIndex = target.index,
            angleDeg = angle.coerceIn(10, 170),
            power = power.coerceIn(100, shooter.maxAllowedPower),
            weaponId = weapon,
            useGuidance = useGuidance,
        )
    }

    fun recordShotMiss(shooter: TankState, targetIndex: Int, impactX: Float, targetX: Float) {
        shooter.aiLastMissDxByTarget[targetIndex] = targetX - impactX
    }

    fun shopForAi(
        tank: TankState,
        economy: EconomySystem,
        freeMarket: Boolean,
        rng: SplitMix64,
    ) {
        val p = tank.resolvedAiPersonality
        when (p) {
            AiPersonality.ROOKIE -> Unit // Saves cash or buys blindly
            AiPersonality.DIRECT, AiPersonality.BRACKET -> {
                if (tank.ammoOf(WeaponId.HEAVY_SHELL) < 3) {
                    economy.buyWeapon(tank, WeaponId.HEAVY_SHELL, freeMarket)
                }
            }
            AiPersonality.RICOCHET, AiPersonality.TACTICIAN -> {
                if (tank.gearOf(GearId.CHUTE_PACK) == 0) {
                    economy.buyGear(tank, GearId.CHUTE_PACK, freeMarket)
                }
                if (tank.ammoOf(WeaponId.HEAVY_SHELL) < 4) {
                    economy.buyWeapon(tank, WeaponId.HEAVY_SHELL, freeMarket)
                }
                if (tank.cash >= 6000 && tank.ammoOf(WeaponId.SPLIT_MIRV) == 0) {
                    economy.buyWeapon(tank, WeaponId.SPLIT_MIRV, freeMarket)
                }
            }
            AiPersonality.CALCULATOR, AiPersonality.OVERLORD -> {
                if (tank.gearOf(GearId.CHUTE_PACK) == 0) {
                    economy.buyGear(tank, GearId.CHUTE_PACK, freeMarket)
                }
                if (p == AiPersonality.OVERLORD && tank.gearOf(GearId.MIRROR_DOME) == 0 &&
                    tank.gearOf(GearId.BARRIER_DOME) == 0 && tank.cash >= 7000
                ) {
                    economy.buyGear(tank, GearId.MIRROR_DOME, freeMarket)
                } else if (tank.gearOf(GearId.BARRIER_DOME) == 0 && tank.cash >= 5000) {
                    economy.buyGear(tank, GearId.BARRIER_DOME, freeMarket)
                }
                if (tank.ammoOf(WeaponId.TACTICAL_WARHEAD) == 0 && tank.cash >= 6000) {
                    economy.buyWeapon(tank, WeaponId.TACTICAL_WARHEAD, freeMarket)
                }
                if (tank.ammoOf(WeaponId.SPLIT_MIRV) == 0 && tank.cash >= 5200) {
                    economy.buyWeapon(tank, WeaponId.SPLIT_MIRV, freeMarket)
                }
                if (tank.ammoOf(WeaponId.DRILL_TORPEDO) == 0 && tank.cash >= 4500) {
                    economy.buyWeapon(tank, WeaponId.DRILL_TORPEDO, freeMarket)
                }
                if (tank.ammoOf(WeaponId.HEAVY_SHELL) < 5) {
                    economy.buyWeapon(tank, WeaponId.HEAVY_SHELL, freeMarket)
                }
                if (p == AiPersonality.OVERLORD && tank.gearOf(GearId.HEAT_GUIDANCE) == 0 && rng.nextBool(0.6f)) {
                    economy.buyGear(tank, GearId.HEAT_GUIDANCE, freeMarket)
                }
            }
            AiPersonality.MYSTERY -> Unit
        }
    }

    private fun selectTarget(
        shooter: TankState,
        enemies: List<TankState>,
        personality: AiPersonality,
        rng: SplitMix64,
    ): TankState {
        if (personality == AiPersonality.ROOKIE) {
            return enemies[rng.nextInt(enemies.size)]
        }
        if (personality == AiPersonality.OVERLORD) {
            return enemies.maxBy { enemy ->
                val dx = abs(enemy.x - shooter.x)
                val woundedScore = (100 - enemy.hp) * 2.2f
                val revengeScore = if (shooter.lastAttackerIndex == enemy.index) 55f else 0f
                val leaderScore = enemy.kills * 40f + enemy.roundWins * 30f
                val distPenalty = dx * 0.04f
                woundedScore + revengeScore + leaderScore - distPenalty
            }
        }
        // Default: nearest or recent attacker
        return enemies.minBy { enemy ->
            val revengeBias = if (shooter.lastAttackerIndex == enemy.index) -120f else 0f
            abs(enemy.x - shooter.x) + revengeBias
        }
    }

    private fun selectWeapon(
        shooter: TankState,
        target: TankState,
        enemies: List<TankState>,
        terrain: TerrainField,
        personality: AiPersonality,
    ): WeaponId {
        if (personality == AiPersonality.ROOKIE || personality == AiPersonality.DIRECT) {
            return if (shooter.ammoOf(WeaponId.HEAVY_SHELL) > 0) WeaponId.HEAVY_SHELL else WeaponId.LIGHT_SHELL
        }
        // Check if shooter is buried under dirt above turret
        val surfY = terrain.surfaceWorldY(shooter.x)
        if (surfY > shooter.y + 18f && shooter.ammoOf(WeaponId.SELF_UNBURY) > 0) {
            return WeaponId.SELF_UNBURY
        }
        // If two enemies are clustered near target, prefer MIRV / Warhead
        val clustered = enemies.count { it.index != target.index && abs(it.x - target.x) < 110f }
        if (clustered > 0) {
            if (shooter.ammoOf(WeaponId.HYDRA_SALVO) > 0) return WeaponId.HYDRA_SALVO
            if (shooter.ammoOf(WeaponId.SPLIT_MIRV) > 0) return WeaponId.SPLIT_MIRV
            if (shooter.ammoOf(WeaponId.TACTICAL_WARHEAD) > 0) return WeaponId.TACTICAL_WARHEAD
        }
        if (target.shieldHp > 40 && shooter.ammoOf(WeaponId.DRILL_TORPEDO) > 0) {
            return WeaponId.DRILL_TORPEDO
        }
        val order = listOf(
            WeaponId.MEGATON_CORE,
            WeaponId.TACTICAL_WARHEAD,
            WeaponId.SPLIT_MIRV,
            WeaponId.ARC_PLASMA,
            WeaponId.HEAVY_SHELL,
            WeaponId.LIGHT_SHELL,
        )
        for (w in order) {
            if (shooter.ammoOf(w) > 0) return w
        }
        return WeaponId.LIGHT_SHELL
    }

    private fun solveDirectWindFree(
        shooter: TankState,
        target: TankState,
        gravity: Float,
        rng: SplitMix64,
        jitterDeg: Int,
        jitterPower: Int,
    ): Pair<Int, Int> {
        val dx = target.x - shooter.x
        val dy = target.y - shooter.y
        val facingRight = dx >= 0f
        val baseAngle = if (facingRight) 52 else 128
        val elevRad = 52f * (PI.toFloat() / 180f)
        val cosE = cos(elevRad)
        val tanE = kotlin.math.tan(elevRad.toDouble()).toFloat()
        val absDx = abs(dx).coerceAtLeast(24f)
        val denom = 2f * cosE * cosE * (absDx * tanE - dy).coerceAtLeast(18f)
        val speedSq = (gravity * absDx * absDx / denom).coerceIn(10_000f, 650_000f)
        val power = (sqrt(speedSq) / BallisticsSystem.BASE_LAUNCH_SPEED).roundToInt()
        val a = (baseAngle + rng.nextInt(-jitterDeg, jitterDeg)).coerceIn(15, 165)
        val p = (power + rng.nextInt(-jitterPower, jitterPower)).coerceIn(120, shooter.maxAllowedPower)
        return a to p
    }

    private fun solveBracket(
        shooter: TankState,
        target: TankState,
        gravity: Float,
        rng: SplitMix64,
    ): Pair<Int, Int> {
        val lastAngle = shooter.aiLastAngleByTarget[target.index]
        val lastPower = shooter.aiLastPowerByTarget[target.index]
        val lastMissDx = shooter.aiLastMissDxByTarget[target.index]
        val (angle, power) = if (lastAngle != null && lastPower != null && lastMissDx != null) {
            val facingRight = target.x >= shooter.x
            // If shot fell short (same sign as facing), increase power; if overshot, reduce power
            val shortShot = if (facingRight) lastMissDx > 0f else lastMissDx < 0f
            val deltaMag = (abs(lastMissDx) * 0.45f).roundToInt().coerceIn(20, 120)
            val nextPower = if (shortShot) lastPower + deltaMag else lastPower - deltaMag
            val nextAngle = (lastAngle + rng.nextInt(-3, 3)).coerceIn(25, 155)
            nextAngle to nextPower.coerceIn(120, shooter.maxAllowedPower)
        } else {
            solveDirectWindFree(shooter, target, gravity, rng, jitterDeg = 3, jitterPower = 50)
        }
        shooter.aiLastAngleByTarget[target.index] = angle
        shooter.aiLastPowerByTarget[target.index] = power
        return angle to power
    }

    private fun solveRicochetOrDirect(
        shooter: TankState,
        target: TankState,
        terrain: TerrainField,
        wind: Float,
        gravity: Float,
        viscosity: Float,
        wallMode: WallMode,
        weather: WeatherFront,
        rng: SplitMix64,
    ): Pair<Int, Int> {
        if (wallMode == WallMode.PADDED || wallMode == WallMode.RUBBER || wallMode == WallMode.SPRING) {
            // Try left-wall, right-wall, and ceiling virtual reflection targets
            val candidates = listOf(
                -target.x to target.y,
                (2f * TerrainField.WORLD_W - target.x) to target.y,
                target.x to (2f * TerrainField.WORLD_H - target.y),
            )
            var bestScore = Float.MAX_VALUE
            var bestPair: Pair<Int, Int>? = null
            for ((vx, vy) in candidates) {
                val dx = vx - shooter.x
                val dy = vy - shooter.y
                val angle = (atan2(abs(dy) + abs(dx) * 0.65f, dx) * (180f / PI.toFloat())).roundToInt().coerceIn(15, 165)
                for (p in 420..minOf(920, shooter.maxAllowedPower) step 70) {
                    val miss = simulateMissDistance(shooter, target, angle, p, terrain, wind, gravity, viscosity, wallMode, weather)
                    if (miss < bestScore) {
                        bestScore = miss
                        bestPair = angle to p
                    }
                }
            }
            if (bestPair != null && bestScore < 65f) {
                return bestPair
            }
        }
        return solveExactSimulated(shooter, target, terrain, wind, gravity, viscosity, wallMode, weather, rng, jitterPower = 24)
    }

    private fun hasClearSkyArc(
        shooter: TankState,
        target: TankState,
        angle: Int,
        power: Int,
        terrain: TerrainField,
        gravity: Float,
        wind: Float,
        viscosity: Float,
        wallMode: WallMode,
        weather: WeatherFront,
    ): Boolean {
        val miss = simulateMissDistance(shooter, target, angle, power, terrain, wind, gravity, viscosity, wallMode, weather)
        return miss < 75f
    }

    private fun solveExactSimulated(
        shooter: TankState,
        target: TankState,
        terrain: TerrainField,
        wind: Float,
        gravity: Float,
        viscosity: Float,
        wallMode: WallMode,
        weather: WeatherFront,
        rng: SplitMix64,
        jitterPower: Int,
        weaponId: WeaponId = WeaponId.LIGHT_SHELL,
    ): Pair<Int, Int> {
        val facingRight = target.x >= shooter.x
        val angles = if (facingRight) listOf(35, 48, 60, 72, 24) else listOf(145, 132, 120, 108, 156)
        var bestMiss = Float.MAX_VALUE
        var bestAngle = angles[1]
        var bestPower = 500

        // Coarse grid search
        for (a in angles) {
            for (p in 200..shooter.maxAllowedPower step 60) {
                val miss = simulateMissDistance(shooter, target, a, p, terrain, wind, gravity, viscosity, wallMode, weather, weaponId)
                if (miss < bestMiss) {
                    bestMiss = miss
                    bestAngle = a
                    bestPower = p
                }
            }
        }

        // Local refinement around best solution
        for (da in -6..6 step 2) {
            val a = (bestAngle + da).coerceIn(10, 170)
            for (dp in -45..45 step 9) {
                val p = (bestPower + dp).coerceIn(100, shooter.maxAllowedPower)
                val miss = simulateMissDistance(shooter, target, a, p, terrain, wind, gravity, viscosity, wallMode, weather, weaponId)
                if (miss < bestMiss) {
                    bestMiss = miss
                    bestAngle = a
                    bestPower = p
                }
            }
        }

        val finalP = (bestPower + rng.nextInt(-jitterPower, jitterPower)).coerceIn(100, shooter.maxAllowedPower)
        return bestAngle to finalP
    }

    private fun simulateMissDistance(
        shooter: TankState,
        target: TankState,
        angleDeg: Int,
        power: Int,
        terrain: TerrainField,
        wind: Float,
        gravity: Float,
        viscosity: Float,
        wallMode: WallMode,
        weather: WeatherFront,
        weaponId: WeaponId = WeaponId.LIGHT_SHELL,
    ): Float {
        val (vx0, vy0) = BallisticsSystem.initialVelocity(angleDeg, power)
        val rad = angleDeg * (PI.toFloat() / 180f)
        val proj = ProjectileState(
            id = 0,
            ownerIndex = shooter.index,
            weaponId = weaponId,
            x = shooter.x + cos(rad) * 18f,
            y = shooter.y + 10f + sin(rad) * 18f,
            vx = vx0,
            vy = vy0,
            bouncesRemaining = 6,
            recordGhost = false,
        )
        val listTargetOnly = listOf(target)
        var bestDist = Float.MAX_VALUE
        val dt = 1f / 60f
        for (tick in 0 until 320) {
            val outcome = BallisticsSystem.stepProjectile(
                proj = proj,
                dt = dt,
                terrain = terrain,
                tanks = listTargetOnly,
                valleyWind = wind,
                gravity = gravity,
                viscosity = viscosity,
                wallMode = wallMode,
                weather = weather,
                dryRun = true,
            )
            val dx = proj.x - target.x
            val dy = proj.y - (target.y + 8f)
            val d = sqrt(dx * dx + dy * dy)
            if (d < bestDist) bestDist = d
            if (outcome is BallisticsSystem.StepOutcome.Detonate || outcome is BallisticsSystem.StepOutcome.OutOfBounds) {
                return d
            }
        }
        return bestDist
    }
}
