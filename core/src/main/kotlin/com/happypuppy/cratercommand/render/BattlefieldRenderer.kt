package com.happypuppy.cratercommand.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.happypuppy.cratercommand.sim.ArenaSwipeLogic
import com.happypuppy.cratercommand.sim.ArenaSwipeMode
import com.happypuppy.cratercommand.sim.BallisticsSystem
import com.happypuppy.cratercommand.sim.BattlefieldCameraState
import com.happypuppy.cratercommand.sim.Biome
import com.happypuppy.cratercommand.sim.CraterEngine
import com.happypuppy.cratercommand.sim.GearId
import com.happypuppy.cratercommand.sim.OrdnanceCatalog
import com.happypuppy.cratercommand.sim.ShieldType
import com.happypuppy.cratercommand.sim.SimEvent
import com.happypuppy.cratercommand.sim.TankState
import com.happypuppy.cratercommand.sim.TankSymbol
import com.happypuppy.cratercommand.sim.TerrainField
import com.happypuppy.cratercommand.sim.WallMode
import com.happypuppy.cratercommand.sim.WeaponBehavior
import com.happypuppy.cratercommand.sim.WeaponId
import com.happypuppy.cratercommand.sim.WeatherFront
import com.happypuppy.cratercommand.ui.GameUiPalette
import com.happypuppy.cratercommand.ui.GameUiPrimitives
import com.happypuppy.cratercommand.ui.UiIcons
import com.happypuppy.cratercommand.ui.UiTypography
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Zero-allocation 16-bit battlefield renderer:
 * - Cover-aspect sky backdrop + subtle atmospheric horizon mist + drifting wind/weather motes
 * - Organic 16-bit stratified Pixmap terrain with multi-zone blast charring
 * - Slope-aligned tanks with ground contact shadows, barrel recoil, muzzle flashes, damage smoke
 * - Aspect-preserved projectile sprites with live weapon-specific smoke/spark contrails
 * - Layered 16-bit fireballs, rising smoke mushroom plumes, biome dirt clods, hollow shockwaves
 * - Floating 16-bit damage & status callout popups
 */
class BattlefieldRenderer(
    private val sprites: CraterSprites,
    private val fontScaleFactor: Float,
) {
    private val terrainRenderer = TerrainPixmapRenderer()
    private val layout = GlyphLayout()
    private val scratchColor = Color()
    private val scratchColor2 = Color()

    private enum class ParticleKind {
        DEBRIS,
        SPARK,
        CASING,
        SMOKE_PUFF,
    }

    private class Particle {
        var active = false
        var kind = ParticleKind.DEBRIS
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var size = 3f
        var endSize = 3f
        var rotDeg = 0f
        var rotSpeed = 0f
        var life = 0f
        var maxLife = 1f
        var gravity = 200f
        var windFactor = 0.25f
        val color = Color(Color.WHITE)
    }

    private val particles = Array(360) { Particle() }

    private class ExplosionSpriteFx {
        var active = false
        var x = 0f
        var y = 0f
        var radius = 32f
        var life = 0f
        var maxLife = 0.45f
        var isNuke = false
    }

    private val explosions = Array(20) { ExplosionSpriteFx() }

    private class FloatingPopup {
        var active = false
        var x = 0f
        var y = 0f
        var vy = 32f
        var life = 0f
        var maxLife = 1.05f
        var text = ""
        val color = Color(Color.WHITE)
    }

    private val popups = Array(24) { FloatingPopup() }

    private var shakeIntensity = 0f
    private var shakeTimer = 0f
    private var screenFlashAlpha = 0f
    private var animTime = 0f
    private var trailEmitAccum = 0f
    private var damageSmokeAccum = 0f
    private var currentBiome: Biome = Biome.ALPINE

    // Camera zoom/pan state inside 1280x720 world (+ upper sky headroom)
    private val cameraState = BattlefieldCameraState()
    var cameraZoom: Float
        get() = cameraState.cameraZoom
        set(value) { cameraState.cameraZoom = value }
    var cameraX: Float
        get() = cameraState.cameraX
        set(value) { cameraState.cameraX = value }
    var cameraY: Float
        get() = cameraState.cameraY
        set(value) { cameraState.cameraY = value }
    var swipeMode: ArenaSwipeMode
        get() = cameraState.swipeMode
        set(value) { cameraState.swipeMode = value }
    var manualCameraView: Boolean
        get() = cameraState.manualCameraView
        set(value) { cameraState.manualCameraView = value }

    // Precomputed 0..180 deg protractor arc table (18 segments, zero per-frame trig)
    private val protractorCos = FloatArray(19) { i -> cos((i * 10.0) * PI / 180.0).toFloat() }
    private val protractorSin = FloatArray(19) { i -> sin((i * 10.0) * PI / 180.0).toFloat() }
    private var cachedAimAngle = -1
    private var cachedAimPower = -1
    private var cachedAimBadge = ""

    fun isZoomedIn(viewW: Float, viewH: Float): Boolean =
        cameraState.isZoomedIn(viewW, viewH)

    fun isZoomedOut(viewW: Float, viewH: Float): Boolean =
        cameraState.isZoomedOut(viewW, viewH)

    fun canZoomOut(viewW: Float, viewH: Float): Boolean =
        cameraState.canZoomOut(viewW, viewH)

    fun canZoomIn(viewW: Float, viewH: Float): Boolean =
        cameraState.canZoomIn(viewW, viewH)

    fun isCameraModified(viewW: Float, viewH: Float, lowestAliveTankY: Float = BattlefieldCameraState.NO_TANK_Y): Boolean =
        cameraState.isCameraModified(viewW, viewH, lowestAliveTankY)

    fun zoomDisplayRatio(viewW: Float, viewH: Float): Float =
        cameraState.zoomDisplayRatio(viewW, viewH)

    fun resetCamera(viewW: Float, viewH: Float, lowestAliveTankY: Float = BattlefieldCameraState.NO_TANK_Y) {
        cameraState.resetCamera(viewW, viewH, lowestAliveTankY)
    }

    fun onShotFired(viewW: Float, viewH: Float) {
        cameraState.onShotFired(viewW, viewH)
    }

    fun onTurnChanged(viewW: Float, viewH: Float, lowestAliveTankY: Float = BattlefieldCameraState.NO_TANK_Y) {
        cameraState.onTurnChanged(viewW, viewH, lowestAliveTankY)
    }

    fun toggleSwipeMode(
        activeTankX: Float?,
        activeTankY: Float?,
        viewW: Float,
        viewH: Float,
        lowestAliveTankY: Float = BattlefieldCameraState.NO_TANK_Y,
    ) {
        cameraState.toggleSwipeMode(activeTankX, activeTankY, viewW, viewH, lowestAliveTankY)
    }

    fun computeFitZoom(viewW: Float, viewH: Float): Float =
        Companion.computeFitZoom(viewW, viewH)

    fun adjustCamera(deltaZoom: Float, deltaWorldX: Float, deltaWorldY: Float, viewW: Float, viewH: Float) {
        cameraState.adjustCamera(deltaZoom, deltaWorldX, deltaWorldY, viewW, viewH)
    }

    fun zoomStep(zoomOut: Boolean, viewW: Float, viewH: Float) {
        cameraState.zoomStep(zoomOut, viewW, viewH)
    }

    fun onResume() {
        terrainRenderer.onResume()
    }

    fun onSimEvents(events: List<SimEvent>, reducedMotion: Boolean) {
        val dirtCol = biomeDirtColor(currentBiome, scratchColor2)
        for (ev in events) {
            when (ev) {
                is SimEvent.Fired -> {
                    val rad = ev.angleDeg * (PI.toFloat() / 180f)
                    val dirX = cos(rad)
                    val dirY = sin(rad)
                    // Directional muzzle smoke plume
                    val puffCount = if (ev.heavy) 6 else 3
                    repeat(puffCount) { i ->
                        val spd = MathUtils.random(25f, if (ev.heavy) 95f else 60f)
                        val spread = MathUtils.random(-0.35f, 0.35f)
                        val vx = cos(rad + spread) * spd
                        val vy = sin(rad + spread) * spd + 14f
                        spawnParticle(
                            kind = ParticleKind.SMOKE_PUFF,
                            x = ev.x + dirX * (i * 2f),
                            y = ev.y + dirY * (i * 2f),
                            vx = vx,
                            vy = vy,
                            size = if (ev.heavy) 10f else 7f,
                            endSize = if (ev.heavy) 28f else 18f,
                            life = MathUtils.random(0.35f, 0.65f),
                            gravity = -22f,
                            windFactor = 0.7f,
                            color = scratchColor.set(0.86f, 0.88f, 0.92f, 0.72f),
                        )
                    }
                    // Hot muzzle sparks
                    repeat(if (ev.heavy) 10 else 5) {
                        val spread = MathUtils.random(-0.45f, 0.45f)
                        val spd = MathUtils.random(90f, 210f)
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = ev.x,
                            y = ev.y,
                            vx = cos(rad + spread) * spd,
                            vy = sin(rad + spread) * spd,
                            size = 2.6f,
                            endSize = 1.2f,
                            life = MathUtils.random(0.14f, 0.28f),
                            gravity = 220f,
                            windFactor = 0.1f,
                            color = GameUiPalette.ACCENT_WARN,
                        )
                    }
                    // Spinning brass shell casing ejected backward from turret breech
                    val ejectDir = if (ev.angleDeg <= 90) -1f else 1f
                    spawnParticle(
                        kind = ParticleKind.CASING,
                        x = ev.x - dirX * 12f,
                        y = ev.y - dirY * 8f + 4f,
                        vx = ejectDir * MathUtils.random(35f, 65f),
                        vy = MathUtils.random(70f, 115f),
                        size = 3.2f,
                        endSize = 3.2f,
                        life = 0.75f,
                        gravity = 320f,
                        windFactor = 0.05f,
                        color = scratchColor.set(0.96f, 0.78f, 0.24f, 1f),
                    )
                    if (!reducedMotion && ev.heavy) {
                        shakeIntensity = max(shakeIntensity, 4.2f)
                        shakeTimer = max(shakeTimer, 0.14f)
                    }
                }
                is SimEvent.MirvSplit -> {
                    repeat(8) { i ->
                        val ang = (i / 8f) * MathUtils.PI2
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = ev.x,
                            y = ev.y,
                            vx = cos(ang) * MathUtils.random(55f, 110f),
                            vy = sin(ang) * MathUtils.random(55f, 110f),
                            size = 3f,
                            endSize = 1f,
                            life = 0.28f,
                            gravity = 80f,
                            windFactor = 0.2f,
                            color = Color.WHITE,
                        )
                    }
                    spawnParticle(
                        kind = ParticleKind.SMOKE_PUFF,
                        x = ev.x,
                        y = ev.y,
                        vx = 0f,
                        vy = 15f,
                        size = 14f,
                        endSize = 34f,
                        life = 0.55f,
                        gravity = -12f,
                        windFactor = 0.8f,
                        color = scratchColor.set(0.95f, 0.90f, 0.82f, 0.75f),
                    )
                }
                is SimEvent.Explosion -> {
                    spawnExplosion(ev.x, ev.y, ev.radius, ev.isNuke)
                    // 1. Flying biome-colored dirt/rock debris chunks
                    val debrisCount = if (ev.isNuke) 34 else (ev.radius * 0.55f).toInt().coerceIn(10, 24)
                    repeat(debrisCount) { i ->
                        val ang = MathUtils.random(0.15f, PI.toFloat() - 0.15f)
                        val spd = MathUtils.random(65f, 195f + ev.radius * 2.2f)
                        val col = when (i % 4) {
                            0 -> dirtCol
                            1 -> scratchColor.set(dirtCol.r * 0.65f, dirtCol.g * 0.65f, dirtCol.b * 0.65f, 1f)
                            2 -> GameUiPalette.ACCENT_WARN
                            else -> GameUiPalette.ACCENT_DANGER
                        }
                        spawnParticle(
                            kind = if (i % 4 >= 2) ParticleKind.SPARK else ParticleKind.DEBRIS,
                            x = ev.x + MathUtils.random(-ev.radius * 0.25f, ev.radius * 0.25f),
                            y = ev.y + MathUtils.random(-4f, 8f),
                            vx = cos(ang) * spd * MathUtils.random(0.75f, 1.25f),
                            vy = sin(ang) * spd + MathUtils.random(25f, 85f),
                            size = MathUtils.random(2.8f, if (ev.isNuke) 6.5f else 5.0f),
                            endSize = 1.8f,
                            life = MathUtils.random(0.45f, if (ev.isNuke) 1.15f else 0.78f),
                            gravity = 290f,
                            windFactor = 0.18f,
                            color = col,
                        )
                    }
                    // 2. Rising 16-bit smoke plume (plus dramatic mushroom cap for Nukes!)
                    val smokeCount = if (ev.isNuke) 14 else if (ev.radius >= 34f) 7 else 4
                    repeat(smokeCount) { i ->
                        val u = i / smokeCount.toFloat()
                        val isCap = ev.isNuke && i >= smokeCount / 2
                        val sx = ev.x + if (isCap) MathUtils.random(-ev.radius * 0.65f, ev.radius * 0.65f) else MathUtils.random(-ev.radius * 0.22f, ev.radius * 0.22f)
                        val sy = ev.y + if (isCap) ev.radius * 0.45f + MathUtils.random(0f, 18f) else u * ev.radius * 0.35f
                        val tint = if (i < 2) 0.92f else MathUtils.random(0.32f, 0.62f)
                        spawnParticle(
                            kind = ParticleKind.SMOKE_PUFF,
                            x = sx,
                            y = sy,
                            vx = MathUtils.random(-22f, 22f),
                            vy = if (isCap) MathUtils.random(42f, 82f) else MathUtils.random(24f, 56f),
                            size = (ev.radius * 0.45f).coerceIn(14f, 40f),
                            endSize = (ev.radius * (if (ev.isNuke) 1.25f else 0.95f)).coerceIn(28f, 88f),
                            life = MathUtils.random(0.65f, if (ev.isNuke) 1.65f else 1.05f),
                            gravity = -24f,
                            windFactor = 0.65f,
                            color = scratchColor.set(
                                if (ev.isNuke && isCap) (tint + 0.18f).coerceAtMost(1f) else tint,
                                tint,
                                (tint * 0.95f),
                                0.78f,
                            ),
                        )
                    }
                    if (!reducedMotion) {
                        val targetShake = if (ev.isNuke) 13.5f else (ev.radius * 0.18f).coerceAtMost(8.5f)
                        shakeIntensity = max(shakeIntensity, targetShake)
                        shakeTimer = max(shakeTimer, if (ev.isNuke) 0.44f else 0.26f)
                        if (ev.isNuke || ev.radius >= 48f) {
                            screenFlashAlpha = max(screenFlashAlpha, if (ev.isNuke) 0.48f else 0.22f)
                        }
                    }
                }
                is SimEvent.DirtMound -> {
                    repeat(16) {
                        val vx = MathUtils.random(-85f, 85f)
                        val vy = MathUtils.random(45f, 135f)
                        spawnParticle(
                            kind = ParticleKind.DEBRIS,
                            x = ev.x + MathUtils.random(-10f, 10f),
                            y = ev.y,
                            vx = vx,
                            vy = vy,
                            size = MathUtils.random(3f, 5.2f),
                            endSize = 2.5f,
                            life = 0.55f,
                            gravity = 270f,
                            windFactor = 0.1f,
                            color = dirtCol,
                        )
                    }
                }
                is SimEvent.Burrow -> {
                    repeat(5) {
                        spawnParticle(
                            kind = ParticleKind.DEBRIS,
                            x = ev.x,
                            y = ev.y,
                            vx = MathUtils.random(-65f, 65f),
                            vy = MathUtils.random(30f, 100f),
                            size = MathUtils.random(2.4f, 4.2f),
                            endSize = 2f,
                            life = 0.35f,
                            gravity = 280f,
                            windFactor = 0.1f,
                            color = dirtCol,
                        )
                    }
                }
                is SimEvent.Bounce -> {
                    repeat(6) {
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = ev.x,
                            y = ev.y,
                            vx = MathUtils.random(-85f, 85f),
                            vy = MathUtils.random(20f, 110f),
                            size = 2.5f,
                            endSize = 1f,
                            life = 0.22f,
                            gravity = 220f,
                            windFactor = 0.05f,
                            color = GameUiPalette.ACCENT_PRIMARY,
                        )
                    }
                }
                is SimEvent.ShieldHit -> {
                    repeat(10) { i ->
                        val ang = (i / 10f) * MathUtils.PI2
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = ev.x,
                            y = ev.y,
                            vx = cos(ang) * MathUtils.random(60f, 130f),
                            vy = sin(ang) * MathUtils.random(60f, 130f),
                            size = 2.8f,
                            endSize = 1f,
                            life = 0.26f,
                            gravity = 90f,
                            windFactor = 0.1f,
                            color = GameUiPalette.ACCENT_PRIMARY,
                        )
                    }
                }
                is SimEvent.ShieldBroken -> {
                    repeat(18) { i ->
                        val ang = (i / 18f) * MathUtils.PI2
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = ev.x,
                            y = ev.y,
                            vx = cos(ang) * MathUtils.random(90f, 190f),
                            vy = sin(ang) * MathUtils.random(90f, 190f),
                            size = 3.5f,
                            endSize = 1.2f,
                            life = 0.42f,
                            gravity = 160f,
                            windFactor = 0.15f,
                            color = GameUiPalette.ACCENT_PRIMARY,
                        )
                    }
                }
                is SimEvent.TankLanded -> {
                    if (ev.impactSpeed > 75f) {
                        val puffs = if (ev.fallDamage > 0) 6 else 3
                        repeat(puffs) { i ->
                            val side = if (i % 2 == 0) -1f else 1f
                            spawnParticle(
                                kind = ParticleKind.SMOKE_PUFF,
                                x = ev.x + side * MathUtils.random(4f, 14f),
                                y = ev.y + 3f,
                                vx = side * MathUtils.random(20f, 55f),
                                vy = MathUtils.random(12f, 36f),
                                size = 9f,
                                endSize = 22f,
                                life = 0.45f,
                                gravity = -8f,
                                windFactor = 0.5f,
                                color = scratchColor.set(dirtCol.r, dirtCol.g, dirtCol.b, 0.55f),
                            )
                        }
                        if (!reducedMotion && ev.fallDamage > 0) {
                            shakeIntensity = max(shakeIntensity, 4.5f)
                            shakeTimer = max(shakeTimer, 0.16f)
                        }
                    }
                }
                is SimEvent.TankDestroyed -> {
                    spawnExplosion(ev.x, ev.y + 8f, 44f, isNuke = false)
                    repeat(22) { i ->
                        val ang = MathUtils.random(0.1f, PI.toFloat() - 0.1f)
                        val spd = MathUtils.random(80f, 240f)
                        val col = if (i % 3 == 0) GameUiPalette.ACCENT_WARN else if (i % 3 == 1) GameUiPalette.ACCENT_DANGER else Color.DARK_GRAY
                        spawnParticle(
                            kind = if (i % 3 == 2) ParticleKind.DEBRIS else ParticleKind.SPARK,
                            x = ev.x,
                            y = ev.y + 8f,
                            vx = cos(ang) * spd,
                            vy = sin(ang) * spd + 45f,
                            size = MathUtils.random(3f, 6f),
                            endSize = 2f,
                            life = MathUtils.random(0.55f, 1.05f),
                            gravity = 290f,
                            windFactor = 0.15f,
                            color = col,
                        )
                    }
                    if (!reducedMotion) {
                        shakeIntensity = max(shakeIntensity, 9.5f)
                        shakeTimer = max(shakeTimer, 0.34f)
                        screenFlashAlpha = max(screenFlashAlpha, 0.28f)
                    }
                }
                is SimEvent.DamagePopup -> {
                    spawnPopup(ev.x, ev.y, ev.text, ev.colorRgb)
                }
                else -> Unit
            }
        }
    }

    private fun spawnExplosion(x: Float, y: Float, radius: Float, isNuke: Boolean) {
        for (fx in explosions) {
            if (!fx.active) {
                fx.active = true
                fx.x = x
                fx.y = y
                fx.radius = radius
                val dur = if (isNuke) 0.62f else 0.44f
                fx.life = dur
                fx.maxLife = dur
                fx.isNuke = isNuke
                return
            }
        }
    }

    private fun spawnPopup(x: Float, y: Float, text: String, colorRgb: Int) {
        for (p in popups) {
            if (!p.active) {
                p.active = true
                p.x = x + MathUtils.random(-8f, 8f)
                p.y = y
                p.vy = 34f
                p.life = 1.05f
                p.maxLife = 1.05f
                p.text = text
                rgbToColor(colorRgb, 1f, p.color)
                return
            }
        }
    }

    private fun spawnParticle(
        kind: ParticleKind,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        size: Float,
        endSize: Float,
        life: Float,
        gravity: Float,
        windFactor: Float,
        color: Color,
    ) {
        for (p in particles) {
            if (!p.active) {
                p.active = true
                p.kind = kind
                p.x = x
                p.y = y
                p.vx = vx
                p.vy = vy
                p.size = size
                p.endSize = endSize
                p.rotDeg = MathUtils.random(0f, 360f)
                p.rotSpeed = MathUtils.random(-240f, 240f)
                p.life = life
                p.maxLife = life
                p.gravity = gravity
                p.windFactor = windFactor
                p.color.set(color)
                return
            }
        }
    }

    fun stepVisuals(dt: Float, engine: CraterEngine, viewW: Float, viewH: Float, reducedMotion: Boolean) {
        animTime += dt
        currentBiome = engine.config.biome
        val wind = engine.valleyWind

        if (shakeTimer > 0f) {
            shakeTimer = (shakeTimer - dt).coerceAtLeast(0f)
            if (shakeTimer == 0f) shakeIntensity = 0f
        }
        if (screenFlashAlpha > 0f) {
            screenFlashAlpha = (screenFlashAlpha - dt * 2.4f).coerceAtLeast(0f)
        }

        // Emit live weapon-specific contrails behind active projectiles
        trailEmitAccum += dt
        if (trailEmitAccum >= 0.022f && engine.projectiles.isNotEmpty()) {
            trailEmitAccum = 0f
            for (proj in engine.projectiles) {
                if (!proj.alive) continue
                val spec = OrdnanceCatalog.weapon(proj.weaponId)
                when {
                    proj.rolling -> {
                        val dirtCol = biomeDirtColor(currentBiome, scratchColor2)
                        spawnParticle(
                            kind = ParticleKind.DEBRIS,
                            x = proj.x,
                            y = proj.y,
                            vx = -proj.vx * 0.2f + MathUtils.random(-18f, 18f),
                            vy = MathUtils.random(18f, 48f),
                            size = 2.6f,
                            endSize = 1.4f,
                            life = 0.28f,
                            gravity = 240f,
                            windFactor = 0.1f,
                            color = dirtCol,
                        )
                    }
                    spec.behavior == WeaponBehavior.PLASMA_ORB -> {
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = proj.x + MathUtils.random(-3f, 3f),
                            y = proj.y + MathUtils.random(-3f, 3f),
                            vx = MathUtils.random(-28f, 28f),
                            vy = MathUtils.random(-28f, 28f),
                            size = 3.2f,
                            endSize = 1.0f,
                            life = 0.24f,
                            gravity = 0f,
                            windFactor = 0.1f,
                            color = GameUiPalette.ACCENT_PRIMARY,
                        )
                    }
                    spec.behavior == WeaponBehavior.NAPALM -> {
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = proj.x,
                            y = proj.y,
                            vx = MathUtils.random(-15f, 15f),
                            vy = MathUtils.random(-25f, 10f),
                            size = 3.2f,
                            endSize = 1.5f,
                            life = 0.32f,
                            gravity = 160f,
                            windFactor = 0.25f,
                            color = GameUiPalette.ACCENT_WARN,
                        )
                    }
                    spec.blastRadius >= 50f || spec.behavior == WeaponBehavior.MIRV_SPLIT -> {
                        spawnParticle(
                            kind = ParticleKind.SMOKE_PUFF,
                            x = proj.x,
                            y = proj.y,
                            vx = MathUtils.random(-8f, 8f),
                            vy = MathUtils.random(4f, 14f),
                            size = if (proj.isSubmunition) 6f else 10f,
                            endSize = if (proj.isSubmunition) 14f else 24f,
                            life = 0.45f,
                            gravity = -10f,
                            windFactor = 0.65f,
                            color = scratchColor.set(0.88f, 0.84f, 0.78f, 0.65f),
                        )
                        spawnParticle(
                            kind = ParticleKind.SPARK,
                            x = proj.x,
                            y = proj.y,
                            vx = -proj.vx * 0.08f + MathUtils.random(-16f, 16f),
                            vy = -proj.vy * 0.08f + MathUtils.random(-16f, 16f),
                            size = 2.4f,
                            endSize = 1f,
                            life = 0.16f,
                            gravity = 80f,
                            windFactor = 0.1f,
                            color = GameUiPalette.ACCENT_WARN,
                        )
                    }
                    else -> {
                        spawnParticle(
                            kind = ParticleKind.SMOKE_PUFF,
                            x = proj.x,
                            y = proj.y,
                            vx = MathUtils.random(-6f, 6f),
                            vy = MathUtils.random(3f, 12f),
                            size = if (proj.isSubmunition) 5f else 7.5f,
                            endSize = if (proj.isSubmunition) 12f else 18f,
                            life = if (spec.behavior == WeaponBehavior.TRACER) 0.75f else 0.36f,
                            gravity = -8f,
                            windFactor = 0.6f,
                            color = scratchColor.set(0.86f, 0.90f, 0.95f, 0.52f),
                        )
                    }
                }
            }
        }

        // Emit subtle damaged-tank smoke & burning embers
        damageSmokeAccum += dt
        if (damageSmokeAccum >= 0.16f && !reducedMotion) {
            damageSmokeAccum = 0f
            for (tank in engine.tanks) {
                if (!tank.alive) continue
                if (tank.burnTurnsRemaining > 0) {
                    spawnParticle(
                        kind = ParticleKind.SPARK,
                        x = tank.x + MathUtils.random(-10f, 10f),
                        y = tank.y + 10f,
                        vx = MathUtils.random(-12f, 12f),
                        vy = MathUtils.random(22f, 48f),
                        size = 2.8f,
                        endSize = 1f,
                        life = 0.38f,
                        gravity = -10f,
                        windFactor = 0.5f,
                        color = GameUiPalette.ACCENT_WARN,
                    )
                } else if (tank.hp < 45) {
                    spawnParticle(
                        kind = ParticleKind.SMOKE_PUFF,
                        x = tank.x + MathUtils.random(-6f, 6f),
                        y = tank.y + 14f,
                        vx = MathUtils.random(-6f, 6f),
                        vy = MathUtils.random(16f, 30f),
                        size = 8f,
                        endSize = 20f,
                        life = 0.65f,
                        gravity = -12f,
                        windFactor = 0.7f,
                        color = scratchColor.set(0.28f, 0.30f, 0.34f, 0.52f),
                    )
                }
            }
        }

        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.vx += wind * p.windFactor * dt
            p.vy -= p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.rotDeg += p.rotSpeed * dt
        }
        for (fx in explosions) {
            if (!fx.active) continue
            fx.life -= dt
            if (fx.life <= 0f) fx.active = false
        }
        for (pop in popups) {
            if (!pop.active) continue
            pop.life -= dt
            if (pop.life <= 0f) {
                pop.active = false
                continue
            }
            pop.y += pop.vy * dt
            pop.vy *= (1f - 1.4f * dt).coerceIn(0.8f, 1f)
        }

        // Gentle auto-follow when not in manual camera view (allocation-free)
        val proj = if (engine.projectiles.isNotEmpty()) engine.projectiles[0] else null
        val active = engine.activeTank()
        var lowestTankY = Float.MAX_VALUE
        var hasAliveTank = false
        for (i in 0 until engine.tanks.size) {
            val tank = engine.tanks[i]
            if (tank.alive) {
                hasAliveTank = true
                if (tank.y < lowestTankY) lowestTankY = tank.y
            }
        }
        cameraState.stepAutoFollow(
            dt = dt,
            viewW = viewW,
            viewH = viewH,
            reducedMotion = reducedMotion,
            hasProjectile = proj != null,
            projX = proj?.x ?: 0f,
            projY = proj?.y ?: 0f,
            hasActiveTank = active != null,
            activeTankX = active?.x ?: 0f,
            activeTankY = active?.y ?: 0f,
            lowestAliveTankY = if (hasAliveTank) lowestTankY else BattlefieldCameraState.NO_TANK_Y,
        )
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        battleCamera: OrthographicCamera,
        viewW: Float,
        viewH: Float,
        engine: CraterEngine,
        showTrajectoryStub: Boolean,
        showGhostArc: Boolean,
        reducedMotion: Boolean,
        isActivelyAiming: Boolean = false,
        highContrastSymbols: Boolean = false,
        safeTop: Float = 0f,
        topHudBarH: Float = BattlefieldCameraState.TOP_HUD_WORLD_H,
    ) {
        terrainRenderer.syncIfDirty(engine.terrain)

        val shakeX = if (!reducedMotion && shakeTimer > 0f) MathUtils.random(-shakeIntensity, shakeIntensity) else 0f
        val shakeY = if (!reducedMotion && shakeTimer > 0f) MathUtils.random(-shakeIntensity, shakeIntensity) else 0f

        battleCamera.zoom = cameraZoom
        battleCamera.position.set(cameraX + shakeX, cameraY + shakeY, 0f)
        battleCamera.update()

        // 1. Cover-aspect 16-bit sky backdrop + Destructible Stratified Terrain
        batch.projectionMatrix = battleCamera.combined
        batch.begin()
        val bgTex = sprites.backdropForBiome(engine.config.biome)
        val arenaW = TerrainField.WORLD_W
        val arenaH = TerrainField.WORLD_H
        val visW = viewW * battleCamera.zoom
        val visH = viewH * battleCamera.zoom
        val scale = max(visW / bgTex.width.toFloat(), visH / bgTex.height.toFloat())
        val drawW = bgTex.width * scale
        val drawH = bgTex.height * scale
        batch.setColor(0.95f, 0.95f, 0.98f, 1f)
        batch.draw(
            bgTex,
            battleCamera.position.x - drawW * 0.5f,
            battleCamera.position.y - drawH * 0.5f,
            drawW,
            drawH,
        )
        batch.setColor(1f, 1f, 1f, 1f)

        // Draw destructible 16-bit Pixmap terrain
        batch.draw(terrainRenderer.texture, 0f, 0f, arenaW, arenaH)
        batch.end()

        // 2. Vector / Shape FX pass: walls, wind/weather, ghost arc, aim stub, shadows, shields, debris, hollow rings
        GameUiPrimitives.enableAlphaBlend()
        shapes.projectionMatrix = battleCamera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        val unobstructedSkyTopY = computeUnobstructedSkyTopY(
            cameraY = battleCamera.position.y,
            viewH = viewH,
            cameraZoom = battleCamera.zoom,
            topHudBarH = topHudBarH,
            safeTop = safeTop,
        )
        drawZoomedOutWorldFrame(shapes, battleCamera.position.x, battleCamera.position.y, visW, visH, engine.currentWallMode)
        drawWallModeBorders(shapes, engine.currentWallMode, unobstructedSkyTopY, battleCamera.position.y + visH * 0.5f)
        drawWindAndWeatherCues(shapes, engine, reducedMotion, unobstructedSkyTopY)

        if (showGhostArc) {
            engine.activeTank()?.let { drawGhostArc(shapes, it) }
        }
        if (showTrajectoryStub) {
            engine.activeTank()?.let { tank ->
                if (tank.alive && tank.isHuman && engine.projectiles.isEmpty()) {
                    drawAimPreviewStub(shapes, tank, engine.valleyWind, engine.config.gravity, engine.config.viscosity, engine.currentWeather)
                }
            }
        }

        // Tactile direct-manipulation Aim Protractor Ring & Reticle Handle on active human tank
        val zoomedIn = isZoomedIn(viewW, viewH)
        engine.activeTank()?.let { tank ->
            if (tank.alive && tank.isHuman && engine.projectiles.isEmpty()) {
                drawTankAimOverlay(
                    shapes = shapes,
                    tank = tank,
                    aimModeActive = swipeMode == ArenaSwipeMode.AIM_GUN,
                    isZoomedIn = zoomedIn,
                    isActivelyAiming = isActivelyAiming,
                    reducedMotion = reducedMotion,
                )
            }
        }

        // Ground contact shadows under grounded tanks
        for (tank in engine.tanks) {
            if (!tank.alive || tank.falling) continue
            shapes.color = scratchColor.set(0f, 0f, 0f, 0.34f)
            shapes.ellipse(tank.x - 20f, tank.y - 2.5f, 40f, 6f, 14)
        }

        // Laser beams (multi-layer 16-bit plasma core)
        for (beam in engine.laserBeams) {
            val alpha = (beam.life / 0.35f).coerceIn(0f, 1f)
            shapes.color = scratchColor.set(0.06f, 0.55f, 0.85f, alpha * 0.45f)
            shapes.rectLine(beam.x1, beam.y1, beam.x2, beam.y2, 11f)
            shapes.color = scratchColor.set(0.13f, 0.88f, 0.96f, alpha * 0.9f)
            shapes.rectLine(beam.x1, beam.y1, beam.x2, beam.y2, 5.5f)
            shapes.color = scratchColor.set(1f, 1f, 1f, alpha)
            shapes.rectLine(beam.x1, beam.y1, beam.x2, beam.y2, 2.2f)
        }

        // Expanding hollow pixel-crisp shockwave rings
        for (wave in engine.shockwaves) {
            val progress = 1f - (wave.life / wave.maxLife).coerceIn(0f, 1f)
            val r = wave.maxRadius * (0.28f + progress * 0.92f)
            val alpha = (1f - progress) * 0.72f
            val thick = (3.5f * (1f - progress * 0.65f)).coerceAtLeast(1.2f)
            rgbToColor(wave.colorRgb, alpha, scratchColor)
            drawHollowRing(shapes, wave.x, wave.y, r, thick, scratchColor)
            if (wave.maxRadius >= 52f) {
                scratchColor.set(1f, 0.96f, 0.82f, alpha * 0.7f)
                drawHollowRing(shapes, wave.x, wave.y, r * 0.72f, thick * 0.75f, scratchColor)
            }
        }

        // Napalm burning pools with flickering 16-bit tongues
        for (e in engine.napalmEmbers) {
            val flick = 0.85f + 0.25f * sin(animTime * 22f + e.x)
            shapes.color = scratchColor.set(0.94f, 0.28f, 0.06f, 0.88f)
            shapes.circle(e.x, e.y, 4.6f * flick, 8)
            shapes.color = scratchColor.set(0.99f, 0.68f, 0.12f, 0.92f)
            shapes.circle(e.x, e.y + 1.8f, 3.0f * flick, 7)
            shapes.color = scratchColor.set(1f, 0.95f, 0.55f, 0.95f)
            shapes.circle(e.x, e.y + 2.5f, 1.5f, 6)
        }

        // Active shield domes (translucent dome + crisp rim ring)
        for (tank in engine.tanks) {
            if (!tank.alive || tank.shieldHp <= 0) continue
            drawTankShield(shapes, tank)
        }

        // Non-smoke pooled particles (debris chunks, velocity-aligned sparks, brass casings)
        for (p in particles) {
            if (!p.active || p.kind == ParticleKind.SMOKE_PUFF) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val sz = p.endSize + (p.size - p.endSize) * t
            when (p.kind) {
                ParticleKind.SPARK -> {
                    shapes.color = scratchColor.set(p.color.r, p.color.g, p.color.b, t)
                    shapes.rectLine(p.x, p.y, p.x - p.vx * 0.028f, p.y - p.vy * 0.028f, sz.coerceAtLeast(1.2f))
                }
                ParticleKind.CASING -> {
                    shapes.color = scratchColor.set(p.color.r, p.color.g, p.color.b, t)
                    shapes.rect(p.x - sz * 0.6f, p.y - sz * 0.35f, sz * 1.2f, sz * 0.7f)
                }
                else -> {
                    shapes.color = scratchColor.set(p.color.r, p.color.g, p.color.b, (t * 1.2f).coerceAtMost(1f))
                    shapes.rect(p.x - sz * 0.5f, p.y - sz * 0.5f, sz, sz)
                }
            }
        }

        // Muzzle blast cones on firing tanks
        for (tank in engine.tanks) {
            if (!tank.alive || tank.muzzleFlashTimer <= 0f) continue
            drawMuzzleFlash(shapes, tank)
        }

        // Tank HP bars & Colorblind Symbols
        for (tank in engine.tanks) {
            drawTankHudMarkers(shapes, tank, tank.index == engine.activeTankIndex, highContrastSymbols)
        }
        shapes.end()

        // 3. Sprite Pass: Smoke Puffs, Crates, Slope-Aligned Tanks, Aspect-Preserved Projectiles, Layered Explosions, Callouts
        batch.begin()

        // Background smoke puffs (behind tanks/projectiles for depth)
        val smokeTex = sprites.fxSmokePuff
        for (p in particles) {
            if (!p.active || p.kind != ParticleKind.SMOKE_PUFF) continue
            val progress = 1f - (p.life / p.maxLife).coerceIn(0f, 1f)
            val sz = p.size + (p.endSize - p.size) * progress
            val alpha = p.color.a * (1f - progress * progress)
            batch.setColor(p.color.r, p.color.g, p.color.b, alpha.coerceIn(0f, 1f))
            batch.draw(
                smokeTex,
                p.x - sz * 0.5f,
                p.y - sz * 0.5f,
                sz * 0.5f,
                sz * 0.5f,
                sz,
                sz,
                1f,
                1f,
                p.rotDeg,
                0,
                0,
                smokeTex.width,
                smokeTex.height,
                false,
                false,
            )
        }
        batch.setColor(1f, 1f, 1f, 1f)

        for (crate in engine.crates) {
            if (!crate.alive) continue
            if (!crate.landed) {
                val sway = sin(animTime * 4f + crate.id) * 6f
                batch.draw(
                    sprites.propParachute,
                    crate.x - 18f, crate.y + 12f,
                    18f, 0f,
                    36f, 32f,
                    1f, 1f,
                    sway,
                    0, 0,
                    sprites.propParachute.width, sprites.propParachute.height,
                    false, false,
                )
            }
            batch.draw(sprites.propSupplyCrate, crate.x - 13f, crate.y, 26f, 26f)
        }

        for (tank in engine.tanks) {
            drawTankSprite(batch, tank)
        }

        // Aspect-ratio-preserved projectile sprites!
        for (proj in engine.projectiles) {
            if (!proj.alive) continue
            val tex = sprites.projectileForWeapon(proj.weaponId)
            val spec = OrdnanceCatalog.weapon(proj.weaponId)
            val aspect = tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f)
            val drawH = when {
                proj.isSubmunition -> 9.5f
                spec.blastRadius >= 55f -> 15.5f
                spec.behavior == WeaponBehavior.ROLLER || spec.behavior == WeaponBehavior.DIRT_MOUND -> 15f
                else -> 12f
            }
            val drawW = (drawH * aspect).coerceAtMost(34f)
            val rotDeg = if (proj.rolling) {
                proj.rollAngleDeg
            } else {
                atan2(proj.vy, proj.vx) * (180f / PI.toFloat())
            }
            batch.draw(
                tex,
                proj.x - drawW * 0.5f,
                proj.y - drawH * 0.5f,
                drawW * 0.5f,
                drawH * 0.5f,
                drawW,
                drawH,
                1f,
                1f,
                rotDeg,
                0,
                0,
                tex.width,
                tex.height,
                false,
                false,
            )
        }

        // Aspect-preserved layered 16-bit explosion fireballs
        for (fx in explosions) {
            if (!fx.active) continue
            val progress = 1f - (fx.life / fx.maxLife).coerceIn(0f, 1f)
            val tex = if (progress > 0.42f) sprites.fxExplosion2 else sprites.fxExplosion1
            val aspect = tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f)
            val scaleFactor = 0.65f + progress * 0.95f
            val drawH = (fx.radius * 2.15f).coerceAtLeast(36f) * scaleFactor
            val drawW = drawH * aspect
            val alpha = (1f - progress * progress).coerceIn(0f, 1f)
            batch.setColor(1f, 1f, 1f, alpha)
            batch.draw(tex, fx.x - drawW * 0.5f, fx.y - drawH * 0.5f, drawW, drawH)
            // Brief white-hot core bloom on early detonation frames
            if (progress < 0.25f) {
                val coreAlpha = (1f - progress / 0.25f) * 0.85f
                val coreSz = drawH * 0.65f
                batch.setColor(1f, 0.98f, 0.85f, coreAlpha)
                batch.draw(sprites.fxExplosion1, fx.x - coreSz * 0.5f, fx.y - coreSz * 0.5f, coreSz, coreSz)
            }
            batch.setColor(1f, 1f, 1f, 1f)
        }

        // Tank callout tags (HP / Name) with crisp dark drop shadow
        for (tank in engine.tanks) {
            if (!tank.alive) continue
            val label = "${tank.name.take(6)}:${tank.hp}"
            val ty = tank.y + 52f
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, label,
                tank.x + 1.2f, ty - 1.2f,
                scale = fontScaleFactor * UiTypography.BATTLEFIELD_TANK_TAG,
                color = scratchColor.set(0.04f, 0.06f, 0.12f, 0.85f),
            )
            rgbToColor(tank.colorRgb, 1f, scratchColor)
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, label,
                tank.x, ty,
                scale = fontScaleFactor * UiTypography.BATTLEFIELD_TANK_TAG,
                color = scratchColor,
            )
        }

        // Floating 16-bit damage & status popups
        for (pop in popups) {
            if (!pop.active) continue
            val alpha = (pop.life / (pop.maxLife * 0.45f)).coerceIn(0f, 1f)
            val popScale = fontScaleFactor * UiTypography.BATTLEFIELD_TANK_TAG * 1.15f
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, pop.text,
                pop.x + 1.5f, pop.y - 1.5f,
                scale = popScale,
                color = scratchColor.set(0.03f, 0.05f, 0.10f, alpha * 0.9f),
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, pop.text,
                pop.x, pop.y,
                scale = popScale,
                color = scratchColor.set(pop.color.r, pop.color.g, pop.color.b, alpha),
            )
        }

        // Live floating angle/power readout right beside the reticle while actively dragging to aim
        if (isActivelyAiming && swipeMode == ArenaSwipeMode.AIM_GUN) {
            engine.activeTank()?.let { tank ->
                if (tank.alive && tank.isHuman && engine.projectiles.isEmpty()) {
                    val (hx, hy) = ArenaSwipeLogic.aimHandleWorldPos(tank.x, tank.y, tank.angleDeg, tank.power)
                    val label = aimBadgeText(tank.angleDeg, tank.power)
                    val badgeY = (hy + 26f).coerceAtMost(TerrainField.WORLD_H + BattlefieldCameraState.SKY_PAN_HEADROOM_WORLD - 22f)
                    val badgeX = hx.coerceIn(78f, TerrainField.WORLD_W - 78f)
                    val badgeScale = fontScaleFactor * UiTypography.BATTLEFIELD_TANK_TAG * 1.05f
                    GameUiPrimitives.drawCenteredText(
                        batch, font, layout, label,
                        badgeX + 1.4f, badgeY - 1.4f,
                        scale = badgeScale,
                        color = scratchColor.set(0.03f, 0.05f, 0.10f, 0.92f),
                    )
                    GameUiPrimitives.drawCenteredText(
                        batch, font, layout, label,
                        badgeX, badgeY,
                        scale = badgeScale,
                        color = GameUiPalette.ACCENT_WARN,
                    )
                }
            }
        }
        batch.end()

        // 4. Optional brief detonation sky flash (for heavy/nuke blasts, disabled under reducedMotion)
        if (!reducedMotion && screenFlashAlpha > 0.01f) {
            GameUiPrimitives.enableAlphaBlend()
            shapes.projectionMatrix = battleCamera.combined
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = scratchColor.set(1f, 0.96f, 0.84f, screenFlashAlpha)
            shapes.rect(
                battleCamera.position.x - visW * 0.55f,
                battleCamera.position.y - visH * 0.55f,
                visW * 1.1f,
                visH * 1.1f,
            )
            shapes.end()
        }
    }

    private fun drawHollowRing(shapes: ShapeRenderer, cx: Float, cy: Float, radius: Float, thickness: Float, color: Color) {
        if (radius <= 1f) return
        shapes.color = color
        val segs = 24
        var prevX = cx + radius
        var prevY = cy
        for (i in 1..segs) {
            val ang = (i / segs.toFloat()) * MathUtils.PI2
            val nx = cx + cos(ang) * radius
            val ny = cy + sin(ang) * radius
            shapes.rectLine(prevX, prevY, nx, ny, thickness)
            prevX = nx
            prevY = ny
        }
    }

    private fun drawMuzzleFlash(shapes: ShapeRenderer, tank: TankState) {
        val ratio = (tank.muzzleFlashTimer / 0.12f).coerceIn(0f, 1f)
        val rad = tank.angleDeg * (PI.toFloat() / 180f)
        val barrelTipDist = 25f
        val mx = tank.x + cos(rad) * barrelTipDist
        val my = tank.y + 14f + sin(rad) * barrelTipDist
        val fx = cos(rad)
        val fy = sin(rad)
        val px = -fy
        val py = fx

        val len = (18f + 10f * ratio)
        val wid = (7f + 4f * ratio)
        // Outer orange flame flare
        shapes.color = scratchColor.set(0.98f, 0.48f, 0.08f, ratio * 0.92f)
        shapes.triangle(
            mx + px * wid, my + py * wid,
            mx - px * wid, my - py * wid,
            mx + fx * len, my + fy * len,
        )
        // Bright white-gold core
        shapes.color = scratchColor.set(1f, 0.97f, 0.78f, ratio)
        shapes.circle(mx + fx * 3f, my + fy * 3f, 5.5f * ratio, 10)
    }

    private fun drawZoomedOutWorldFrame(
        shapes: ShapeRenderer,
        camX: Float,
        camY: Float,
        visW: Float,
        visH: Float,
        wallMode: WallMode,
    ) {
        val leftX = camX - visW * 0.5f
        val rightX = camX + visW * 0.5f
        val bottomY = camY - visH * 0.5f
        val topY = camY + visH * 0.5f
        val worldW = TerrainField.WORLD_W

        // Ground foundation skirt below y = 0 so zoomed-out or screen-shaken views never show sky under bedrock
        if (bottomY < 0f) {
            shapes.color = scratchColor.set(0.05f, 0.07f, 0.13f, 0.96f)
            shapes.rect(leftX - 8f, bottomY - 8f, visW + 16f, -bottomY + 10f)
        }

        // Subtle side curtains & arena edge markers when zoomed out wider than WORLD_W
        if (leftX < 0f) {
            shapes.color = scratchColor.set(0.04f, 0.06f, 0.12f, 0.34f)
            shapes.rect(leftX - 8f, bottomY - 8f, -leftX + 8f, visH + 16f)
            if (wallMode == WallMode.OPEN_SKY) {
                shapes.color = scratchColor.set(0.58f, 0.68f, 0.82f, 0.36f)
                shapes.rect(0f, 0f, 2f, max(TerrainField.WORLD_H, topY))
            }
        }
        if (rightX > worldW) {
            shapes.color = scratchColor.set(0.04f, 0.06f, 0.12f, 0.34f)
            shapes.rect(worldW, bottomY - 8f, rightX - worldW + 8f, visH + 16f)
            if (wallMode == WallMode.OPEN_SKY) {
                shapes.color = scratchColor.set(0.58f, 0.68f, 0.82f, 0.36f)
                shapes.rect(worldW - 2f, 0f, 2f, max(TerrainField.WORLD_H, topY))
            }
        }
    }

    private fun drawWallModeBorders(shapes: ShapeRenderer, mode: WallMode, unobstructedSkyTopY: Float, visibleTopY: Float) {
        if (mode == WallMode.OPEN_SKY) return
        val hex = mode.accentHex.removePrefix("#")
        val rgb = hex.toInt(16)
        val w = TerrainField.WORLD_W
        val h = TerrainField.WORLD_H
        val sideH = if (mode == WallMode.WRAP) max(h, visibleTopY) else h
        // Soft outer energy glow
        rgbToColor(rgb, 0.24f, scratchColor)
        shapes.color = scratchColor
        shapes.rect(0f, 0f, 10f, sideH)
        shapes.rect(w - 10f, 0f, 10f, sideH)
        if (mode != WallMode.WRAP) shapes.rect(0f, h - 10f, w, 10f)
        // Crisp 16-bit inner rail
        rgbToColor(rgb, 0.82f, scratchColor)
        shapes.color = scratchColor
        shapes.rect(0f, 0f, 4f, sideH)
        shapes.rect(w - 4f, 0f, 4f, sideH)
        if (mode != WallMode.WRAP) {
            shapes.rect(0f, h - 4f, w, 4f)
            // When the actual ceiling sits above the visible sky on wide 20:9/16:9 phones,
            // show a crisp ceiling-wall indicator stripe directly below the top HUD bar.
            if (shouldShowCeilingIndicator(mode, unobstructedSkyTopY)) {
                val indY = unobstructedSkyTopY - 4f
                rgbToColor(rgb, 0.22f, scratchColor)
                shapes.color = scratchColor
                shapes.rect(0f, indY - 4f, w, 8f)
                rgbToColor(rgb, 0.78f, scratchColor)
                shapes.color = scratchColor
                var x = 14f
                while (x < w - 14f) {
                    val segW = minOf(28f, w - 14f - x)
                    shapes.rect(x, indY, segW, 3.2f)
                    x += 44f
                }
            }
        }
    }

    private fun drawWindAndWeatherCues(
        shapes: ShapeRenderer,
        engine: CraterEngine,
        reducedMotion: Boolean,
        unobstructedSkyTopY: Float,
    ) {
        if (reducedMotion) return
        val wind = engine.valleyWind
        if (abs(wind) > 4f) {
            val dir = if (wind >= 0f) 1f else -1f
            val speed = wind * 1.5f
            // High jetstream ribbons + valley wind wisps anchored inside the unobstructed sky band
            for (i in 0 until 12) {
                val isJet = i < 6
                val mult = if (isJet) 1.55f else 0.9f
                val baseX = ((i * 151f + animTime * speed * mult) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                val y = computeWindStreakY(i, isJet, unobstructedSkyTopY)
                val len = (18f + abs(wind) * 0.45f) * (if (isJet) 1.3f else 0.85f)
                shapes.color = scratchColor.set(0.70f, 0.86f, 1.0f, if (isJet) 0.24f else 0.14f)
                shapes.rectLine(baseX, y, baseX + dir * len, y, if (isJet) 1.8f else 1.2f)
            }
        }

        // Biome-specific ambient atmospheric motes
        when (engine.config.biome) {
            Biome.GLACIER -> {
                shapes.color = scratchColor.set(0.92f, 0.98f, 1f, 0.42f)
                for (i in 0 until 18) {
                    val sx = ((i * 83f + animTime * (wind * 0.45f + 12f)) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                    val sy = ((710f - animTime * (28f + (i % 3) * 10f) - i * 39f) % 560f + 560f) % 560f + 140f
                    shapes.rect(sx, sy, 2.2f, 2.2f)
                }
            }
            Biome.VOLCANO -> {
                shapes.color = scratchColor.set(0.99f, 0.48f, 0.12f, 0.46f)
                for (i in 0 until 16) {
                    val ex = ((i * 91f + animTime * wind * 0.4f + sin(animTime * 2f + i) * 14f) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                    val ey = ((animTime * (22f + (i % 4) * 8f) + i * 43f) % 520f) + 120f
                    shapes.rect(ex, ey, 2.4f, 2.4f)
                }
            }
            Biome.NEON -> {
                shapes.color = scratchColor.set(0.13f, 0.88f, 0.96f, 0.22f)
                for (i in 0 until 12) {
                    val nx = ((i * 117f + animTime * wind * 0.2f) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                    val ny = ((700f - animTime * 95f - i * 61f) % 540f + 540f) % 540f + 140f
                    shapes.rectLine(nx, ny, nx + wind * 0.06f, ny - 10f, 1.2f)
                }
            }
            else -> Unit
        }

        // Weather Front FX
        if (engine.currentWeather == WeatherFront.ASH_FALL) {
            shapes.color = scratchColor.set(0.96f, 0.62f, 0.04f, 0.42f)
            for (i in 0 until 16) {
                val ax = ((i * 97f + animTime * wind * 0.6f) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                val ay = ((680f - animTime * 42f - i * 47f) % 520f + 520f) % 520f + 160f
                shapes.circle(ax, ay, 2.2f, 6)
            }
        } else if (engine.currentWeather == WeatherFront.ION_STATIC) {
            // Crackling high-altitude electric static arcs along the jetstream ceiling
            val phase = (animTime * 3.5f).toInt()
            if ((phase % 3) == 0) {
                shapes.color = scratchColor.set(0.45f, 0.92f, 1f, 0.55f)
                val baseX = ((phase * 227f) % (TerrainField.WORLD_W - 220f)) + 110f
                val baseY = 560f + ((phase * 37) % 90)
                var lx = baseX
                var ly = baseY
                for (seg in 0 until 5) {
                    val nx = lx + 26f
                    val ny = ly + (if ((seg + phase) % 2 == 0) 14f else -14f)
                    shapes.rectLine(lx, ly, nx, ny, 1.8f)
                    lx = nx
                    ly = ny
                }
            }
        }
    }

    private fun drawGhostArc(shapes: ShapeRenderer, tank: TankState) {
        val pts = tank.ghostArc
        if (pts.size < 2) return
        rgbToColor(tank.colorRgb, 0.34f, scratchColor)
        shapes.color = scratchColor
        for (i in 0 until pts.size - 1 step 2) {
            val a = pts[i]
            val b = pts[minOf(i + 1, pts.size - 1)]
            shapes.rectLine(a.x, a.y, b.x, b.y, 1.8f)
        }
    }

    private fun aimBadgeText(angleDeg: Int, power: Int): String {
        if (angleDeg != cachedAimAngle || power != cachedAimPower) {
            cachedAimAngle = angleDeg
            cachedAimPower = power
            cachedAimBadge = "ANG $angleDeg | PWR $power"
        }
        return cachedAimBadge
    }

    private fun drawTankAimOverlay(
        shapes: ShapeRenderer,
        tank: TankState,
        aimModeActive: Boolean,
        isZoomedIn: Boolean,
        isActivelyAiming: Boolean,
        reducedMotion: Boolean,
    ) {
        val pivotX = tank.x
        val pivotY = tank.y + 14f
        val (hx, hy) = ArenaSwipeLogic.aimHandleWorldPos(tank.x, tank.y, tank.angleDeg, tank.power)
        val pulse = if (reducedMotion) 1f else (0.86f + 0.14f * sin(animTime * 4.5f))

        // In PAN_MAP mode, dim the aim sightline so the player visually sees the turret is locked
        if (!aimModeActive) {
            shapes.color = scratchColor.set(0.58f, 0.64f, 0.72f, 0.24f)
            shapes.rectLine(pivotX, pivotY, hx, hy, 1.4f)
            drawHollowRing(shapes, hx, hy, 8f, 1.4f, scratchColor)
            return
        }

        val ringColor = if (isActivelyAiming) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_PRIMARY

        // 1. When zoomed in (or actively dragging), show the visible Aim Zone boundary around the tank
        if (isZoomedIn || isActivelyAiming) {
            val zoneAlpha = if (isActivelyAiming) 0.42f else 0.24f * pulse
            scratchColor.set(ringColor.r, ringColor.g, ringColor.b, zoneAlpha)
            drawHollowRing(shapes, pivotX, pivotY, ArenaSwipeLogic.AIM_RING_RADIUS_WORLD, if (isActivelyAiming) 2.2f else 1.6f, scratchColor)
        }

        // 2. Semicircular turret protractor arc (0..180 deg) with 45/90/135 deg tick marks
        val protractorR = 46f
        val arcAlpha = if (isActivelyAiming) 0.72f else 0.34f
        shapes.color = scratchColor.set(ringColor.r, ringColor.g, ringColor.b, arcAlpha)
        for (i in 0 until 18) {
            val x1 = pivotX + protractorCos[i] * protractorR
            val y1 = pivotY + protractorSin[i] * protractorR
            val x2 = pivotX + protractorCos[i + 1] * protractorR
            val y2 = pivotY + protractorSin[i + 1] * protractorR
            shapes.rectLine(x1, y1, x2, y2, if (isActivelyAiming) 2.0f else 1.4f)
        }
        // Cardinal degree ticks (45, 90, 135 deg -> indices 4/5 midpoint approximated at 45/90/135)
        for (deg in intArrayOf(45, 90, 135)) {
            val rad = deg * (PI.toFloat() / 180f)
            val cx = cos(rad)
            val sy = sin(rad)
            shapes.rectLine(
                pivotX + cx * (protractorR - 4f),
                pivotY + sy * (protractorR - 4f),
                pivotX + cx * (protractorR + 4f),
                pivotY + sy * (protractorR + 4f),
                1.6f,
            )
        }

        // 3. Aim vector line from turret pivot to the draggable Aim Reticle Handle
        val dx = hx - pivotX
        val dy = hy - pivotY
        if (isActivelyAiming) {
            // Subtle max-power gauge track + end-cap tick along the aim ray up to tank.maxAllowedPower
            val rad = tank.angleDeg.toFloat() * (PI.toFloat() / 180f)
            val cosR = cos(rad)
            val sinR = sin(rad)
            val maxDist = ArenaSwipeLogic.aimHandleDistance(tank.maxAllowedPower)
            val maxX = (pivotX + cosR * maxDist).coerceIn(16f, TerrainField.WORLD_W - 16f)
            val maxY = (pivotY + sinR * maxDist).coerceIn(16f, TerrainField.WORLD_H - 16f)
            shapes.color = scratchColor.set(GameUiPalette.ACCENT_WARN.r, GameUiPalette.ACCENT_WARN.g, GameUiPalette.ACCENT_WARN.b, 0.24f)
            shapes.rectLine(hx, hy, maxX, maxY, 1.8f)
            val capHalf = 6f
            shapes.color = scratchColor.set(GameUiPalette.ACCENT_WARN.r, GameUiPalette.ACCENT_WARN.g, GameUiPalette.ACCENT_WARN.b, 0.55f)
            shapes.rectLine(maxX - sinR * capHalf, maxY + cosR * capHalf, maxX + sinR * capHalf, maxY - cosR * capHalf, 2.0f)

            shapes.color = scratchColor.set(GameUiPalette.ACCENT_WARN.r, GameUiPalette.ACCENT_WARN.g, GameUiPalette.ACCENT_WARN.b, 0.85f)
            shapes.rectLine(pivotX, pivotY, hx, hy, 2.4f)
        } else {
            shapes.color = scratchColor.set(ringColor.r, ringColor.g, ringColor.b, 0.45f)
            val dashes = 7
            for (d in 1 until dashes) {
                val t0 = d.toFloat() / dashes.toFloat()
                val t1 = (d + 0.48f) / dashes.toFloat()
                shapes.rectLine(pivotX + dx * t0, pivotY + dy * t0, pivotX + dx * t1, pivotY + dy * t1, 1.6f)
            }
        }

        // 4. Tactile Crosshair Reticle Handle at (hx, hy)
        val handleR = if (isActivelyAiming) 15f else 12f * pulse
        val handleThick = if (isActivelyAiming) 2.6f else 2.0f
        val handleAlpha = if (isActivelyAiming) 0.96f else 0.76f
        shapes.color = scratchColor.set(0.05f, 0.08f, 0.16f, if (isActivelyAiming) 0.55f else 0.35f)
        shapes.circle(hx, hy, handleR, 18)
        scratchColor.set(ringColor.r, ringColor.g, ringColor.b, handleAlpha)
        drawHollowRing(shapes, hx, hy, handleR, handleThick, scratchColor)
        shapes.color = scratchColor
        val tickIn = handleR * 0.45f
        val tickOut = handleR + 5.5f
        shapes.rectLine(hx - tickOut, hy, hx - tickIn, hy, handleThick)
        shapes.rectLine(hx + tickIn, hy, hx + tickOut, hy, handleThick)
        shapes.rectLine(hx, hy - tickOut, hx, hy - tickIn, handleThick)
        shapes.rectLine(hx, hy + tickIn, hx, hy + tickOut, handleThick)
        shapes.circle(hx, hy, 2.5f, 10)
    }

    private fun drawAimPreviewStub(
        shapes: ShapeRenderer,
        tank: TankState,
        wind: Float,
        gravity: Float,
        viscosity: Float,
        weather: WeatherFront,
    ) {
        val spec = OrdnanceCatalog.weapon(tank.selectedWeapon)
        val (vx0, vy0) = BallisticsSystem.initialVelocity(tank.angleDeg, tank.power)
        val rad = tank.angleDeg * (PI.toFloat() / 180f)
        var px = tank.x + cos(rad) * 22f
        var py = tank.y + 13f + sin(rad) * 22f
        var vx = vx0
        var vy = vy0
        val stepDt = 0.04f
        for (i in 0 until 12) {
            val wTot = (wind + BallisticsSystem.jetstreamBonus(py, wind, weather)) * spec.windScale
            vx += (wTot - viscosity * vx) * stepDt
            vy += (-gravity - viscosity * vy) * stepDt
            px += vx * stepDt
            py += vy * stepDt
            val r = (3.6f - i * 0.22f).coerceAtLeast(1.4f)
            val alpha = (0.90f - i * 0.055f).coerceAtLeast(0.25f)
            rgbToColor(tank.colorRgb, alpha, scratchColor)
            shapes.color = scratchColor
            shapes.circle(px, py, r, 8)
        }
    }

    private fun drawTankShield(shapes: ShapeRenderer, tank: TankState) {
        val pulse = 0.22f + 0.08f * sin(animTime * 4.5f)
        val col = when (tank.shieldType) {
            ShieldType.MIRROR -> GameUiPalette.ACCENT_PRIMARY
            ShieldType.AEGIS -> GameUiPalette.ACCENT_WARN
            ShieldType.BASTION -> GameUiPalette.ACCENT_SUCCESS
            else -> GameUiPalette.ACCENT_PRIMARY
        }
        shapes.color = scratchColor.set(col.r, col.g, col.b, pulse)
        shapes.circle(tank.x, tank.y + 11f, BallisticsSystem.SHIELD_HIT_RADIUS + 2f, 22)
        scratchColor.set(col.r, col.g, col.b, 0.72f)
        drawHollowRing(shapes, tank.x, tank.y + 11f, BallisticsSystem.SHIELD_HIT_RADIUS + 2f, 2.0f, scratchColor)
    }

    private fun drawTankHudMarkers(
        shapes: ShapeRenderer,
        tank: TankState,
        isActive: Boolean,
        highContrastSymbols: Boolean,
    ) {
        if (!tank.alive) return
        val spec = tankSymbolVisualSpec(tank.symbol, highContrastSymbols)
        val barW = 34f
        val barX = tank.x - barW * 0.5f
        val barY = tank.y + 33f
        val pad = spec.hpBarOutlineThickness
        if (highContrastSymbols) {
            shapes.color = GameUiPalette.TEXT_PRIMARY
            shapes.rect(barX - pad - 1f, barY - pad - 1f, barW + (pad + 1f) * 2f, 4.2f + (pad + 1f) * 2f)
        }
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(barX - pad, barY - pad, barW + pad * 2f, 4.2f + pad * 2f)
        val hpRatio = (tank.hp.toFloat() / tank.maxHp.toFloat()).coerceIn(0f, 1f)
        shapes.color = if (hpRatio > 0.45f) GameUiPalette.ACCENT_SUCCESS else if (hpRatio > 0.22f) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_DANGER
        shapes.rect(barX, barY, barW * hpRatio, 4.2f)

        if (tank.shieldHp > 0 && tank.activeShieldMaxHp() > 0) {
            val shRatio = (tank.shieldHp.toFloat() / tank.activeShieldMaxHp().toFloat()).coerceIn(0f, 1f)
            shapes.color = GameUiPalette.ACCENT_PRIMARY
            shapes.rect(barX, barY + 5.5f, barW * shRatio, 2.6f)
        }

        // Distinct colorblind-safe symbol + optional high-contrast backing ring + active turn chevron
        val s = spec.scale
        val sx = tank.x
        val sy = tank.y + 68f
        if (spec.drawBackingBadge) {
            shapes.color = GameUiPalette.TEXT_PRIMARY
            shapes.circle(sx, sy, 8.2f * s, 16)
            shapes.color = GameUiPalette.BG_CANVAS
            shapes.circle(sx, sy, 6.8f * s, 16)
        }
        rgbToColor(tank.colorRgb, 1f, scratchColor)
        shapes.color = scratchColor
        when (spec.geometry) {
            TankSymbolGeometry.CHEVRON_V -> {
                shapes.rectLine(sx - 4.8f * s, sy - 2f * s, sx, sy + 3f * s, 2f * s)
                shapes.rectLine(sx, sy + 3f * s, sx + 4.8f * s, sy - 2f * s, 2f * s)
            }
            TankSymbolGeometry.DIAMOND_LOZENGE -> {
                shapes.triangle(sx, sy + 4.4f * s, sx - 4.4f * s, sy, sx + 4.4f * s, sy)
                shapes.triangle(sx, sy - 4.4f * s, sx - 4.4f * s, sy, sx + 4.4f * s, sy)
            }
            TankSymbolGeometry.FIVE_POINT_STAR -> {
                UiIcons.drawStarIcon(shapes, sx, sy, scratchColor, bgCutout = null, scale = 0.45f * s)
            }
            TankSymbolGeometry.PLUS_CROSS -> {
                shapes.rect(sx - 4.2f * s, sy - 1.1f * s, 8.4f * s, 2.2f * s)
                shapes.rect(sx - 1.1f * s, sy - 4.2f * s, 2.2f * s, 8.4f * s)
            }
            TankSymbolGeometry.UPWARD_TRIANGLE -> {
                shapes.triangle(sx, sy + 4.6f * s, sx - 4.6f * s, sy - 3.2f * s, sx + 4.6f * s, sy - 3.2f * s)
            }
            TankSymbolGeometry.HEXAGON_POLY -> {
                shapes.circle(sx, sy, 4.2f * s, 6)
            }
        }
        if (isActive) {
            val bob = sin(animTime * 5f) * 2.8f
            val chevOffset = if (spec.drawBackingBadge) 11.5f * s else 9f
            shapes.color = GameUiPalette.ACCENT_WARN
            shapes.triangle(
                sx,
                sy + chevOffset + bob,
                sx - 5.5f,
                sy + chevOffset + 7.5f + bob,
                sx + 5.5f,
                sy + chevOffset + 7.5f + bob,
            )
        }
    }

    private fun drawTankSprite(batch: SpriteBatch, tank: TankState) {
        if (!tank.alive) {
            val wreckTex = sprites.tankWreckCharred
            val wreckH = 20f
            val wreckW = wreckH * (wreckTex.width.toFloat() / wreckTex.height.toFloat())
            batch.setColor(0.88f, 0.88f, 0.88f, 0.94f)
            batch.draw(
                wreckTex,
                tank.x - wreckW * 0.5f,
                tank.y - 1f,
                wreckW * 0.5f,
                2f,
                wreckW,
                wreckH,
                1f,
                1f,
                tank.hullAngleDeg,
                0,
                0,
                wreckTex.width,
                wreckTex.height,
                false,
                false,
            )
            batch.setColor(1f, 1f, 1f, 1f)
            return
        }

        if (tank.parachuteOpen) {
            val sway = sin(animTime * 5f + tank.index) * 8f
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(
                sprites.propParachute,
                tank.x - 20f,
                tank.y + 20f,
                20f,
                0f,
                40f,
                34f,
                1f,
                1f,
                sway,
                0,
                0,
                sprites.propParachute.width,
                sprites.propParachute.height,
                false,
                false,
            )
        }

        // Compute slope-adjusted turret pivot & barrel recoil kickback
        val hullRad = tank.hullAngleDeg * (PI.toFloat() / 180f)
        val pivotX = tank.x - sin(hullRad) * 14f
        val pivotY = tank.y + cos(hullRad) * 14f
        val aimRad = tank.angleDeg * (PI.toFloat() / 180f)
        val recoilDist = (tank.recoilTimer / 0.24f).coerceIn(0f, 1f) * 6.5f

        val barrelTex = sprites.tankTurretBarrel
        val barrelH = 7.0f
        val barrelW = (barrelH * (barrelTex.width.toFloat() / barrelTex.height.toFloat())).coerceAtMost(28f)
        batch.setColor(0.92f, 0.95f, 1.0f, 1f)
        batch.draw(
            barrelTex,
            pivotX - cos(aimRad) * recoilDist,
            pivotY - barrelH * 0.5f - sin(aimRad) * recoilDist,
            2f,
            barrelH * 0.5f,
            barrelW,
            barrelH,
            1f,
            1f,
            tank.angleDeg.toFloat(),
            0,
            0,
            barrelTex.width,
            barrelTex.height,
            false,
            false,
        )

        // Draw slope-aligned, aspect-preserved tinted 16-bit tank hull
        val hullTex = if (tank.gearOf(GearId.BASTION_DOME) > 0 || tank.shieldType == ShieldType.AEGIS) {
            sprites.tankHullHeavy
        } else {
            sprites.tankHullBase
        }
        val hullH = 21f
        val hullW = (hullH * (hullTex.width.toFloat() / hullTex.height.toFloat())).coerceAtMost(48f)
        val bobY = if (abs(tank.vx) > 6f && !tank.falling) abs(sin(tank.wheelPhase)) * 1.2f else 0f
        rgbToColor(tank.colorRgb, 1f, scratchColor2)
        // Brighten tint slightly so 16-bit hull shading and rivets stay crisp
        batch.setColor(
            (scratchColor2.r * 0.78f + 0.22f).coerceAtMost(1f),
            (scratchColor2.g * 0.78f + 0.22f).coerceAtMost(1f),
            (scratchColor2.b * 0.78f + 0.22f).coerceAtMost(1f),
            1f,
        )
        val flipX = tank.angleDeg > 90
        batch.draw(
            hullTex,
            tank.x - hullW * 0.5f,
            tank.y - 1f + bobY,
            hullW * 0.5f,
            2f,
            hullW,
            hullH,
            1f,
            1f,
            tank.hullAngleDeg,
            0,
            0,
            hullTex.width,
            hullTex.height,
            flipX,
            false,
        )
        batch.setColor(1f, 1f, 1f, 1f)
    }

    private fun biomeDirtColor(biome: Biome, out: Color): Color = when (biome) {
        Biome.ALPINE -> out.set(0.49f, 0.34f, 0.22f, 1f)
        Biome.CANYON -> out.set(0.76f, 0.35f, 0.10f, 1f)
        Biome.VOLCANO -> out.set(0.28f, 0.21f, 0.23f, 1f)
        Biome.GLACIER -> out.set(0.22f, 0.74f, 0.97f, 1f)
        Biome.NEON -> out.set(0.15f, 0.21f, 0.32f, 1f)
    }

    private fun rgbToColor(rgb: Int, alpha: Float, out: Color): Color {
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        return out.set(r, g, b, alpha)
    }

    fun dispose() {
        terrainRenderer.dispose()
    }

    enum class TankSymbolGeometry {
        CHEVRON_V,
        DIAMOND_LOZENGE,
        FIVE_POINT_STAR,
        PLUS_CROSS,
        UPWARD_TRIANGLE,
        HEXAGON_POLY,
    }

    data class TankSymbolVisualSpec(
        val geometry: TankSymbolGeometry,
        val scale: Float,
        val drawBackingBadge: Boolean,
        val hpBarOutlineThickness: Float,
    )

    companion object {
        fun computeFitZoom(viewW: Float, viewH: Float): Float =
            BattlefieldCameraState.computeFitZoom(viewW, viewH)

        fun computeMaxZoom(viewW: Float, viewH: Float): Float =
            BattlefieldCameraState.computeMaxZoom(viewW, viewH)

        fun computeAutoFollowZoom(fitZoom: Float): Float =
            BattlefieldCameraState.computeAutoFollowZoom(fitZoom)

        fun computeFitCenterY(viewH: Float, zoom: Float): Float =
            BattlefieldCameraState.computeFitCenterY(viewH, zoom)

        fun computeSmartDefaultCenterY(viewH: Float, zoom: Float, lowestAliveTankY: Float = BattlefieldCameraState.NO_TANK_Y): Float =
            BattlefieldCameraState.computeSmartDefaultCenterY(viewH, zoom, lowestAliveTankY)

        fun computeUnobstructedSkyTopY(
            cameraY: Float,
            viewH: Float,
            cameraZoom: Float,
            topHudBarH: Float = 64f,
            safeTop: Float = 0f,
        ): Float {
            val visTopY = cameraY + viewH * cameraZoom * 0.5f
            val hudWorldH = (topHudBarH + safeTop) * cameraZoom
            return (visTopY - hudWorldH).coerceAtMost(TerrainField.WORLD_H)
        }

        fun shouldShowCeilingIndicator(mode: WallMode, unobstructedSkyTopY: Float): Boolean =
            mode != WallMode.OPEN_SKY &&
                mode != WallMode.WRAP &&
                TerrainField.WORLD_H > unobstructedSkyTopY + 4f

        fun computeWindStreakY(index: Int, isJet: Boolean, unobstructedSkyTopY: Float): Float {
            val maxY = (unobstructedSkyTopY - 14f).coerceAtMost(TerrainField.WORLD_H - 18f)
            val row = index % 4
            return if (isJet) {
                val bandTop = maxY.coerceAtLeast(280f)
                val bandBottom = (bandTop - 96f).coerceAtLeast(220f)
                bandBottom + (bandTop - bandBottom) * (row / 3f)
            } else {
                val bandTop = (maxY - 110f).coerceIn(220f, 360f)
                val bandBottom = (bandTop - 90f).coerceAtLeast(160f)
                bandBottom + (bandTop - bandBottom) * (row / 3f)
            }
        }

        fun tankSymbolGeometry(symbol: TankSymbol): TankSymbolGeometry = when (symbol) {
            TankSymbol.CHEVRON -> TankSymbolGeometry.CHEVRON_V
            TankSymbol.DIAMOND -> TankSymbolGeometry.DIAMOND_LOZENGE
            TankSymbol.STAR -> TankSymbolGeometry.FIVE_POINT_STAR
            TankSymbol.CROSS -> TankSymbolGeometry.PLUS_CROSS
            TankSymbol.TRIANGLE -> TankSymbolGeometry.UPWARD_TRIANGLE
            TankSymbol.HEXAGON -> TankSymbolGeometry.HEXAGON_POLY
        }

        fun tankSymbolVisualSpec(symbol: TankSymbol, highContrast: Boolean): TankSymbolVisualSpec =
            TankSymbolVisualSpec(
                geometry = tankSymbolGeometry(symbol),
                scale = if (highContrast) 1.35f else 1.0f,
                drawBackingBadge = highContrast,
                hpBarOutlineThickness = if (highContrast) 2.4f else 1.5f,
            )
    }
}
