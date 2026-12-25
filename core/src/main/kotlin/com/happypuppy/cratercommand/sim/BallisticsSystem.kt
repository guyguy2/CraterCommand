package com.happypuppy.cratercommand.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin 240 Hz sub-stepped ballistic integration with wind, stratified jetstream,
 * atmospheric viscosity, terminal heat-guidance, shield deflection, and all 7 WallModes.
 */
object BallisticsSystem {
    const val SUBSTEPS = 4
    const val BASE_LAUNCH_SPEED = 0.76f // power 1000 -> 760 u/s
    const val JETSTREAM_MIN_Y = 430f
    const val TANK_HIT_RADIUS = 15f
    const val SHIELD_HIT_RADIUS = 24f

    fun initialVelocity(angleDeg: Int, power: Int): Pair<Float, Float> {
        val rad = angleDeg.toFloat() * (PI.toFloat() / 180f)
        val speed = power.toFloat() * BASE_LAUNCH_SPEED
        return (cos(rad) * speed) to (sin(rad) * speed)
    }

    fun jetstreamBonus(y: Float, valleyWind: Float, weather: WeatherFront): Float {
        if (y < JETSTREAM_MIN_Y) return 0f
        val factor = ((y - JETSTREAM_MIN_Y) / (TerrainField.WORLD_H - JETSTREAM_MIN_Y)).coerceIn(0f, 1.5f)
        val gustBoost = if (weather == WeatherFront.CROSSWIND_GUST) 1.6f else 1.0f
        return valleyWind * 0.65f * factor * gustBoost
    }

    sealed class StepOutcome {
        data object InFlight : StepOutcome()
        data class Detonate(val x: Float, val y: Float, val hitTankIndex: Int = -1) : StepOutcome()
        data class Split(val x: Float, val y: Float) : StepOutcome()
        data class Bounce(
            val x: Float,
            val y: Float,
            val shieldTankIndex: Int = -1,
            val shieldBroken: Boolean = false,
        ) : StepOutcome()
        data class OutOfBounds(val x: Float, val y: Float) : StepOutcome()
    }

    /**
     * Advances a single projectile by [dt] split into [SUBSTEPS] micro-steps (240 Hz)
     * so fast shells never tunnel through thin terrain or tank hulls.
     */
    fun stepProjectile(
        proj: ProjectileState,
        dt: Float,
        terrain: TerrainField,
        tanks: List<TankState>,
        valleyWind: Float,
        gravity: Float,
        viscosity: Float,
        wallMode: WallMode,
        weather: WeatherFront,
        dryRun: Boolean = false,
    ): StepOutcome {
        val spec = OrdnanceCatalog.weapon(proj.weaponId)
        val subDt = dt / SUBSTEPS.toFloat()
        var bouncedThisTick = false

        for (step in 0 until SUBSTEPS) {
            proj.age += subDt
            proj.prevVy = proj.vy

            // Rolling projectile behavior along terrain contours
            if (proj.rolling) {
                val rollOutcome = stepRoller(proj, subDt, terrain, tanks, gravity)
                if (rollOutcome !is StepOutcome.InFlight) return rollOutcome
                continue
            }

            // Burrowing behavior inside terrain
            if (proj.burrowing) {
                val stepOutcome = stepBurrow(proj, subDt, terrain, tanks, spec, dryRun)
                if (stepOutcome != null) return stepOutcome
                continue
            }

            // Terminal heat guidance (disabled above peak height during Ion Static weather)
            if (proj.guidance && proj.vy < 40f && !(weather == WeatherFront.ION_STATIC && proj.y > 420f)) {
                applyHeatGuidance(proj, subDt, tanks)
            }

            val totalWind = (valleyWind + jetstreamBonus(proj.y, valleyWind, weather)) * spec.windScale
            val ax = totalWind - viscosity * proj.vx
            val ay = -gravity - viscosity * proj.vy

            proj.vx += ax * subDt
            proj.vy += ay * subDt
            proj.x += proj.vx * subDt
            proj.y += proj.vy * subDt

            // Check MIRV / Hydra apogee split
            if (!proj.hasSplit && !proj.isSubmunition &&
                spec.behavior == WeaponBehavior.MIRV_SPLIT &&
                proj.prevVy >= 0f && proj.vy < 0f && proj.age > 0.15f
            ) {
                return StepOutcome.Split(proj.x, proj.y)
            }

            // Check Chaos Burst mid-descent split
            if (!proj.hasSplit && !proj.isSubmunition &&
                spec.behavior == WeaponBehavior.CHAOS_SPLIT &&
                proj.vy < -110f && proj.age > 0.35f
            ) {
                return StepOutcome.Split(proj.x, proj.y)
            }

            // Boundary / Wall checks
            val wallOutcome = handleWalls(proj, wallMode)
            if (wallOutcome is StepOutcome.Detonate || wallOutcome is StepOutcome.OutOfBounds) {
                return wallOutcome
            } else if (wallOutcome is StepOutcome.Bounce) {
                bouncedThisTick = true
            }

            // Shield deflection (Mag Deflector / Aegis Core) curves overhead grazing shells upward
            for (tank in tanks) {
                if (!tank.alive || tank.index == proj.ownerIndex && proj.age < 0.25f) continue
                if (tank.shieldHp > 0 && tank.shieldType.deflectsOverhead) {
                    val dx = proj.x - tank.x
                    val dy = proj.y - (tank.y + 10f)
                    val distSq = dx * dx + dy * dy
                    if (distSq < 38f * 38f && distSq > SHIELD_HIT_RADIUS * SHIELD_HIT_RADIUS) {
                        val d = sqrt(distSq).coerceAtLeast(1f)
                        proj.vx += (dx / d) * 320f * subDt
                        proj.vy += (dy / d) * 380f * subDt
                    }
                }
            }

            // Direct tank / shield collision
            for (tank in tanks) {
                if (!tank.alive) continue
                if (tank.index == proj.ownerIndex && proj.age < 0.25f) continue
                val hitR = if (tank.shieldHp > 0) SHIELD_HIT_RADIUS else TANK_HIT_RADIUS
                val dx = proj.x - tank.x
                val dy = proj.y - (tank.y + 9f)
                if (dx * dx + dy * dy <= hitR * hitR) {
                    // Mirror Dome ricochets direct shells if shield survives
                    if (tank.shieldHp > 0 && tank.shieldType.ricochetsShells && spec.behavior != WeaponBehavior.LASER_BEAM) {
                        val nx = dx / sqrt((dx * dx + dy * dy).coerceAtLeast(1f))
                        val ny = dy / sqrt((dx * dx + dy * dy).coerceAtLeast(1f))
                        val dot = proj.vx * nx + proj.vy * ny
                        if (dot < 0f) {
                            proj.vx -= 2f * dot * nx
                            proj.vy -= 2f * dot * ny
                            proj.x = tank.x + nx * (hitR + 2f)
                            proj.y = tank.y + 9f + ny * (hitR + 2f)
                            val shieldDmg = (spec.maxDamage / 2).coerceAtLeast(10)
                            val nextShieldHp = (tank.shieldHp - shieldDmg).coerceAtLeast(0)
                            val broken = nextShieldHp == 0
                            if (!dryRun) {
                                tank.shieldHp = nextShieldHp
                                if (broken) tank.shieldType = ShieldType.NONE
                            }
                            return StepOutcome.Bounce(proj.x, proj.y, shieldTankIndex = tank.index, shieldBroken = broken)
                        }
                    }
                    return StepOutcome.Detonate(proj.x, proj.y, tank.index)
                }
            }

            // Terrain collision
            if (proj.y < TerrainField.WORLD_H && terrain.isSolidWorld(proj.x, proj.y)) {
                if (proj.contactFuse) {
                    return StepOutcome.Detonate(proj.x, proj.y)
                }
                // Chaos Burst submunitions bounce physically off terrain surface normals
                if (proj.isSubmunition && spec.behavior == WeaponBehavior.CHAOS_SPLIT && proj.bouncesRemaining > 0) {
                    val (nx, ny) = terrain.surfaceNormal(proj.x, proj.y)
                    val dot = proj.vx * nx + proj.vy * ny
                    if (dot < 0f) {
                        proj.vx = (proj.vx - 2f * dot * nx) * 0.68f
                        proj.vy = (proj.vy - 2f * dot * ny) * 0.68f
                    } else {
                        proj.vy = abs(proj.vy) * 0.68f
                    }
                    proj.x += nx * 3f
                    proj.y += ny * 3f
                    proj.bouncesRemaining--
                    return StepOutcome.Bounce(proj.x, proj.y)
                }
                when (spec.behavior) {
                    WeaponBehavior.ROLLER -> {
                        proj.rolling = true
                        proj.y = terrain.supportYUnderTank(proj.x, proj.y + 4f) + 2f
                        proj.vy = 0f
                        if (abs(proj.vx) < 25f) {
                            proj.vx = if (proj.vx >= 0f) 45f else -45f
                        }
                        return StepOutcome.Bounce(proj.x, proj.y)
                    }
                    WeaponBehavior.TUNNEL_DIGGER, WeaponBehavior.SANDHOG_DRILL -> {
                        proj.burrowing = true
                        proj.burrowRemaining = spec.burrowDist
                        return StepOutcome.InFlight
                    }
                    else -> {
                        return StepOutcome.Detonate(proj.x, proj.y)
                    }
                }
            }

            if (proj.y < -60f) {
                return StepOutcome.OutOfBounds(proj.x, proj.y)
            }
        }

        if (proj.recordGhost && (proj.trail.isEmpty() ||
                abs(proj.x - proj.trail.last().x) + abs(proj.y - proj.trail.last().y) >= 8f)
        ) {
            proj.trail.add(GhostPoint(proj.x, proj.y))
        }

        return if (bouncedThisTick) StepOutcome.Bounce(proj.x, proj.y) else StepOutcome.InFlight
    }

    private fun stepRoller(
        proj: ProjectileState,
        subDt: Float,
        terrain: TerrainField,
        tanks: List<TankState>,
        gravity: Float,
    ): StepOutcome {
        // Compute true local terrain slope angle to accelerate downhill tangentially
        val leftY = terrain.supportYUnderTank((proj.x - 4f).coerceIn(2f, TerrainField.WORLD_W - 2f), proj.y + 8f)
        val rightY = terrain.supportYUnderTank((proj.x + 4f).coerceIn(2f, TerrainField.WORLD_W - 2f), proj.y + 8f)
        val slopeAngle = atan2(leftY - rightY, 8f)
        proj.vx += sin(slopeAngle) * gravity * 1.55f * subDt
        proj.vx *= (1f - 0.32f * subDt).coerceIn(0.8f, 1f)
        proj.x += proj.vx * subDt
        proj.rollAngleDeg -= (proj.vx * subDt / 7f) * (180f / PI.toFloat())

        if (proj.x <= 2f || proj.x >= TerrainField.WORLD_W - 2f) {
            return StepOutcome.Detonate(proj.x.coerceIn(2f, TerrainField.WORLD_W - 2f), proj.y)
        }

        val surfY = terrain.supportYUnderTank(proj.x, proj.y + 10f)
        if (proj.y - surfY > 14f) {
            // Launched off a sheer cliff edge -> transition back to airborne ballistic arc
            proj.rolling = false
            proj.vy = -20f
            return StepOutcome.InFlight
        }
        proj.y = surfY + 2f

        for (tank in tanks) {
            if (!tank.alive) continue
            val dx = proj.x - tank.x
            val dy = proj.y - (tank.y + 8f)
            if (dx * dx + dy * dy <= (TANK_HIT_RADIUS + 4f) * (TANK_HIT_RADIUS + 4f)) {
                return StepOutcome.Detonate(proj.x, proj.y, tank.index)
            }
        }

        if (proj.age > 4.2f || (abs(proj.vx) < 10f && proj.age > 0.6f)) {
            return StepOutcome.Detonate(proj.x, proj.y)
        }
        return StepOutcome.InFlight
    }

    private fun stepBurrow(
        proj: ProjectileState,
        subDt: Float,
        terrain: TerrainField,
        tanks: List<TankState>,
        spec: WeaponSpec,
        dryRun: Boolean = false,
    ): StepOutcome? {
        val speed = sqrt(proj.vx * proj.vx + proj.vy * proj.vy).coerceAtLeast(90f)
        val nx = proj.vx / speed
        val ny = proj.vy / speed
        val move = 180f * subDt
        proj.x += nx * move
        proj.y += ny * move
        proj.burrowRemaining -= move

        if (!dryRun) {
            terrain.carveCrater(proj.x, proj.y, 7f, vaporizeBedrock = true, breachedCaches = null)
        }

        for (tank in tanks) {
            if (!tank.alive) continue
            val dx = proj.x - tank.x
            val dy = proj.y - (tank.y + 8f)
            if (dx * dx + dy * dy <= TANK_HIT_RADIUS * TANK_HIT_RADIUS) {
                return StepOutcome.Detonate(proj.x, proj.y, tank.index)
            }
        }

        if (proj.burrowRemaining <= 0f || proj.y <= 4f || proj.x <= 2f || proj.x >= TerrainField.WORLD_W - 2f) {
            return StepOutcome.Detonate(proj.x, proj.y)
        }
        if (spec.behavior == WeaponBehavior.TUNNEL_DIGGER && !terrain.isSolidWorld(proj.x, proj.y) && proj.burrowRemaining < spec.burrowDist * 0.7f) {
            // Re-emerged into open air after carving tunnel
            return StepOutcome.Detonate(proj.x, proj.y)
        }
        return null
    }

    private fun applyHeatGuidance(proj: ProjectileState, subDt: Float, tanks: List<TankState>) {
        var bestTank: TankState? = null
        var bestDistSq = 180f * 180f
        for (tank in tanks) {
            if (!tank.alive || tank.index == proj.ownerIndex) continue
            val dx = tank.x - proj.x
            val dy = (tank.y + 10f) - proj.y
            val d2 = dx * dx + dy * dy
            if (d2 < bestDistSq) {
                bestDistSq = d2
                bestTank = tank
            }
        }
        if (bestTank != null) {
            val dx = bestTank.x - proj.x
            val dy = (bestTank.y + 10f) - proj.y
            val d = sqrt((dx * dx + dy * dy).coerceAtLeast(1f))
            proj.vx += (dx / d) * 260f * subDt
            proj.vy += (dy / d) * 260f * subDt
        }
    }

    private fun handleWalls(proj: ProjectileState, wallMode: WallMode): StepOutcome {
        val minX = 0f
        val maxX = TerrainField.WORLD_W
        val maxY = TerrainField.WORLD_H

        when (wallMode) {
            WallMode.OPEN_SKY, WallMode.RANDOM -> {
                if (proj.x < -640f || proj.x > maxX + 640f) {
                    return StepOutcome.OutOfBounds(proj.x, proj.y)
                }
                return StepOutcome.InFlight
            }
            WallMode.WRAP -> {
                if (proj.x < minX) proj.x += maxX
                else if (proj.x >= maxX) proj.x -= maxX
                if (proj.y > maxY + 420f) return StepOutcome.OutOfBounds(proj.x, proj.y)
                return StepOutcome.InFlight
            }
            WallMode.CONCRETE -> {
                if (proj.x <= minX || proj.x >= maxX || proj.y >= maxY) {
                    proj.x = proj.x.coerceIn(minX, maxX)
                    proj.y = proj.y.coerceAtMost(maxY)
                    return StepOutcome.Detonate(proj.x, proj.y)
                }
                return StepOutcome.InFlight
            }
            WallMode.PADDED, WallMode.RUBBER, WallMode.SPRING -> {
                val factor = when (wallMode) {
                    WallMode.PADDED -> 0.62f
                    WallMode.RUBBER -> 0.94f
                    WallMode.SPRING -> 1.18f
                    else -> 1f
                }
                val maxBounces = if (wallMode == WallMode.PADDED) 4 else 6
                var hitWall = false
                if (proj.x <= minX) {
                    proj.x = minX + 1f
                    proj.vx = abs(proj.vx) * factor
                    proj.vy *= factor
                    hitWall = true
                } else if (proj.x >= maxX) {
                    proj.x = maxX - 1f
                    proj.vx = -abs(proj.vx) * factor
                    proj.vy *= factor
                    hitWall = true
                }
                if (proj.y >= maxY) {
                    proj.y = maxY - 1f
                    proj.vy = -abs(proj.vy) * factor
                    proj.vx *= factor
                    hitWall = true
                }
                if (hitWall) {
                    if (wallMode == WallMode.SPRING) {
                        val spd = sqrt(proj.vx * proj.vx + proj.vy * proj.vy)
                        if (spd > 900f) {
                            val s = 900f / spd
                            proj.vx *= s
                            proj.vy *= s
                        }
                    }
                    proj.bouncesRemaining--
                    return if (proj.bouncesRemaining < 0 || proj.bouncesRemaining < (6 - maxBounces)) {
                        StepOutcome.Detonate(proj.x, proj.y)
                    } else {
                        StepOutcome.Bounce(proj.x, proj.y)
                    }
                }
                return StepOutcome.InFlight
            }
        }
    }
}
