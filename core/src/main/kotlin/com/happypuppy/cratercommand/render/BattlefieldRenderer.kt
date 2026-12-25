package com.happypuppy.cratercommand.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.happypuppy.cratercommand.sim.BallisticsSystem
import com.happypuppy.cratercommand.sim.CraterEngine
import com.happypuppy.cratercommand.sim.GearId
import com.happypuppy.cratercommand.sim.ShieldType
import com.happypuppy.cratercommand.sim.SimEvent
import com.happypuppy.cratercommand.sim.TankState
import com.happypuppy.cratercommand.sim.TankSymbol
import com.happypuppy.cratercommand.sim.TerrainField
import com.happypuppy.cratercommand.sim.WallMode
import com.happypuppy.cratercommand.sim.WeatherFront
import com.happypuppy.cratercommand.ui.GameUiPalette
import com.happypuppy.cratercommand.ui.GameUiPrimitives
import com.happypuppy.cratercommand.ui.UiTypography
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Zero-allocation battlefield renderer: cover-aspect sky backdrop, Pixmap terrain,
 * color-coded wall borders, wind/weather streaks, tank hulls/turrets/shields/symbols,
 * Ghost Previous Shot arc, trajectory stub, and pooled explosion/dirt particles.
 */
class BattlefieldRenderer(
    private val sprites: CraterSprites,
    private val fontScaleFactor: Float,
) {
    private val terrainRenderer = TerrainPixmapRenderer()
    private val layout = GlyphLayout()
    private val scratchColor = Color()
    private val scratchColor2 = Color()

    private class Particle {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var size = 3f
        var life = 0f
        var maxLife = 1f
        var gravity = 200f
        val color = Color(Color.WHITE)
    }

    private val particles = Array(140) { Particle() }

    private class ExplosionSpriteFx {
        var active = false
        var x = 0f
        var y = 0f
        var radius = 32f
        var life = 0f
        var maxLife = 0.4f
        var useSecondFrame = false
    }

    private val explosions = Array(16) { ExplosionSpriteFx() }

    private var shakeIntensity = 0f
    private var shakeTimer = 0f
    private var animTime = 0f

    // Camera zoom/pan state inside 1280x720 world
    var cameraZoom = 1.0f
    var cameraX = TerrainField.WORLD_W * 0.5f
    var cameraY = TerrainField.WORLD_H * 0.45f
    var manualCameraMode = false

    fun resetCamera(viewW: Float, viewH: Float) {
        manualCameraMode = false
        cameraZoom = computeFitZoom(viewW, viewH)
        cameraX = TerrainField.WORLD_W * 0.5f
        cameraY = computeFitCenterY(viewH, cameraZoom)
    }

    fun computeFitZoom(viewW: Float, viewH: Float): Float {
        // Fit the full 1280u battlefield width edge-to-edge on landscape phones so there are zero sidebars
        val zx = TerrainField.WORLD_W / viewW.coerceAtLeast(1f)
        val zy = TerrainField.WORLD_H / viewH.coerceAtLeast(1f)
        return zx.coerceIn(0.65f, max(zx, zy))
    }

    private fun computeFitCenterY(viewH: Float, zoom: Float): Float {
        val visibleH = viewH * zoom
        // Align terrain y=0 cleanly with the top edge of the bottom command rail
        return (visibleH * 0.38f).coerceIn(180f, TerrainField.WORLD_H * 0.5f)
    }

    fun adjustCamera(deltaZoom: Float, deltaWorldX: Float, deltaWorldY: Float, viewW: Float, viewH: Float) {
        val fitZoom = computeFitZoom(viewW, viewH)
        if (deltaZoom != 0f) {
            cameraZoom = (cameraZoom * deltaZoom).coerceIn(0.45f, fitZoom * 1.15f)
        }
        cameraX = (cameraX + deltaWorldX).coerceIn(140f, TerrainField.WORLD_W - 140f)
        cameraY = (cameraY + deltaWorldY).coerceIn(110f, TerrainField.WORLD_H - 90f)
    }

    fun onSimEvents(events: List<SimEvent>, reducedMotion: Boolean) {
        for (ev in events) {
            when (ev) {
                is SimEvent.Explosion -> {
                    spawnExplosion(ev.x, ev.y, ev.radius)
                    val count = if (ev.isNuke) 28 else 14
                    repeat(count) { i ->
                        val ang = (i / count.toFloat()) * MathUtils.PI2 + MathUtils.random(-0.2f, 0.2f)
                        val spd = MathUtils.random(40f, 160f + ev.radius * 2f)
                        val c = if (i % 3 == 0) GameUiPalette.ACCENT_WARN else if (i % 3 == 1) GameUiPalette.ACCENT_DANGER else Color.DARK_GRAY
                        spawnParticle(ev.x, ev.y, cos(ang) * spd, sin(ang) * spd + 45f, MathUtils.random(2.5f, 5.5f), 0.55f, 240f, c)
                    }
                    if (!reducedMotion) {
                        shakeIntensity = max(shakeIntensity, if (ev.isNuke) 11f else (ev.radius * 0.14f).coerceAtMost(7f))
                        shakeTimer = 0.26f
                    }
                }
                is SimEvent.DirtMound -> {
                    repeat(12) {
                        val vx = MathUtils.random(-70f, 70f)
                        val vy = MathUtils.random(40f, 120f)
                        spawnParticle(ev.x, ev.y, vx, vy, 3.5f, 0.45f, 260f, Color.valueOf("854D0E"))
                    }
                }
                is SimEvent.Fired -> {
                    if (!reducedMotion && ev.heavy) {
                        shakeIntensity = max(shakeIntensity, 3.5f)
                        shakeTimer = 0.12f
                    }
                }
                else -> Unit
            }
        }
    }

    private fun spawnExplosion(x: Float, y: Float, radius: Float) {
        for (fx in explosions) {
            if (!fx.active) {
                fx.active = true
                fx.x = x
                fx.y = y
                fx.radius = radius
                fx.life = 0.42f
                fx.maxLife = 0.42f
                fx.useSecondFrame = false
                return
            }
        }
    }

    private fun spawnParticle(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        size: Float,
        life: Float,
        gravity: Float,
        color: Color,
    ) {
        for (p in particles) {
            if (!p.active) {
                p.active = true
                p.x = x
                p.y = y
                p.vx = vx
                p.vy = vy
                p.size = size
                p.life = life
                p.maxLife = life
                p.gravity = gravity
                p.color.set(color)
                return
            }
        }
    }

    fun stepVisuals(dt: Float, engine: CraterEngine, viewW: Float, viewH: Float, reducedMotion: Boolean) {
        animTime += dt
        if (shakeTimer > 0f) {
            shakeTimer = (shakeTimer - dt).coerceAtLeast(0f)
            if (shakeTimer == 0f) shakeIntensity = 0f
        }
        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.vy -= p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
        for (fx in explosions) {
            if (!fx.active) continue
            fx.life -= dt
            fx.useSecondFrame = fx.life < fx.maxLife * 0.55f
            if (fx.life <= 0f) fx.active = false
        }

        // Gentle auto-follow when not in manual camera mode
        if (!manualCameraMode) {
            val fitZoom = computeFitZoom(viewW, viewH)
            val targetZoom: Float
            val targetX: Float
            val targetY: Float
            val proj = engine.projectiles.firstOrNull()
            val active = engine.activeTank()
            if (proj != null) {
                targetX = proj.x.coerceIn(220f, TerrainField.WORLD_W - 220f)
                targetY = proj.y.coerceIn(180f, TerrainField.WORLD_H - 120f)
                targetZoom = (fitZoom * 0.96f).coerceIn(0.75f, fitZoom)
            } else if (active != null && cameraZoom < fitZoom * 0.9f) {
                targetX = active.x.coerceIn(220f, TerrainField.WORLD_W - 220f)
                targetY = (active.y + 80f).coerceIn(180f, TerrainField.WORLD_H - 120f)
                targetZoom = cameraZoom
            } else {
                targetX = TerrainField.WORLD_W * 0.5f
                targetY = computeFitCenterY(viewH, fitZoom)
                targetZoom = fitZoom
            }
            val lerpRate = if (reducedMotion) 0.25f else (dt * 4.5f).coerceIn(0f, 0.35f)
            cameraX += (targetX - cameraX) * lerpRate
            cameraY += (targetY - cameraY) * lerpRate
            cameraZoom += (targetZoom - cameraZoom) * lerpRate
        }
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
    ) {
        terrainRenderer.syncIfDirty(engine.terrain)

        val shakeX = if (!reducedMotion && shakeTimer > 0f) MathUtils.random(-shakeIntensity, shakeIntensity) else 0f
        val shakeY = if (!reducedMotion && shakeTimer > 0f) MathUtils.random(-shakeIntensity, shakeIntensity) else 0f

        battleCamera.zoom = cameraZoom
        battleCamera.position.set(cameraX + shakeX, cameraY + shakeY, 0f)
        battleCamera.update()

        // 1. Cover-aspect backdrop across full camera viewport + Destructible Terrain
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
        batch.setColor(0.92f, 0.92f, 0.96f, 1f)
        batch.draw(
            bgTex,
            battleCamera.position.x - drawW * 0.5f,
            battleCamera.position.y - drawH * 0.5f,
            drawW,
            drawH,
        )
        batch.setColor(1f, 1f, 1f, 1f)

        // Draw destructible Pixmap terrain
        batch.draw(terrainRenderer.texture, 0f, 0f, arenaW, arenaH)
        batch.end()

        // 2. Arena border, wind/jetstream cues, trajectory stub, ghost shot, shields
        GameUiPrimitives.enableAlphaBlend()
        shapes.projectionMatrix = battleCamera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        drawWallModeBorders(shapes, engine.currentWallMode)
        drawWindAndWeatherCues(shapes, engine, reducedMotion)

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

        // Laser beams & shockwaves
        for (beam in engine.laserBeams) {
            val alpha = (beam.life / 0.35f).coerceIn(0f, 1f)
            shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, alpha)
            shapes.rectLine(beam.x1, beam.y1, beam.x2, beam.y2, 6f)
            shapes.color = scratchColor.set(1f, 1f, 1f, alpha)
            shapes.rectLine(beam.x1, beam.y1, beam.x2, beam.y2, 2.2f)
        }
        for (wave in engine.shockwaves) {
            val progress = 1f - (wave.life / wave.maxLife).coerceIn(0f, 1f)
            val r = wave.maxRadius * (0.25f + progress * 0.85f)
            rgbToColor(wave.colorRgb, 0.45f * (1f - progress), scratchColor)
            shapes.color = scratchColor
            shapes.circle(wave.x, wave.y, r, 24)
        }

        // Napalm burning pools
        for (e in engine.napalmEmbers) {
            shapes.color = scratchColor.set(0.98f, 0.45f, 0.09f, 0.9f)
            shapes.circle(e.x, e.y, 4.2f, 8)
            shapes.color = scratchColor.set(0.99f, 0.88f, 0.28f, 0.95f)
            shapes.circle(e.x, e.y + 1.5f, 2.2f, 6)
        }

        // Active shield domes
        for (tank in engine.tanks) {
            if (!tank.alive || tank.shieldHp <= 0) continue
            drawTankShield(shapes, tank)
        }

        // Pooled particles
        for (p in particles) {
            if (!p.active) continue
            val a = (p.life / p.maxLife).coerceIn(0f, 1f)
            shapes.color = scratchColor.set(p.color.r, p.color.g, p.color.b, a)
            shapes.rect(p.x - p.size * 0.5f, p.y - p.size * 0.5f, p.size, p.size)
        }

        // Tank HP bars & Colorblind Symbols
        for (tank in engine.tanks) {
            drawTankHudMarkers(shapes, tank, tank.index == engine.activeTankIndex)
        }
        shapes.end()

        // 3. Sprite Pass: Crates, Tanks, Turrets, Projectiles, Explosions
        batch.begin()
        for (crate in engine.crates) {
            if (!crate.alive) continue
            if (!crate.landed) {
                batch.draw(sprites.propParachute, crate.x - 16f, crate.y + 10f, 32f, 28f)
            }
            batch.draw(sprites.propSupplyCrate, crate.x - 12f, crate.y, 24f, 24f)
        }

        for (tank in engine.tanks) {
            drawTankSprite(batch, tank)
        }

        for (proj in engine.projectiles) {
            if (!proj.alive) continue
            val tex = sprites.projectileForWeapon(proj.weaponId)
            val rotDeg = atan2(proj.vy, proj.vx) * (180f / PI.toFloat())
            val size = if (proj.isSubmunition) 12f else 18f
            batch.draw(
                tex,
                proj.x - size * 0.5f,
                proj.y - size * 0.5f,
                size * 0.5f,
                size * 0.5f,
                size,
                size,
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

        for (fx in explosions) {
            if (!fx.active) continue
            val tex = if (fx.useSecondFrame) sprites.fxExplosion2 else sprites.fxExplosion1
            val scaleFactor = 1f + (1f - fx.life / fx.maxLife) * 0.45f
            val d = (fx.radius * 2.1f).coerceAtLeast(32f) * scaleFactor
            batch.setColor(1f, 1f, 1f, (fx.life / fx.maxLife).coerceIn(0f, 1f))
            batch.draw(tex, fx.x - d * 0.5f, fx.y - d * 0.5f, d, d)
            batch.setColor(1f, 1f, 1f, 1f)
        }

        // Small tank callout tags (HP / Name)
        for (tank in engine.tanks) {
            if (!tank.alive) continue
            rgbToColor(tank.colorRgb, 1f, scratchColor)
            val label = "${tank.name.take(6)}:${tank.hp}"
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, label,
                tank.x, tank.y + 46f,
                scale = fontScaleFactor * UiTypography.BATTLEFIELD_TANK_TAG,
                color = scratchColor,
            )
        }
        batch.end()
    }

    private fun drawWallModeBorders(shapes: ShapeRenderer, mode: WallMode) {
        if (mode == WallMode.OPEN_SKY) return
        val hex = mode.accentHex.removePrefix("#")
        val rgb = hex.toInt(16)
        rgbToColor(rgb, 0.72f, scratchColor)
        shapes.color = scratchColor
        val w = TerrainField.WORLD_W
        val h = TerrainField.WORLD_H
        shapes.rect(0f, 0f, 4f, h)
        shapes.rect(w - 4f, 0f, 4f, h)
        if (mode != WallMode.WRAP) {
            shapes.rect(0f, h - 4f, w, 4f)
        }
    }

    private fun drawWindAndWeatherCues(shapes: ShapeRenderer, engine: CraterEngine, reducedMotion: Boolean) {
        val wind = engine.valleyWind
        if (!reducedMotion && kotlin.math.abs(wind) > 5f) {
            shapes.color = scratchColor.set(0.58f, 0.75f, 0.95f, 0.18f)
            val dir = if (wind >= 0f) 1f else -1f
            val speed = wind * 1.4f
            for (i in 0 until 8) {
                val baseX = ((i * 173f + animTime * speed) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                val y = 460f + (i % 4) * 52f
                shapes.rectLine(baseX, y, baseX + dir * 24f, y, 1.5f)
            }
        }
        if (engine.currentWeather == WeatherFront.ASH_FALL && !reducedMotion) {
            shapes.color = scratchColor.set(0.96f, 0.62f, 0.04f, 0.35f)
            for (i in 0 until 14) {
                val ax = ((i * 97f + animTime * wind * 0.6f) % TerrainField.WORLD_W + TerrainField.WORLD_W) % TerrainField.WORLD_W
                val ay = ((680f - animTime * 42f - i * 47f) % 520f + 520f) % 520f + 160f
                shapes.circle(ax, ay, 2f, 6)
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

    private fun drawAimPreviewStub(
        shapes: ShapeRenderer,
        tank: TankState,
        wind: Float,
        gravity: Float,
        viscosity: Float,
        weather: WeatherFront,
    ) {
        val (vx0, vy0) = BallisticsSystem.initialVelocity(tank.angleDeg, tank.power)
        val rad = tank.angleDeg * (PI.toFloat() / 180f)
        var px = tank.x + cos(rad) * 18f
        var py = tank.y + 10f + sin(rad) * 18f
        var vx = vx0
        var vy = vy0
        val stepDt = 0.04f
        rgbToColor(tank.colorRgb, 0.85f, scratchColor)
        shapes.color = scratchColor
        for (i in 0 until 11) {
            val wTot = wind + BallisticsSystem.jetstreamBonus(py, wind, weather)
            vx += (wTot - viscosity * vx) * stepDt
            vy += (-gravity - viscosity * vy) * stepDt
            px += vx * stepDt
            py += vy * stepDt
            val r = (3.4f - i * 0.22f).coerceAtLeast(1.4f)
            shapes.circle(px, py, r, 8)
        }
    }

    private fun drawTankShield(shapes: ShapeRenderer, tank: TankState) {
        val pulse = 0.28f + 0.08f * sin(animTime * 4f)
        val col = when (tank.shieldType) {
            ShieldType.MIRROR -> GameUiPalette.ACCENT_PRIMARY
            ShieldType.AEGIS -> GameUiPalette.ACCENT_WARN
            ShieldType.BASTION -> GameUiPalette.ACCENT_SUCCESS
            else -> GameUiPalette.ACCENT_PRIMARY
        }
        shapes.color = scratchColor.set(col.r, col.g, col.b, pulse)
        shapes.circle(tank.x, tank.y + 9f, BallisticsSystem.SHIELD_HIT_RADIUS, 20)
    }

    private fun drawTankHudMarkers(shapes: ShapeRenderer, tank: TankState, isActive: Boolean) {
        if (!tank.alive) return
        val barW = 30f
        val barX = tank.x - barW * 0.5f
        val barY = tank.y + 28f
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(barX - 1f, barY - 1f, barW + 2f, 6f)
        val hpRatio = (tank.hp.toFloat() / tank.maxHp.toFloat()).coerceIn(0f, 1f)
        shapes.color = if (hpRatio > 0.45f) GameUiPalette.ACCENT_SUCCESS else if (hpRatio > 0.22f) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_DANGER
        shapes.rect(barX, barY, barW * hpRatio, 4f)

        if (tank.shieldHp > 0 && tank.activeShieldMaxHp() > 0) {
            val shRatio = (tank.shieldHp.toFloat() / tank.activeShieldMaxHp().toFloat()).coerceIn(0f, 1f)
            shapes.color = GameUiPalette.ACCENT_PRIMARY
            shapes.rect(barX, barY + 5f, barW * shRatio, 2.5f)
        }

        // Distinct colorblind-safe symbol + active turn chevron
        rgbToColor(tank.colorRgb, 1f, scratchColor)
        shapes.color = scratchColor
        val sx = tank.x
        val sy = tank.y + 62f
        when (tank.symbol) {
            TankSymbol.CHEVRON -> {
                shapes.rectLine(sx - 5f, sy - 2f, sx, sy + 3f, 2f)
                shapes.rectLine(sx, sy + 3f, sx + 5f, sy - 2f, 2f)
            }
            TankSymbol.DIAMOND -> {
                shapes.triangle(sx, sy + 4f, sx - 4f, sy, sx + 4f, sy)
                shapes.triangle(sx, sy - 4f, sx - 4f, sy, sx + 4f, sy)
            }
            TankSymbol.STAR, TankSymbol.TRIANGLE -> {
                shapes.triangle(sx, sy + 4.5f, sx - 4.5f, sy - 3f, sx + 4.5f, sy - 3f)
            }
            TankSymbol.CROSS -> {
                shapes.rect(sx - 4f, sy - 1f, 8f, 2f)
                shapes.rect(sx - 1f, sy - 4f, 2f, 8f)
            }
            TankSymbol.HEXAGON -> {
                shapes.circle(sx, sy, 4f, 6)
            }
        }
        if (isActive) {
            val bob = sin(animTime * 5f) * 2.5f
            shapes.color = GameUiPalette.ACCENT_WARN
            shapes.triangle(sx, sy + 9f + bob, sx - 5f, sy + 16f + bob, sx + 5f, sy + 16f + bob)
        }
    }

    private fun drawTankSprite(batch: SpriteBatch, tank: TankState) {
        if (!tank.alive) {
            batch.setColor(0.85f, 0.85f, 0.85f, 0.92f)
            batch.draw(sprites.tankWreckCharred, tank.x - 16f, tank.y, 32f, 20f)
            batch.setColor(1f, 1f, 1f, 1f)
            return
        }

        if (tank.parachuteOpen) {
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(sprites.propParachute, tank.x - 18f, tank.y + 18f, 36f, 30f)
        }

        // Draw barrel rotated around turret pivot
        val barrelTex = sprites.tankTurretBarrel
        val barrelW = 20f
        val barrelH = 7f
        val pivotX = tank.x
        val pivotY = tank.y + 12f
        batch.setColor(0.88f, 0.92f, 0.98f, 1f)
        batch.draw(
            barrelTex,
            pivotX,
            pivotY - barrelH * 0.5f,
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

        // Draw tinted tank hull
        val hullTex = if (tank.gearOf(GearId.BASTION_DOME) > 0 || tank.shieldType == ShieldType.AEGIS) {
            sprites.tankHullHeavy
        } else {
            sprites.tankHullBase
        }
        rgbToColor(tank.colorRgb, 1f, scratchColor2)
        batch.color = scratchColor2
        val flipX = tank.angleDeg > 90
        val hullW = 30f
        val hullH = 18f
        batch.draw(
            hullTex,
            tank.x - hullW * 0.5f,
            tank.y,
            hullW,
            hullH,
            0,
            0,
            hullTex.width,
            hullTex.height,
            flipX,
            false,
        )
        batch.setColor(1f, 1f, 1f, 1f)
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
}
