package com.happypuppy.cratercommand.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.math.MathUtils
import com.happypuppy.cratercommand.HapticDriver
import com.happypuppy.cratercommand.HapticKind
import com.happypuppy.cratercommand.sim.GamePhase
import com.happypuppy.cratercommand.sim.SaveState
import com.happypuppy.cratercommand.sim.SimEvent
import com.happypuppy.cratercommand.sim.TerrainField
import kotlin.math.abs

/**
 * 16-bit spatialized SFX pool with stereo world-X panning, subtle organic pitch variation,
 * dynamic music ducking on heavy impacts, 5-track adaptive music state machine, managed loops,
 * and haptics.
 */
class CraterAudioController(
    private val hapticDriver: HapticDriver,
) {
    enum class MusicTrack(val path: String) {
        TITLE("music/title_command.wav"),
        SHOP("music/armory_shop.wav"),
        BATTLE("music/battle_skirmish.wav"),
        SUDDEN_DEATH("music/battle_sudden_death.wav"),
        VICTORY("music/victory_fanfare.wav"),
    }

    var soundEnabled: Boolean = true
        private set
    var musicEnabled: Boolean = true
        private set
    var hapticsEnabled: Boolean = true
        private set

    private val sfxMap = HashMap<String, Sound>(32)
    private val lastPlayTimeNs = HashMap<String, Long>(32)
    private val musicMap = HashMap<MusicTrack, Music>(5)
    private var currentTrack: MusicTrack? = null
    private var musicDuckFactor: Float = 1.0f

    private var windLoopSound: Sound? = null
    private var windLoopId: Long = -1L
    private var treadLoopSound: Sound? = null
    private var treadLoopId: Long = -1L
    private var treadActiveFrames: Int = 0

    init {
        val sfxNames = listOf(
            "cannon_fire_light", "cannon_fire_heavy", "shell_whistle_down", "mirv_split_pop",
            "explosion_small", "explosion_large", "explosion_nuke", "roller_bounce",
            "drill_burrow", "laser_beam_zap", "dirt_slump_rumble", "dirt_mound_thump",
            "bridge_deploy_clang", "napalm_sizzle", "shield_absorb", "shield_ricochet",
            "shield_break", "parachute_pop", "crate_collect", "aim_tick_detent",
            "shop_buy_clink", "turn_chime", "ui_tap", "tank_land_thud", "tank_destroy_boom",
        )
        for (name in sfxNames) {
            val f = Gdx.files.internal("sfx/$name.wav")
            if (f.exists()) {
                sfxMap[name] = Gdx.audio.newSound(f)
            }
        }
        Gdx.files.internal("sfx/wind_ambience_loop.wav").takeIf { it.exists() }?.let {
            windLoopSound = Gdx.audio.newSound(it)
        }
        Gdx.files.internal("sfx/tank_tread_loop.wav").takeIf { it.exists() }?.let {
            treadLoopSound = Gdx.audio.newSound(it)
        }
        for (track in MusicTrack.entries) {
            val f = Gdx.files.internal(track.path)
            if (f.exists()) {
                musicMap[track] = Gdx.audio.newMusic(f).apply {
                    isLooping = track != MusicTrack.VICTORY
                    volume = BASE_MUSIC_VOLUME
                }
            }
        }
    }

    fun applySettings(save: SaveState) {
        soundEnabled = save.soundEnabled
        musicEnabled = save.musicEnabled
        hapticsEnabled = save.hapticsEnabled
        if (!musicEnabled) {
            stopAllMusic()
        }
        if (!soundEnabled) {
            stopLoops()
        }
    }

    fun playUiTap() {
        playSfx("ui_tap", 0.7f, pitchJitter = 0.03f)
        triggerHaptic(HapticKind.UI_TAP)
    }

    fun playAimDetent() {
        playSfx("aim_tick_detent", 0.45f, pitchJitter = 0.04f)
        triggerHaptic(HapticKind.AIM_DETENT)
    }

    fun playShopBuy() {
        playSfx("shop_buy_clink", 0.85f, pitchJitter = 0.03f)
        triggerHaptic(HapticKind.UI_TAP)
    }

    fun playTreadPulse() {
        if (!soundEnabled) return
        treadActiveFrames = 6
        if (treadLoopId == -1L) {
            treadLoopId = treadLoopSound?.loop(0.35f) ?: -1L
        }
    }

    fun updateLoopsAndMusic(phase: GamePhase, aliveCount: Int, windStrength: Float) {
        if (treadActiveFrames > 0) {
            treadActiveFrames--
            if (treadActiveFrames == 0 && treadLoopId != -1L) {
                treadLoopSound?.stop(treadLoopId)
                treadLoopId = -1L
            }
        }

        val shouldWind = soundEnabled && phase == GamePhase.PLAYING && abs(windStrength) > 8f
        val targetWindVol = (abs(windStrength) / 80f).coerceIn(0.10f, 0.36f)
        if (shouldWind && windLoopId == -1L) {
            windLoopId = windLoopSound?.loop(targetWindVol) ?: -1L
        } else if (shouldWind && windLoopId != -1L) {
            windLoopSound?.setVolume(windLoopId, targetWindVol)
        } else if (!shouldWind && windLoopId != -1L) {
            windLoopSound?.stop(windLoopId)
            windLoopId = -1L
        }

        if (!musicEnabled) {
            stopAllMusic()
            return
        }

        // Smoothly recover music ducking after heavy explosions
        if (musicDuckFactor < 1.0f) {
            musicDuckFactor = (musicDuckFactor + 0.022f).coerceAtMost(1.0f)
            currentTrack?.let { tr ->
                musicMap[tr]?.volume = BASE_MUSIC_VOLUME * musicDuckFactor
            }
        }

        val desired = when (phase) {
            GamePhase.INTRO -> null
            GamePhase.READY, GamePhase.MATCH_SETUP -> MusicTrack.TITLE
            GamePhase.ARMORY_SHOP, GamePhase.ROUND_SUMMARY -> MusicTrack.SHOP
            GamePhase.PLAYING, GamePhase.PASS_CURTAIN -> if (aliveCount <= 2) MusicTrack.SUDDEN_DEATH else MusicTrack.BATTLE
            GamePhase.PAUSED -> null
            GamePhase.MATCH_OVER -> MusicTrack.VICTORY
        }
        syncMusicTrack(desired)
    }

    fun onEvents(events: List<SimEvent>) {
        for (ev in events) {
            when (ev) {
                is SimEvent.Fired -> {
                    val pan = worldXToPan(ev.x)
                    playSfx(if (ev.heavy) "cannon_fire_heavy" else "cannon_fire_light", 0.92f, pan = pan, pitchJitter = 0.06f)
                    triggerHaptic(if (ev.heavy) HapticKind.FIRE_HEAVY else HapticKind.FIRE_LIGHT)
                }
                is SimEvent.ShellWhistle -> {
                    playSfx("shell_whistle_down", 0.58f, pan = worldXToPan(ev.x), pitchJitter = 0.05f, minCooldownNs = 300_000_000L)
                }
                is SimEvent.MirvSplit -> {
                    playSfx("mirv_split_pop", 0.88f, pan = worldXToPan(ev.x), pitchJitter = 0.05f)
                }
                is SimEvent.Explosion -> {
                    val key = when {
                        ev.isNuke -> "explosion_nuke"
                        ev.radius >= 35f -> "explosion_large"
                        else -> "explosion_small"
                    }
                    playSfx(key, 0.96f, pan = worldXToPan(ev.x), pitchJitter = 0.07f)
                    if (ev.isNuke) {
                        duckMusic(0.35f)
                    } else if (ev.radius >= 45f) {
                        duckMusic(0.65f)
                    }
                    triggerHaptic(HapticKind.EXPLOSION)
                }
                is SimEvent.Bounce -> playSfx("roller_bounce", 0.72f, pan = worldXToPan(ev.x), pitchJitter = 0.09f)
                is SimEvent.Burrow -> playSfx("drill_burrow", 0.75f, pan = worldXToPan(ev.x), pitchJitter = 0.06f, minCooldownNs = 120_000_000L)
                is SimEvent.LaserZap -> {
                    playSfx("laser_beam_zap", 0.92f, pan = worldXToPan((ev.x1 + ev.x2) * 0.5f), pitchJitter = 0.04f)
                    triggerHaptic(HapticKind.FIRE_HEAVY)
                }
                is SimEvent.DirtSlump -> playSfx("dirt_slump_rumble", 0.45f, pitchJitter = 0.08f, minCooldownNs = 160_000_000L)
                is SimEvent.DirtMound -> playSfx("dirt_mound_thump", 0.85f, pan = worldXToPan(ev.x), pitchJitter = 0.06f)
                is SimEvent.BridgeDeployed -> playSfx("bridge_deploy_clang", 0.86f, pan = worldXToPan(ev.x), pitchJitter = 0.04f)
                is SimEvent.NapalmSplash -> playSfx("napalm_sizzle", 0.82f, pan = worldXToPan(ev.x), pitchJitter = 0.07f)
                is SimEvent.ShieldHit -> playSfx(
                    if (ev.ricochet) "shield_ricochet" else "shield_absorb",
                    0.86f,
                    pan = worldXToPan(ev.x),
                    pitchJitter = 0.07f,
                )
                is SimEvent.ShieldBroken -> playSfx("shield_break", 0.92f, pan = worldXToPan(ev.x), pitchJitter = 0.04f)
                is SimEvent.ParachuteOpen -> playSfx("parachute_pop", 0.82f, pan = worldXToPan(ev.x), pitchJitter = 0.05f)
                is SimEvent.TankLanded -> {
                    if (ev.impactSpeed > 70f) {
                        val vol = (ev.impactSpeed / 280f).coerceIn(0.45f, 0.95f)
                        playSfx("tank_land_thud", vol, pan = worldXToPan(ev.x), pitchJitter = 0.07f)
                        if (ev.fallDamage > 0) triggerHaptic(HapticKind.FIRE_LIGHT)
                    }
                }
                is SimEvent.CrateCollected -> playSfx("crate_collect", 0.90f, pan = worldXToPan(ev.x))
                is SimEvent.TurnChanged -> if (ev.isHuman) playSfx("turn_chime", 0.65f)
                is SimEvent.TankDestroyed -> {
                    playSfx("tank_destroy_boom", 0.98f, pan = worldXToPan(ev.x), pitchJitter = 0.05f)
                    duckMusic(0.48f)
                    triggerHaptic(HapticKind.EXPLOSION)
                }
                is SimEvent.MatchEnded -> triggerHaptic(HapticKind.MATCH_OVER)
                is SimEvent.RoundEnded,
                is SimEvent.TankKnocked,
                is SimEvent.DamagePopup -> Unit
            }
        }
    }

    fun onPause() {
        stopLoops()
        currentTrack?.let { musicMap[it]?.pause() }
    }

    fun stopLoops() {
        if (windLoopId != -1L) {
            windLoopSound?.stop(windLoopId)
            windLoopId = -1L
        }
        if (treadLoopId != -1L) {
            treadLoopSound?.stop(treadLoopId)
            treadLoopId = -1L
        }
        treadActiveFrames = 0
    }

    fun dispose() {
        stopLoops()
        stopAllMusic()
        sfxMap.values.forEach { it.dispose() }
        sfxMap.clear()
        windLoopSound?.dispose()
        treadLoopSound?.dispose()
        musicMap.values.forEach { it.dispose() }
        musicMap.clear()
    }

    private fun duckMusic(targetFactor: Float) {
        if (targetFactor < musicDuckFactor) {
            musicDuckFactor = targetFactor
            currentTrack?.let { tr ->
                musicMap[tr]?.volume = BASE_MUSIC_VOLUME * musicDuckFactor
            }
        }
    }

    private fun worldXToPan(worldX: Float): Float {
        if (worldX <= 0f) return 0f
        return ((worldX / TerrainField.WORLD_W) * 2f - 1f).coerceIn(-0.72f, 0.72f)
    }

    private fun playSfx(
        name: String,
        volume: Float,
        pan: Float = 0f,
        pitchJitter: Float = 0f,
        minCooldownNs: Long = DEFAULT_SFX_COOLDOWN_NS,
    ) {
        if (!soundEnabled) return
        val sound = sfxMap[name] ?: return
        val now = System.nanoTime()
        val prev = lastPlayTimeNs[name] ?: 0L
        if (now - prev < minCooldownNs) return
        lastPlayTimeNs[name] = now
        val pitch = if (pitchJitter > 0f) MathUtils.random(1f - pitchJitter, 1f + pitchJitter) else 1f
        sound.play(volume, pitch, pan)
    }

    private fun triggerHaptic(kind: HapticKind) {
        if (hapticsEnabled) {
            hapticDriver.trigger(kind)
        }
    }

    private fun syncMusicTrack(desired: MusicTrack?) {
        if (desired == currentTrack) {
            if (desired != null) {
                val m = musicMap[desired]
                if (m != null && !m.isPlaying && desired != MusicTrack.VICTORY) {
                    m.volume = BASE_MUSIC_VOLUME * musicDuckFactor
                    m.play()
                }
            }
            return
        }
        currentTrack?.let { prev ->
            musicMap[prev]?.stop()
        }
        currentTrack = desired
        if (desired != null) {
            musicMap[desired]?.apply {
                volume = BASE_MUSIC_VOLUME * musicDuckFactor
                play()
            }
        }
    }

    private fun stopAllMusic() {
        musicMap.values.forEach { if (it.isPlaying) it.stop() }
        currentTrack = null
    }

    companion object {
        private const val BASE_MUSIC_VOLUME = 0.42f
        private const val DEFAULT_SFX_COOLDOWN_NS = 50_000_000L // 50 ms >= 45 ms budget
    }
}
