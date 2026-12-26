package com.happypuppy.cratercommand.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin 60 Hz deterministic simulation engine for Crater Command.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class CraterEngine {
    var phase: GamePhase = GamePhase.READY
        private set
    var phaseBeforePause: GamePhase = GamePhase.PLAYING
        private set

    var config: MatchConfig = CampaignCatalog.quickPresets[1].config
        private set
    var rng: SplitMix64 = SplitMix64(config.seed)
        private set

    val terrain = TerrainField()
    val economy = EconomySystem()
    val tanks: MutableList<TankState> = mutableListOf()
    val projectiles: MutableList<ProjectileState> = mutableListOf()
    val crates: MutableList<SupplyCrate> = mutableListOf()
    val napalmEmbers: MutableList<NapalmEmber> = mutableListOf()
    val laserBeams: MutableList<LaserBeamFx> = mutableListOf()
    val shockwaves: MutableList<ShockwaveFx> = mutableListOf()

    private val eventQueue: MutableList<SimEvent> = mutableListOf()

    var currentRound: Int = 1
        private set
    var activeTankIndex: Int = 0
        private set
    var activeShopTankIndex: Int = 0
        private set
    var turnCounter: Int = 0
        private set
    var valleyWind: Float = 0f
        private set
    var currentWallMode: WallMode = WallMode.OPEN_SKY
        private set
    var currentWeather: WeatherFront = WeatherFront.CLEAR
        private set
    var roundWinnerIndex: Int = -1
        private set
    var matchWinnerIndex: Int = -1
        private set
    var fastForwardMultiplier: Int = 1
        private set

    private var accumulator: Float = 0f
    private var nextEntityId: Int = 1
    private var aiThinkTimer: Float = 0f
    private var settleTimer: Float = 0f
    private var turnResolving: Boolean = false
    private var driveFuelProgress: Float = 0f

    // Simultaneous mode queued shots per tank index
    private data class QueuedShot(
        val tankIndex: Int,
        val angleDeg: Int,
        val power: Int,
        val weaponId: WeaponId,
        val guidance: Boolean,
        val contactFuse: Boolean,
    )
    private val queuedSimultaneousShots: MutableMap<Int, QueuedShot> = mutableMapOf()

    fun activeTank(): TankState? = tanks.getOrNull(activeTankIndex)
    fun activeShopTank(): TankState? = tanks.getOrNull(activeShopTankIndex)

    fun setPhase(newPhase: GamePhase) {
        phase = newPhase
    }

    fun setFastForward(mult: Int) {
        fastForwardMultiplier = mult.coerceIn(1, 3)
    }

    fun toggleFastForward(): Int {
        fastForwardMultiplier = when (fastForwardMultiplier) {
            1 -> 2
            2 -> 3
            else -> 1
        }
        return fastForwardMultiplier
    }

    fun drainEvents(out: MutableList<SimEvent>) {
        if (eventQueue.isNotEmpty()) {
            out.addAll(eventQueue)
            eventQueue.clear()
        }
    }

    fun startNewMatch(matchConfig: MatchConfig) {
        config = matchConfig
        rng = SplitMix64(matchConfig.seed)
        economy.reset()
        tanks.clear()
        projectiles.clear()
        crates.clear()
        napalmEmbers.clear()
        laserBeams.clear()
        shockwaves.clear()
        eventQueue.clear()
        queuedSimultaneousShots.clear()

        val mysteryPool = listOf(
            AiPersonality.ROOKIE,
            AiPersonality.DIRECT,
            AiPersonality.RICOCHET,
            AiPersonality.BRACKET,
            AiPersonality.TACTICIAN,
            AiPersonality.CALCULATOR,
            AiPersonality.OVERLORD,
        )

        matchConfig.players.forEachIndexed { idx, slot ->
            val resolved = if (slot.aiPersonality == AiPersonality.MYSTERY) {
                mysteryPool[rng.nextInt(mysteryPool.size)]
            } else {
                slot.aiPersonality
            }
            val startAngle = if (idx < matchConfig.players.size / 2) 48 else 132
            tanks.add(
                TankState(
                    index = idx,
                    name = slot.name,
                    isHuman = slot.isHuman,
                    aiPersonality = slot.aiPersonality,
                    resolvedAiPersonality = resolved,
                    colorRgb = slot.colorRgb,
                    symbol = slot.symbol,
                    angleDeg = startAngle,
                    power = 48,
                    cash = matchConfig.startingCash,
                )
            )
        }

        currentRound = 1
        matchWinnerIndex = -1
        beginRound(1)
    }

    fun beginRound(roundNum: Int) {
        currentRound = roundNum
        turnCounter = 0
        roundWinnerIndex = -1
        turnResolving = false
        projectiles.clear()
        crates.clear()
        napalmEmbers.clear()
        laserBeams.clear()
        shockwaves.clear()
        queuedSimultaneousShots.clear()
        fastForwardMultiplier = 1

        terrain.generate(config.biome, rng)
        val spawns = terrain.computeTankSpawns(tanks.size, rng)

        tanks.forEachIndexed { idx, tank ->
            val (sx, sy) = spawns[idx]
            tank.x = sx
            tank.y = sy
            tank.vx = 0f
            tank.vy = 0f
            tank.hullAngleDeg = terrain.terrainSlopeAngleDeg(sx, sy)
            tank.recoilTimer = 0f
            tank.muzzleFlashTimer = 0f
            tank.wheelPhase = 0f
            tank.falling = false
            tank.fallStartY = sy
            tank.parachuteOpen = false
            tank.hp = tank.maxHp
            tank.burnTurnsRemaining = 0
            tank.burnDamagePerTurn = 0
            tank.lastAttackerIndex = -1
            tank.ghostArc.clear()

            // Activate best owned shield automatically at round start
            activateBestOwnedShield(tank)

            // Aim generally toward map center
            tank.angleDeg = if (sx < TerrainField.WORLD_W * 0.5f) 48 else 132
            tank.clampAim()
            if (tank.ammoOf(tank.selectedWeapon) <= 0) {
                tank.selectedWeapon = WeaponId.LIGHT_SHELL
            }
        }

        rollRoundEnvironment()
        activeTankIndex = if (config.turnMode == TurnMode.SIMULTANEOUS) {
            findFirstAliveHumanOrAny()
        } else {
            findFirstAliveTankIndex(0)
        }
        enterTurnForActiveTank(forceCurtainForFirstHuman = countAliveHumans() > 1)
    }

    private fun activateBestOwnedShield(tank: TankState) {
        val priority = listOf(
            GearId.AEGIS_CORE to ShieldType.AEGIS,
            GearId.BASTION_DOME to ShieldType.BASTION,
            GearId.MIRROR_DOME to ShieldType.MIRROR,
            GearId.BARRIER_DOME to ShieldType.BARRIER,
            GearId.MAG_DEFLECTOR to ShieldType.MAG_DEFLECTOR,
        )
        tank.shieldType = ShieldType.NONE
        tank.shieldHp = 0
        for ((gearId, sType) in priority) {
            val count = tank.gearOf(gearId)
            if (count > 0) {
                tank.gearCounts[gearId] = count - 1
                tank.shieldType = sType
                tank.shieldHp = sType.maxHp
                break
            }
        }
    }

    private fun rollRoundEnvironment() {
        valleyWind = rng.nextFloat(-config.maxWind, config.maxWind)
        currentWallMode = if (config.wallMode == WallMode.RANDOM) {
            val pool = listOf(
                WallMode.OPEN_SKY,
                WallMode.CONCRETE,
                WallMode.PADDED,
                WallMode.RUBBER,
                WallMode.SPRING,
                WallMode.WRAP,
            )
            pool[rng.nextInt(pool.size)]
        } else {
            config.wallMode
        }

        currentWeather = if (!config.weatherFrontsEnabled) {
            WeatherFront.CLEAR
        } else if (config.campaignStageId > 0) {
            CampaignCatalog.stage(config.campaignStageId).weather
        } else {
            val roll = rng.nextFloat()
            when {
                roll < 0.45f -> WeatherFront.CLEAR
                roll < 0.65f -> WeatherFront.CROSSWIND_GUST
                roll < 0.85f -> WeatherFront.ION_STATIC
                else -> WeatherFront.ASH_FALL
            }
        }
    }

    private fun countAliveHumans(): Int = tanks.count { it.alive && it.isHuman }

    private fun enterTurnForActiveTank(forceCurtainForFirstHuman: Boolean = false) {
        val initialTank = activeTank() ?: return
        turnResolving = false
        driveFuelProgress = 0f

        // Apply start-of-turn burn damage (Napalm)
        if (config.turnMode == TurnMode.SIMULTANEOUS) {
            for (t in tanks) {
                if (t.alive && t.burnTurnsRemaining > 0) {
                    t.burnTurnsRemaining--
                    applyHullDamage(t, t.burnDamagePerTurn, t.lastAttackerIndex)
                }
            }
            if (tanks.count { it.alive } <= 1) {
                advanceTurnAfterResolution()
                return
            }
            if (!initialTank.alive) {
                activeTankIndex = findFirstAliveHumanOrAny()
            }
        } else if (initialTank.burnTurnsRemaining > 0 && initialTank.alive) {
            initialTank.burnTurnsRemaining--
            applyHullDamage(initialTank, initialTank.burnDamagePerTurn, initialTank.lastAttackerIndex)
            if (!initialTank.alive) {
                advanceTurnAfterResolution()
                return
            }
        }

        val tank = activeTank() ?: return
        eventQueue.add(SimEvent.TurnChanged(tank.index, tank.isHuman))
        if (!tank.isHuman) {
            aiThinkTimer = 0.45f
            phase = GamePhase.PLAYING
        } else if (countAliveHumans() > 1 && (forceCurtainForFirstHuman || turnCounter > 0)) {
            phase = GamePhase.PASS_CURTAIN
        } else {
            phase = GamePhase.PLAYING
        }
    }

    fun dismissPassCurtain() {
        if (phase == GamePhase.PASS_CURTAIN) {
            phase = GamePhase.PLAYING
        }
    }

    fun pause() {
        if (phase == GamePhase.PLAYING || phase == GamePhase.PASS_CURTAIN) {
            phaseBeforePause = phase
            phase = GamePhase.PAUSED
        }
    }

    fun resume() {
        if (phase == GamePhase.PAUSED) {
            phase = phaseBeforePause
        }
    }

    fun adjustActiveAim(deltaAngle: Int, deltaPower: Int) {
        if (phase != GamePhase.PLAYING || turnResolving) return
        val tank = activeTank() ?: return
        if (!tank.isHuman || !tank.alive) return
        tank.angleDeg = (tank.angleDeg + deltaAngle).coerceIn(0, 180)
        tank.power = (tank.power + deltaPower).coerceIn(TankState.MIN_POWER, tank.maxAllowedPower)
    }

    fun setActiveAim(angleDeg: Int, power: Int) {
        if (phase != GamePhase.PLAYING || turnResolving) return
        val tank = activeTank() ?: return
        if (!tank.isHuman || !tank.alive) return
        tank.angleDeg = angleDeg.coerceIn(0, 180)
        tank.power = power.coerceIn(TankState.MIN_POWER, tank.maxAllowedPower)
    }

    fun selectActiveWeapon(weaponId: WeaponId): Boolean {
        val tank = activeTank() ?: return false
        if (tank.ammoOf(weaponId) <= 0) return false
        tank.selectedWeapon = weaponId
        return true
    }

    fun toggleActiveGuidance(): Boolean {
        val tank = activeTank() ?: return false
        if (tank.gearOf(GearId.HEAT_GUIDANCE) <= 0) {
            tank.guidanceActive = false
            return false
        }
        tank.guidanceActive = !tank.guidanceActive
        return tank.guidanceActive
    }

    fun toggleActiveContactFuse(): Boolean {
        val tank = activeTank() ?: return false
        if (tank.gearOf(GearId.CONTACT_TRIGGER) <= 0) {
            tank.contactFuseActive = false
            return false
        }
        tank.contactFuseActive = !tank.contactFuseActive
        return tank.contactFuseActive
    }

    fun driveActiveTank(dir: Int): Boolean {
        if (phase != GamePhase.PLAYING || turnResolving) return false
        val tank = activeTank() ?: return false
        if (!tank.isHuman || !tank.alive || tank.falling) return false
        if (tank.gearOf(GearId.DRIVE_FUEL) <= 0) return false

        val stepX = dir.coerceIn(-1, 1) * 4f
        val nx = (tank.x + stepX).coerceIn(26f, TerrainField.WORLD_W - 26f)
        val newSupport = terrain.supportYUnderTank(nx, tank.y, maxClimbCells = 5)
        if (abs(newSupport - tank.y) > 14f && newSupport > tank.y) {
            return false // Too steep a cliff wall
        }
        tank.x = nx
        tank.y = newSupport
        tank.hullAngleDeg = terrain.terrainSlopeAngleDeg(nx, newSupport)
        tank.wheelPhase += stepX * 0.45f
        driveFuelProgress += abs(stepX)
        if (driveFuelProgress >= 14f) {
            driveFuelProgress -= 14f
            tank.gearCounts[GearId.DRIVE_FUEL] = (tank.gearOf(GearId.DRIVE_FUEL) - 1).coerceAtLeast(0)
        }
        checkCratePickups(tank)
        return true
    }

    fun fireCurrentTank(): Boolean {
        if (phase != GamePhase.PLAYING || turnResolving) return false
        val tank = activeTank() ?: return false
        if (!tank.alive) return false

        val weapon = if (tank.ammoOf(tank.selectedWeapon) > 0) tank.selectedWeapon else WeaponId.LIGHT_SHELL

        if (config.turnMode == TurnMode.SIMULTANEOUS) {
            queuedSimultaneousShots[tank.index] = QueuedShot(
                tankIndex = tank.index,
                angleDeg = tank.angleDeg,
                power = tank.power,
                weaponId = weapon,
                guidance = tank.guidanceActive && tank.gearOf(GearId.HEAT_GUIDANCE) > 0,
                contactFuse = tank.contactFuseActive && tank.gearOf(GearId.CONTACT_TRIGGER) > 0,
            )
            if (tank.isHuman) {
                // Find next alive human who hasn't queued yet
                val nextHuman = tanks.firstOrNull {
                    it.alive && it.isHuman && !queuedSimultaneousShots.containsKey(it.index)
                }
                if (nextHuman != null) {
                    activeTankIndex = nextHuman.index
                    phase = if (countAliveHumans() > 1) GamePhase.PASS_CURTAIN else GamePhase.PLAYING
                    eventQueue.add(SimEvent.TurnChanged(nextHuman.index, true))
                    return true
                }
            }
            // All humans queued (or no humans alive) -> queue remaining alive AI shots and fire simultaneous volley!
            for (aiTank in tanks) {
                if (!aiTank.alive || aiTank.isHuman || queuedSimultaneousShots.containsKey(aiTank.index)) continue
                val plan = TankAiSystem.chooseShot(
                    aiTank, tanks, terrain, valleyWind, config.gravity, config.viscosity,
                    currentWallMode, currentWeather, rng,
                )
                queuedSimultaneousShots[aiTank.index] = QueuedShot(
                    tankIndex = aiTank.index,
                    angleDeg = plan.angleDeg,
                    power = plan.power,
                    weaponId = plan.weaponId,
                    guidance = plan.useGuidance,
                    contactFuse = false,
                )
            }
            turnResolving = true
            settleTimer = 0f
            for (shot in queuedSimultaneousShots.values) {
                val shooter = tanks[shot.tankIndex]
                shooter.angleDeg = shot.angleDeg
                shooter.power = shot.power
                executeShot(shooter, shot.weaponId, shot.guidance, shot.contactFuse)
            }
            queuedSimultaneousShots.clear()
            return true
        }

        // Sequential mode
        turnResolving = true
        settleTimer = 0f
        executeShot(
            tank = tank,
            weaponId = weapon,
            useGuidance = tank.guidanceActive && tank.gearOf(GearId.HEAT_GUIDANCE) > 0,
            useContactFuse = tank.contactFuseActive && tank.gearOf(GearId.CONTACT_TRIGGER) > 0,
        )
        return true
    }

    private fun executeShot(
        tank: TankState,
        weaponId: WeaponId,
        useGuidance: Boolean,
        useContactFuse: Boolean,
    ) {
        val spec = OrdnanceCatalog.weapon(weaponId)
        if (!spec.infinite) {
            val cur = tank.ammoOf(weaponId)
            tank.weaponAmmo[weaponId] = (cur - 1).coerceAtLeast(0)
            if ((tank.weaponAmmo[weaponId] ?: 0) == 0) {
                tank.selectedWeapon = WeaponId.LIGHT_SHELL
            }
        }
        if (useGuidance && tank.gearOf(GearId.HEAT_GUIDANCE) > 0) {
            tank.gearCounts[GearId.HEAT_GUIDANCE] = tank.gearOf(GearId.HEAT_GUIDANCE) - 1
            if (tank.gearOf(GearId.HEAT_GUIDANCE) == 0) tank.guidanceActive = false
        }
        if (useContactFuse && tank.gearOf(GearId.CONTACT_TRIGGER) > 0) {
            tank.gearCounts[GearId.CONTACT_TRIGGER] = tank.gearOf(GearId.CONTACT_TRIGGER) - 1
            if (tank.gearOf(GearId.CONTACT_TRIGGER) == 0) tank.contactFuseActive = false
        }

        val heavy = spec.blastRadius >= 45f || spec.behavior == WeaponBehavior.MIRV_SPLIT
        val rad = tank.angleDeg * (PI.toFloat() / 180f)
        val muzzleX = tank.x + cos(rad) * 18f
        val muzzleY = tank.y + 10f + sin(rad) * 18f
        tank.recoilTimer = if (heavy) 0.24f else 0.16f
        tank.muzzleFlashTimer = if (heavy) 0.12f else 0.08f
        if (spec.behavior != WeaponBehavior.SELF_CLEARING && spec.behavior != WeaponBehavior.LASER_BEAM) {
            val recoilKick = if (heavy) 24f else 10f
            tank.vx -= cos(rad) * recoilKick
        }
        eventQueue.add(SimEvent.Fired(tank.index, weaponId, heavy, muzzleX, muzzleY, tank.angleDeg))

        // Instant self-clearing blast (Self Unbury / Riot Charge)
        if (spec.behavior == WeaponBehavior.SELF_CLEARING) {
            val caches = mutableListOf<Pair<Float, Float>>()
            terrain.carveCrater(tank.x, tank.y + 8f, spec.blastRadius, vaporizeBedrock = true, breachedCaches = caches)
            shockwaves.add(ShockwaveFx(tank.x, tank.y + 8f, spec.blastRadius, 0.35f, 0.35f, 0x22D3EE))
            eventQueue.add(SimEvent.Explosion(tank.x, tank.y + 8f, spec.blastRadius, isNuke = false))
            triggerBreachedCaches(caches, tank.index)
            settleTimer = 0.3f
            return
        }

        // Instant Beam Cannon (Laser)
        if (spec.behavior == WeaponBehavior.LASER_BEAM) {
            fireLaserBeam(tank, spec)
            settleTimer = 0.45f
            return
        }

        val (vx0, vy0) = BallisticsSystem.initialVelocity(tank.angleDeg, tank.power)

        tank.ghostArc.clear()

        val bounces = when (currentWallMode) {
            WallMode.PADDED -> 4
            WallMode.RUBBER, WallMode.SPRING -> 6
            else -> 0
        }

        projectiles.add(
            ProjectileState(
                id = nextEntityId++,
                ownerIndex = tank.index,
                weaponId = weaponId,
                x = muzzleX,
                y = muzzleY,
                vx = vx0,
                vy = vy0,
                bouncesRemaining = bounces,
                hopsRemaining = spec.bounces,
                guidance = useGuidance,
                contactFuse = useContactFuse,
            )
        )
    }

    private fun fireLaserBeam(shooter: TankState, spec: WeaponSpec) {
        val rad = shooter.angleDeg * (PI.toFloat() / 180f)
        val dx = cos(rad)
        val dy = sin(rad)
        val startX = shooter.x + dx * 18f
        val startY = shooter.y + 10f + dy * 18f
        var endX = startX
        var endY = startY
        val maxDist = 1400f
        var hitAegis = false
        val hitTanks = mutableSetOf<Int>()

        var dist = 0f
        while (dist <= maxDist) {
            val wx = startX + dx * dist
            val wy = startY + dy * dist
            if (wx < 0f || wx > TerrainField.WORLD_W || wy < 0f || wy > TerrainField.WORLD_H) {
                endX = wx.coerceIn(0f, TerrainField.WORLD_W)
                endY = wy.coerceIn(0f, TerrainField.WORLD_H)
                break
            }
            for (t in tanks) {
                if (!t.alive || t.index == shooter.index) continue
                val tx = wx - t.x
                val ty = wy - (t.y + 9f)
                if (tx * tx + ty * ty <= BallisticsSystem.SHIELD_HIT_RADIUS * BallisticsSystem.SHIELD_HIT_RADIUS) {
                    if (t.shieldHp > 0 && t.shieldType.laserImmune) {
                        // Aegis Core stops laser beam
                        t.shieldHp = (t.shieldHp - 25).coerceAtLeast(0)
                        val broken = t.shieldHp == 0
                        if (broken) t.shieldType = ShieldType.NONE
                        eventQueue.add(SimEvent.ShieldHit(t.index, ricochet = true, wx, wy))
                        if (broken) {
                            eventQueue.add(SimEvent.ShieldBroken(t.index, t.x, t.y + 10f))
                            eventQueue.add(SimEvent.DamagePopup(t.x, t.y + 38f, "SHIELD DOWN!", 0x22D3EE))
                        } else {
                            eventQueue.add(SimEvent.DamagePopup(t.x, t.y + 38f, "BLOCKED!", 0x22D3EE))
                        }
                        endX = wx
                        endY = wy
                        hitAegis = true
                        break
                    } else if (t.index !in hitTanks && tx * tx + ty * ty <= BallisticsSystem.TANK_HIT_RADIUS * BallisticsSystem.TANK_HIT_RADIUS) {
                        // Laser pierces standard shields and hits each tank along the beam at most once
                        hitTanks.add(t.index)
                        applyHullDamage(t, spec.maxDamage, shooter.index)
                    }
                }
            }
            if (hitAegis) break
            endX = wx
            endY = wy
            dist += 6f
        }

        terrain.carveLine(startX, startY, endX, endY, halfThicknessWorld = 4.5f)
        laserBeams.add(LaserBeamFx(startX, startY, endX, endY))
        eventQueue.add(SimEvent.LaserZap(startX, startY, endX, endY))
    }

    fun stepFrame(rawDt: Float) {
        if (phase != GamePhase.PLAYING) return
        val dt = rawDt.coerceIn(0f, MAX_RAW_DT)
        val scaledDt = if (turnResolving || !(activeTank()?.isHuman ?: true)) {
            dt * fastForwardMultiplier.toFloat()
        } else {
            dt
        }
        accumulator += scaledDt
        var steps = 0
        while (accumulator >= STEP && steps < MAX_SUBSTEPS * fastForwardMultiplier) {
            stepFixed(STEP)
            accumulator -= STEP
            steps++
        }
        if (steps >= MAX_SUBSTEPS * fastForwardMultiplier) {
            accumulator = 0f
        }
    }

    /**
     * Single deterministic 1/60s simulation tick. Public for direct unit tests.
     */
    fun stepFixed(dt: Float = STEP) {
        if (phase != GamePhase.PLAYING) return

        // Update transient visual FX lifetimes
        updateVisualFx(dt)

        // Step active napalm embers
        stepNapalmEmbers(dt)

        // Step supply crates
        stepSupplyCrates(dt)

        // Step falling dirt
        if (config.fallingDirtEnabled && terrain.hasActiveSlump) {
            val moved = terrain.stepFallingDirt(cellsPerTick = 2)
            if (moved > 0 && turnCounter >= 0) {
                eventQueue.add(SimEvent.DirtSlump(moved))
            }
        }

        // Step tank gravity & parachutes
        stepFallingTanks(dt)

        // Step projectiles
        if (projectiles.isNotEmpty()) {
            stepProjectiles(dt)
        }

        // AI turn thinking
        val active = activeTank()
        if (!turnResolving && active != null && active.alive && !active.isHuman &&
            projectiles.isEmpty() && !active.falling
        ) {
            aiThinkTimer -= dt
            if (aiThinkTimer <= 0f) {
                val plan = TankAiSystem.chooseShot(
                    active, tanks, terrain, valleyWind, config.gravity, config.viscosity,
                    currentWallMode, currentWeather, rng,
                )
                active.angleDeg = plan.angleDeg
                active.power = plan.power
                active.selectedWeapon = plan.weaponId
                active.guidanceActive = plan.useGuidance
                fireCurrentTank()
            }
        }

        // Check if turn resolution is finished
        if (turnResolving && projectiles.isEmpty() && napalmEmbers.isEmpty() &&
            (!config.fallingDirtEnabled || !terrain.hasActiveSlump) &&
            tanks.none { it.alive && (it.falling || abs(it.vx) > 8f) }
        ) {
            settleTimer -= dt
            if (settleTimer <= 0f) {
                turnResolving = false
                advanceTurnAfterResolution()
            }
        }
    }

    private fun updateVisualFx(dt: Float) {
        val beamIter = laserBeams.iterator()
        while (beamIter.hasNext()) {
            val b = beamIter.next()
            b.life -= dt
            if (b.life <= 0f) beamIter.remove()
        }
        val waveIter = shockwaves.iterator()
        while (waveIter.hasNext()) {
            val w = waveIter.next()
            w.life -= dt
            if (w.life <= 0f) waveIter.remove()
        }
    }

    private fun stepProjectiles(dt: Float) {
        val newlySpawned = mutableListOf<ProjectileState>()
        val iter = projectiles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            if (!p.alive) {
                iter.remove()
                continue
            }
            val wasBurrowing = p.burrowing
            val outcome = BallisticsSystem.stepProjectile(
                proj = p,
                dt = dt,
                terrain = terrain,
                tanks = tanks,
                valleyWind = valleyWind,
                gravity = config.gravity,
                viscosity = config.viscosity,
                wallMode = currentWallMode,
                weather = currentWeather,
            )
            when (outcome) {
                BallisticsSystem.StepOutcome.InFlight -> {
                    if (p.burrowing) {
                        p.burrowSfxTimer -= dt
                        if (!wasBurrowing || p.burrowSfxTimer <= 0f) {
                            eventQueue.add(SimEvent.Burrow(p.x, p.y))
                            p.burrowSfxTimer = 0.14f
                        }
                    } else if (!p.whistled && !p.isSubmunition && !p.rolling &&
                        p.vy < -175f && p.y > 110f &&
                        OrdnanceCatalog.weapon(p.weaponId).behavior != WeaponBehavior.TRACER
                    ) {
                        p.whistled = true
                        eventQueue.add(SimEvent.ShellWhistle(p.x, p.y))
                    }
                }
                is BallisticsSystem.StepOutcome.Bounce -> {
                    if (outcome.shieldTankIndex >= 0) {
                        eventQueue.add(SimEvent.ShieldHit(outcome.shieldTankIndex, ricochet = true, outcome.x, outcome.y))
                        eventQueue.add(SimEvent.DamagePopup(outcome.x, outcome.y + 24f, "RICOCHET!", 0x22D3EE))
                        if (outcome.shieldBroken) {
                            eventQueue.add(SimEvent.ShieldBroken(outcome.shieldTankIndex, outcome.x, outcome.y))
                        }
                    } else {
                        eventQueue.add(SimEvent.Bounce(outcome.x, outcome.y))
                    }
                }
                is BallisticsSystem.StepOutcome.Split -> {
                    p.hasSplit = true
                    p.alive = false
                    iter.remove()
                    eventQueue.add(SimEvent.MirvSplit(outcome.x, outcome.y))
                    spawnSplitSubmunitions(p, outcome.x, outcome.y, newlySpawned)
                }
                is BallisticsSystem.StepOutcome.Detonate -> {
                    if (p.recordGhost && p.trail.isNotEmpty()) {
                        tanks.getOrNull(p.ownerIndex)?.let { owner ->
                            owner.ghostArc.clear()
                            owner.ghostArc.addAll(p.trail)
                        }
                    }
                    // Record AI miss for BRACKET personality
                    val owner = tanks.getOrNull(p.ownerIndex)
                    if (owner != null && !owner.isHuman && owner.resolvedAiPersonality == AiPersonality.BRACKET) {
                        val nearestEnemy = tanks.filter { it.alive && it.index != owner.index }
                            .minByOrNull { abs(it.x - outcome.x) }
                        if (nearestEnemy != null) {
                            TankAiSystem.recordShotMiss(owner, nearestEnemy.index, outcome.x, nearestEnemy.x)
                        }
                    }

                    val hopAgain = resolveProjectileDetonation(p, outcome.x, outcome.y, outcome.hitTankIndex, newlySpawned)
                    if (!hopAgain) {
                        p.alive = false
                        iter.remove()
                    }
                }
                is BallisticsSystem.StepOutcome.OutOfBounds -> {
                    if (p.recordGhost && p.trail.isNotEmpty()) {
                        tanks.getOrNull(p.ownerIndex)?.let { owner ->
                            owner.ghostArc.clear()
                            owner.ghostArc.addAll(p.trail)
                        }
                    }
                    val owner = tanks.getOrNull(p.ownerIndex)
                    if (owner != null && !owner.isHuman && owner.resolvedAiPersonality == AiPersonality.BRACKET) {
                        val nearestEnemy = tanks.filter { it.alive && it.index != owner.index }
                            .minByOrNull { abs(it.x - outcome.x) }
                        if (nearestEnemy != null) {
                            TankAiSystem.recordShotMiss(owner, nearestEnemy.index, outcome.x, nearestEnemy.x)
                        }
                    }
                    p.alive = false
                    iter.remove()
                }
            }
        }
        if (newlySpawned.isNotEmpty()) {
            projectiles.addAll(newlySpawned)
        }
    }

    private fun spawnSplitSubmunitions(
        parent: ProjectileState,
        x: Float,
        y: Float,
        out: MutableList<ProjectileState>,
    ) {
        val spec = OrdnanceCatalog.weapon(parent.weaponId)
        val count = spec.subMunitions.coerceAtLeast(3)
        val isChaos = spec.behavior == WeaponBehavior.CHAOS_SPLIT
        for (i in 0 until count) {
            val offsetRatio = (i - (count - 1) * 0.5f) / (count * 0.5f).coerceAtLeast(1f)
            val spreadVx = if (isChaos) {
                rng.nextFloat(-180f, 180f)
            } else {
                parent.vx + offsetRatio * 105f
            }
            val spreadVy = if (isChaos) {
                rng.nextFloat(40f, 220f)
            } else {
                parent.vy - abs(offsetRatio) * 20f
            }
            out.add(
                ProjectileState(
                    id = nextEntityId++,
                    ownerIndex = parent.ownerIndex,
                    weaponId = parent.weaponId,
                    x = x,
                    y = y,
                    vx = spreadVx,
                    vy = spreadVy,
                    bouncesRemaining = if (isChaos) 2 else parent.bouncesRemaining,
                    hasSplit = true,
                    isSubmunition = true,
                    guidance = parent.guidance,
                    recordGhost = false,
                )
            )
        }
    }

    /**
     * Applies weapon detonation effects. Returns true if the projectile survived to hop again (Skipper).
     */
    private fun resolveProjectileDetonation(
        proj: ProjectileState,
        x: Float,
        y: Float,
        hitTankIndex: Int,
        outSpawned: MutableList<ProjectileState>,
    ): Boolean {
        val spec = OrdnanceCatalog.weapon(proj.weaponId)
        val owner = tanks.getOrNull(proj.ownerIndex)
        val hitTank = if (hitTankIndex >= 0) tanks.getOrNull(hitTankIndex) else null
        // Anchor craters closer to the ground on direct tank impacts so shells hitting the upper
        // hull still carve a clear Scorched-Earth crater beneath the target tank.
        val craterY = if (hitTank != null) {
            if (hitTank.shieldHp <= 0) minOf(y, hitTank.y + 4f) else minOf(y, hitTank.y + 8f)
        } else {
            y
        }

        // Collect supply crates hit by blast
        for (crate in crates) {
            if (!crate.alive) continue
            val dx = crate.x - x
            val dy = crate.y - y
            if (dx * dx + dy * dy <= (spec.blastRadius + 16f) * (spec.blastRadius + 16f)) {
                if (owner != null) grantCrateToTank(crate, owner)
            }
        }

        when (spec.behavior) {
            WeaponBehavior.TRACER -> {
                shockwaves.add(ShockwaveFx(x, y, 12f, 0.25f, 0.25f, 0x94A3B8))
                settleTimer = 0.2f
                return false
            }
            WeaponBehavior.DIRT_MOUND -> {
                terrain.addDirtMound(x, y, spec.blastRadius)
                shockwaves.add(ShockwaveFx(x, y, spec.blastRadius, 0.30f, 0.30f, 0x34D399))
                eventQueue.add(SimEvent.DirtMound(x, y))
                settleTimer = 0.35f
                return false
            }
            WeaponBehavior.LIQUID_DIRT -> {
                terrain.pourLiquidDirt(x, y + 6f, particleCount = 420, rng = rng)
                shockwaves.add(ShockwaveFx(x, y, spec.blastRadius, 0.35f, 0.35f, 0x34D399))
                eventQueue.add(SimEvent.DirtMound(x, y))
                settleTimer = 0.45f
                return false
            }
            WeaponBehavior.BRIDGE_DEPLOY -> {
                terrain.deployBridge(x, y, halfWidthWorld = spec.blastRadius * 0.5f)
                shockwaves.add(ShockwaveFx(x, y, 36f, 0.30f, 0.30f, 0x22D3EE))
                eventQueue.add(SimEvent.BridgeDeployed(x, y))
                settleTimer = 0.35f
                return false
            }
            WeaponBehavior.TUNNEL_DIGGER, WeaponBehavior.TERRAIN_VAPORIZE -> {
                val caches = mutableListOf<Pair<Float, Float>>()
                terrain.carveCrater(x, y, spec.blastRadius, vaporizeBedrock = true, breachedCaches = caches)
                shockwaves.add(ShockwaveFx(x, y, spec.blastRadius, 0.32f, 0.32f, 0xF59E0B))
                eventQueue.add(SimEvent.Explosion(x, y, spec.blastRadius, isNuke = false))
                triggerBreachedCaches(caches, proj.ownerIndex)
                settleTimer = 0.4f
                return false
            }
            WeaponBehavior.NAPALM -> {
                val caches = mutableListOf<Pair<Float, Float>>()
                terrain.carveCrater(x, craterY, spec.blastRadius * 0.65f, vaporizeBedrock = false, breachedCaches = caches)
                applyBlastDamage(x, y, spec.blastRadius, spec.maxDamage, proj.ownerIndex, isPlasma = false, knockbackScale = 0.5f)
                val emberCount = if (proj.weaponId == WeaponId.INFERNO_GEL) 18 else 12
                for (i in 0 until emberCount) {
                    napalmEmbers.add(
                        NapalmEmber(
                            x = (x + rng.nextFloat(-18f, 18f)).coerceIn(4f, TerrainField.WORLD_W - 4f),
                            y = y + rng.nextFloat(2f, 14f),
                            vx = rng.nextFloat(-55f, 55f),
                            life = if (proj.weaponId == WeaponId.INFERNO_GEL) 2.6f else 1.8f,
                            damagePerTick = if (proj.weaponId == WeaponId.INFERNO_GEL) 5 else 3,
                            ownerIndex = proj.ownerIndex,
                        )
                    )
                }
                eventQueue.add(SimEvent.NapalmSplash(x, y))
                triggerBreachedCaches(caches, proj.ownerIndex)
                settleTimer = 0.4f
                return false
            }
            WeaponBehavior.SKIPPER -> {
                val caches = mutableListOf<Pair<Float, Float>>()
                terrain.carveCrater(x, craterY, spec.blastRadius, vaporizeBedrock = false, breachedCaches = caches)
                applyBlastDamage(x, y, spec.blastRadius, spec.maxDamage, proj.ownerIndex, isPlasma = false, knockbackScale = 0.85f)
                shockwaves.add(ShockwaveFx(x, y, spec.blastRadius, 0.25f, 0.25f, 0xF59E0B))
                eventQueue.add(SimEvent.Explosion(x, y, spec.blastRadius, isNuke = false))
                triggerBreachedCaches(caches, proj.ownerIndex)

                if (proj.hopsRemaining > 0) {
                    proj.hopsRemaining--
                    val (nx, ny) = terrain.surfaceNormal(x, y)
                    proj.x = x + nx * 4f
                    proj.y = y + maxOf(6f, ny * 8f)
                    val hopVx = if (abs(proj.vx) < 40f) 95f else proj.vx * 0.72f + nx * 55f
                    proj.vx = hopVx
                    proj.vy = (185f + ny * 35f).coerceIn(150f, 230f)
                    eventQueue.add(SimEvent.Bounce(proj.x, proj.y))
                    return true
                }
                settleTimer = 0.35f
                return false
            }
            else -> {
                val vaporizeBedrock = spec.blastRadius >= 34f || spec.behavior == WeaponBehavior.SANDHOG_DRILL
                val caches = mutableListOf<Pair<Float, Float>>()
                terrain.carveCrater(x, craterY, spec.blastRadius, vaporizeBedrock = vaporizeBedrock, breachedCaches = caches)

                var dmg = spec.maxDamage
                if (spec.behavior == WeaponBehavior.PLASMA_ORB && owner != null && owner.gearOf(GearId.POWER_CELL) > 0) {
                    owner.gearCounts[GearId.POWER_CELL] = owner.gearOf(GearId.POWER_CELL) - 1
                    dmg += 25
                }
                applyBlastDamage(
                    x = x,
                    y = y,
                    radius = spec.blastRadius,
                    maxDamage = dmg,
                    attackerIndex = proj.ownerIndex,
                    isPlasma = spec.behavior == WeaponBehavior.PLASMA_ORB,
                    knockbackScale = spec.knockbackImpulse,
                )

                val isNuke = spec.blastRadius >= 55f
                val color = if (isNuke) 0xFB7185 else 0xF59E0B
                shockwaves.add(ShockwaveFx(x, y, spec.blastRadius, 0.38f, 0.38f, color))
                eventQueue.add(SimEvent.Explosion(x, y, spec.blastRadius, isNuke = isNuke))
                triggerBreachedCaches(caches, proj.ownerIndex)
                settleTimer = 0.42f
                return false
            }
        }
    }

    private fun triggerBreachedCaches(caches: List<Pair<Float, Float>>, ownerIndex: Int) {
        for ((cx, cy) in caches) {
            terrain.carveCrater(cx, cy, 38f, vaporizeBedrock = true, breachedCaches = null)
            applyBlastDamage(cx, cy, 42f, 55, ownerIndex, isPlasma = false)
            shockwaves.add(ShockwaveFx(cx, cy, 42f, 0.40f, 0.40f, 0xF59E0B))
            eventQueue.add(SimEvent.Explosion(cx, cy, 42f, isNuke = false))
        }
    }

    private fun applyBlastDamage(
        x: Float,
        y: Float,
        radius: Float,
        maxDamage: Int,
        attackerIndex: Int,
        isPlasma: Boolean,
        knockbackScale: Float = 1.0f,
    ) {
        if (maxDamage <= 0) return
        val effectiveRadius = radius + BallisticsSystem.TANK_HIT_RADIUS
        for (tank in tanks) {
            if (!tank.alive) continue
            val dx = tank.x - x
            val dy = (tank.y + 8f) - y
            val dist = sqrt(dx * dx + dy * dy)
            if (dist > effectiveRadius) continue

            val falloff = (1f - (dist / effectiveRadius) * 0.72f).coerceIn(0.25f, 1.0f)
            var rawDmg = (maxDamage * falloff).roundToInt().coerceAtLeast(1)
            val attacker = tanks.getOrNull(attackerIndex)
            val hadShield = tank.shieldHp > 0

            if (tank.shieldHp > 0) {
                val shieldAbsorb = minOf(tank.shieldHp, if (isPlasma) (rawDmg * 1.2f).roundToInt() else rawDmg)
                tank.shieldHp -= shieldAbsorb
                rawDmg = (rawDmg - shieldAbsorb).coerceAtLeast(0)
                val shieldBroken = tank.shieldHp == 0
                if (shieldBroken) {
                    tank.shieldType = ShieldType.NONE
                }
                eventQueue.add(SimEvent.ShieldHit(tank.index, ricochet = false, tank.x, tank.y + 10f))
                if (shieldBroken) {
                    eventQueue.add(SimEvent.ShieldBroken(tank.index, tank.x, tank.y + 10f))
                    eventQueue.add(SimEvent.DamagePopup(tank.x, tank.y + 44f, "SHIELD DOWN!", 0x22D3EE))
                } else {
                    eventQueue.add(SimEvent.DamagePopup(tank.x, tank.y + 40f, "-$shieldAbsorb SHD", 0x22D3EE))
                }
                if (attacker != null && attacker.index != tank.index) {
                    economy.awardDamageCash(attacker, hullDmg = 0, shieldDmg = shieldAbsorb)
                }
            }

            if (rawDmg > 0) {
                applyHullDamage(tank, rawDmg, attackerIndex)
            }

            // Deterministic 16-bit radial shockwave knockback for surviving tanks
            if (tank.alive && knockbackScale > 0f) {
                val shieldDamp = if (hadShield) 0.45f else 1.0f
                val impulse = (radius * 2.15f * knockbackScale * falloff * shieldDamp).coerceIn(0f, 220f)
                if (impulse >= 24f) {
                    val safeDist = dist.coerceAtLeast(4f)
                    val nx = if (dist < 4f) (if (tank.x < TerrainField.WORLD_W * 0.5f) 0.4f else -0.4f) else (dx / safeDist)
                    tank.vx = (tank.vx + nx * impulse * 0.72f).coerceIn(-210f, 210f)
                    if (impulse >= 72f && !tank.falling) {
                        tank.vy = maxOf(tank.vy, (impulse * 0.52f).coerceAtMost(135f))
                        tank.falling = true
                        tank.fallStartY = tank.y
                        tank.parachuteOpen = false
                    }
                    eventQueue.add(SimEvent.TankKnocked(tank.index, tank.x, tank.y, impulse))
                }
            }
        }
    }

    private fun applyHullDamage(target: TankState, amount: Int, attackerIndex: Int, popupColorRgb: Int = 0xFB7185) {
        if (!target.alive || amount <= 0) return
        val dealt = minOf(target.hp, amount)
        target.hp -= dealt
        target.clampAim()
        if (attackerIndex >= 0 && attackerIndex != target.index) {
            target.lastAttackerIndex = attackerIndex
        }
        val attacker = tanks.getOrNull(attackerIndex)
        if (attacker != null && attacker.index != target.index) {
            economy.awardDamageCash(attacker, hullDmg = dealt, shieldDmg = 0)
        }
        eventQueue.add(SimEvent.DamagePopup(target.x, target.y + 36f, "-$dealt", popupColorRgb))
        if (target.hp <= 0) {
            target.hp = 0
            if (attacker != null && attacker.index != target.index) {
                economy.awardKillBounty(attacker)
            }
            // Destroyed tanks cook off and blast a charred crater beneath their wreck.
            terrain.carveCrater(target.x, target.y, 26f, vaporizeBedrock = false, breachedCaches = null)
            eventQueue.add(SimEvent.TankDestroyed(target.index, attackerIndex, target.x, target.y + 8f))
            eventQueue.add(SimEvent.DamagePopup(target.x, target.y + 52f, "DESTROYED!", 0xF59E0B))
        }
    }

    private fun stepNapalmEmbers(dt: Float) {
        if (napalmEmbers.isEmpty()) return
        val iter = napalmEmbers.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            e.life -= dt
            e.tickTimer += dt
            if (e.life <= 0f) {
                iter.remove()
                continue
            }
            val nx = (e.x + e.vx * dt).coerceIn(4f, TerrainField.WORLD_W - 4f)
            val leftY = terrain.supportYUnderTank((nx - 3f).coerceIn(2f, TerrainField.WORLD_W - 2f), e.y + 8f)
            val rightY = terrain.supportYUnderTank((nx + 3f).coerceIn(2f, TerrainField.WORLD_W - 2f), e.y + 8f)
            e.vx += ((leftY - rightY) * 14f) * dt
            e.vx *= 0.96f
            e.x = nx
            e.y = terrain.supportYUnderTank(e.x, e.y + 8f) + 2f

            if (e.tickTimer >= 0.35f) {
                e.tickTimer = 0f
                for (tank in tanks) {
                    if (!tank.alive) continue
                    val dx = tank.x - e.x
                    val dy = tank.y - e.y
                    if (dx * dx + dy * dy <= 20f * 20f) {
                        applyHullDamage(tank, e.damagePerTick, e.ownerIndex)
                        if (tank.alive && tank.burnTurnsRemaining == 0) {
                            tank.burnTurnsRemaining = 2
                            tank.burnDamagePerTurn = 6
                        }
                    }
                }
            }
        }
    }

    private fun stepSupplyCrates(dt: Float) {
        for (crate in crates) {
            if (!crate.alive) continue
            val support = terrain.supportYUnderTank(crate.x, crate.y + 4f)
            if (crate.y > support) {
                crate.y = (crate.y + crate.vy * dt).coerceAtLeast(support)
                crate.landed = crate.y <= support
            } else {
                crate.y = support
                crate.landed = true
            }
            for (tank in tanks) {
                if (!tank.alive) continue
                val dx = tank.x - crate.x
                val dy = tank.y - crate.y
                if (dx * dx + dy * dy <= 22f * 22f) {
                    grantCrateToTank(crate, tank)
                    break
                }
            }
        }
        crates.removeAll { !it.alive }
    }

    private fun grantCrateToTank(crate: SupplyCrate, tank: TankState) {
        if (!crate.alive) return
        crate.alive = false
        tank.cash += crate.rewardCash
        var label = "+${formatCurrency(crate.rewardCash)}"
        crate.bonusWeapon?.let { w ->
            tank.weaponAmmo[w] = (tank.weaponAmmo[w] ?: 0) + 1
            label = "${OrdnanceCatalog.weapon(w).shortName} +1"
        }
        crate.bonusGear?.let { g ->
            tank.gearCounts[g] = (tank.gearCounts[g] ?: 0) + 1
            label = "${OrdnanceCatalog.gear(g).shortName} +1"
        }
        eventQueue.add(SimEvent.CrateCollected(tank.index, label, crate.x, crate.y))
        eventQueue.add(SimEvent.DamagePopup(tank.x, tank.y + 42f, label, 0x34D399))
    }

    private fun stepFallingTanks(dt: Float) {
        for (tank in tanks) {
            if (tank.recoilTimer > 0f) tank.recoilTimer = (tank.recoilTimer - dt).coerceAtLeast(0f)
            if (tank.muzzleFlashTimer > 0f) tank.muzzleFlashTimer = (tank.muzzleFlashTimer - dt).coerceAtLeast(0f)
            if (!tank.alive) continue

            // Horizontal sliding / knockback velocity with ground friction & cliff clamping
            if (abs(tank.vx) > 2f) {
                val nx = (tank.x + tank.vx * dt).coerceIn(24f, TerrainField.WORLD_W - 24f)
                val stepSupport = terrain.supportYUnderTank(nx, tank.y, maxClimbCells = 6)
                if (!tank.falling && stepSupport - tank.y > 16f) {
                    // Hit steep cliff face -> arrest slide with subtle rebound
                    tank.vx = -tank.vx * 0.25f
                } else {
                    tank.wheelPhase += (nx - tank.x) * 0.45f
                    tank.x = nx
                    if (!tank.falling && stepSupport <= tank.y + 12f && stepSupport >= tank.y - 6f) {
                        tank.y = stepSupport
                    }
                    checkCratePickups(tank)
                }
                val drag = if (tank.falling) 0.992f else 0.78f
                tank.vx *= drag
                if (abs(tank.vx) < 2f) tank.vx = 0f
            }

            val support = terrain.supportYUnderTank(tank.x, tank.y, maxClimbCells = 3)
            if (tank.y > support + 1.5f || tank.vy > 0f) {
                if (!tank.falling) {
                    tank.falling = true
                    tank.fallStartY = tank.y
                    tank.vy = 0f
                    tank.parachuteOpen = false
                }
                if (tank.y > tank.fallStartY) {
                    tank.fallStartY = tank.y
                }
                val fallDist = tank.fallStartY - tank.y
                if (fallDist > 28f && tank.vy < 0f && !tank.parachuteOpen && tank.gearOf(GearId.CHUTE_PACK) > 0) {
                    tank.gearCounts[GearId.CHUTE_PACK] = tank.gearOf(GearId.CHUTE_PACK) - 1
                    tank.parachuteOpen = true
                    eventQueue.add(SimEvent.ParachuteOpen(tank.index, tank.x, tank.y + 18f))
                }
                tank.vy -= 380f * dt
                if (tank.parachuteOpen && tank.vy < -55f) {
                    tank.vy = -55f
                }
                tank.y += tank.vy * dt
                val targetTilt = if (tank.parachuteOpen) 0f else (tank.vx * 0.10f).coerceIn(-18f, 18f)
                tank.hullAngleDeg += (targetTilt - tank.hullAngleDeg) * (dt * 6f).coerceIn(0f, 1f)
                if (tank.y <= support && tank.vy <= 0f) {
                    landTank(tank, support)
                }
            } else {
                if (tank.falling) {
                    landTank(tank, support)
                } else {
                    tank.y = support
                }
                val targetSlope = terrain.terrainSlopeAngleDeg(tank.x, tank.y)
                tank.hullAngleDeg += (targetSlope - tank.hullAngleDeg) * (dt * 12f).coerceIn(0f, 1f)
            }
        }
    }

    private fun landTank(tank: TankState, supportY: Float) {
        val totalDrop = (tank.fallStartY - supportY).coerceAtLeast(0f)
        val impactSpeed = abs(tank.vy)
        tank.y = supportY
        tank.vy = 0f
        tank.vx *= 0.45f
        var fallDmg = 0
        if (!tank.parachuteOpen && totalDrop > 28f) {
            fallDmg = ((totalDrop - 28f) * 0.85f).roundToInt().coerceIn(4, 65)
            applyHullDamage(tank, fallDmg, -1, popupColorRgb = 0xF59E0B)
        }
        eventQueue.add(SimEvent.TankLanded(tank.index, tank.x, supportY, impactSpeed, fallDmg))
        tank.hullAngleDeg = terrain.terrainSlopeAngleDeg(tank.x, supportY)
        tank.falling = false
        tank.parachuteOpen = false
    }

    private fun checkCratePickups(tank: TankState) {
        for (crate in crates) {
            if (!crate.alive) continue
            val dx = tank.x - crate.x
            val dy = tank.y - crate.y
            if (dx * dx + dy * dy <= 22f * 22f) {
                grantCrateToTank(crate, tank)
            }
        }
        crates.removeAll { !it.alive }
    }

    private fun maybeSpawnSupplyCrate() {
        if (crates.size >= 2) return
        if (turnCounter > 0 && turnCounter % 3 == 0) {
            val wx = rng.nextFloat(120f, TerrainField.WORLD_W - 120f)
            val bonusWeapons = listOf(WeaponId.SPLIT_MIRV, WeaponId.TACTICAL_WARHEAD, WeaponId.DRILL_TORPEDO, WeaponId.SPAN_BRIDGE)
            val useGear = rng.nextBool(0.4f)
            crates.add(
                SupplyCrate(
                    id = nextEntityId++,
                    x = wx,
                    y = TerrainField.WORLD_H - 36f,
                    rewardCash = rng.nextInt(12, 25) * 100,
                    bonusWeapon = if (!useGear) bonusWeapons[rng.nextInt(bonusWeapons.size)] else null,
                    bonusGear = if (useGear) GearId.CHUTE_PACK else null,
                )
            )
        }
    }

    private fun advanceTurnAfterResolution() {
        val aliveTanks = tanks.filter { it.alive }
        if (aliveTanks.size <= 1) {
            roundWinnerIndex = aliveTanks.firstOrNull()?.index ?: -1
            economy.endRoundEconomy(tanks, roundWinnerIndex, config)
            fastForwardMultiplier = 1
            eventQueue.add(SimEvent.RoundEnded(roundWinnerIndex))

            if (currentRound >= config.totalRounds) {
                matchWinnerIndex = determineMatchWinner()
                phase = GamePhase.MATCH_OVER
                eventQueue.add(SimEvent.MatchEnded(matchWinnerIndex))
            } else {
                phase = GamePhase.ROUND_SUMMARY
            }
            return
        }

        turnCounter++
        // Slight per-turn wind shift
        valleyWind = (valleyWind + rng.nextFloat(-10f, 10f)).coerceIn(-config.maxWind, config.maxWind)
        maybeSpawnSupplyCrate()

        activeTankIndex = if (config.turnMode == TurnMode.SIMULTANEOUS) {
            findFirstAliveHumanOrAny()
        } else {
            findNextAliveTankIndex(activeTankIndex)
        }
        enterTurnForActiveTank()
    }

    private fun findFirstAliveTankIndex(start: Int): Int {
        for (offset in 0 until tanks.size) {
            val idx = (start + offset) % tanks.size
            if (tanks[idx].alive) return idx
        }
        return 0
    }

    private fun findNextAliveTankIndex(current: Int): Int {
        for (offset in 1..tanks.size) {
            val idx = (current + offset) % tanks.size
            if (tanks[idx].alive) return idx
        }
        return current
    }

    private fun findFirstAliveHumanOrAny(): Int {
        return tanks.firstOrNull { it.alive && it.isHuman }?.index
            ?: findFirstAliveTankIndex(0)
    }

    fun openArmoryFromRoundSummary() {
        // AI tanks shop automatically
        for (t in tanks) {
            if (!t.isHuman) {
                TankAiSystem.shopForAi(t, economy, config.freeMarketEnabled, rng)
            }
        }
        val firstHuman = tanks.firstOrNull { it.isHuman }?.index
        if (firstHuman == null) {
            beginRound(currentRound + 1)
        } else {
            activeShopTankIndex = firstHuman
            phase = GamePhase.ARMORY_SHOP
        }
    }

    fun finishArmoryForCurrentHuman() {
        val nextHuman = tanks.firstOrNull { it.index > activeShopTankIndex && it.isHuman }?.index
        if (nextHuman != null) {
            activeShopTankIndex = nextHuman
        } else {
            beginRound(currentRound + 1)
        }
    }

    fun buyWeaponInShop(weaponId: WeaponId): Boolean {
        val tank = activeShopTank() ?: return false
        return economy.buyWeapon(tank, weaponId, config.freeMarketEnabled)
    }

    fun buyGearInShop(gearId: GearId): Boolean {
        val tank = activeShopTank() ?: return false
        return economy.buyGear(tank, gearId, config.freeMarketEnabled)
    }

    fun autoEquipInShop(): Int {
        val tank = activeShopTank() ?: return 0
        return economy.autoEquip(tank, config.freeMarketEnabled)
    }

    private fun determineMatchWinner(): Int {
        val priceMap = economy.currentPriceMap(config.freeMarketEnabled)
        return tanks.maxByOrNull { economy.computeScore(it, config.scoringMode, priceMap) }?.index ?: 0
    }

    companion object {
        const val STEP = 1f / 60f
        const val MAX_RAW_DT = 0.05f
        const val MAX_SUBSTEPS = 4
    }
}
