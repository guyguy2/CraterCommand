package com.happypuppy.cratercommand.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.happypuppy.cratercommand.HapticDriver
import com.happypuppy.cratercommand.HapticKind
import com.happypuppy.cratercommand.sim.GamePhase
import com.happypuppy.cratercommand.sim.SaveState
import com.happypuppy.cratercommand.sim.SimEvent

/**
 * Cooldown-throttled SFX pool, 5-track adaptive music state machine, managed loops, and haptics.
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

    private val sfxMap = HashMap<String, Sound>(24)
    private val lastPlayTimeNs = HashMap<String, Long>(24)
    private val musicMap = HashMap<MusicTrack, Music>(5)
    private var currentTrack: MusicTrack? = null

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
            "parachute_pop", "crate_collect", "aim_tick_detent", "shop_buy_clink",
            "turn_chime", "ui_tap",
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
                    volume = 0.42f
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
        playSfx("ui_tap", 0.7f)
        triggerHaptic(HapticKind.UI_TAP)
    }

    fun playAimDetent() {
        playSfx("aim_tick_detent", 0.45f)
        triggerHaptic(HapticKind.AIM_DETENT)
    }

    fun playShopBuy() {
        playSfx("shop_buy_clink", 0.85f)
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

        val shouldWind = soundEnabled && phase == GamePhase.PLAYING && kotlin.math.abs(windStrength) > 8f
        if (shouldWind && windLoopId == -1L) {
            val vol = (kotlin.math.abs(windStrength) / 80f).coerceIn(0.12f, 0.38f)
            windLoopId = windLoopSound?.loop(vol) ?: -1L
        } else if (!shouldWind && windLoopId != -1L) {
            windLoopSound?.stop(windLoopId)
            windLoopId = -1L
        }

        if (!musicEnabled) {
            stopAllMusic()
            return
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
                    playSfx(if (ev.heavy) "cannon_fire_heavy" else "cannon_fire_light", 0.9f)
                    triggerHaptic(if (ev.heavy) HapticKind.FIRE_HEAVY else HapticKind.FIRE_LIGHT)
                }
                is SimEvent.MirvSplit -> playSfx("mirv_split_pop", 0.85f)
                is SimEvent.Explosion -> {
                    val key = when {
                        ev.isNuke -> "explosion_nuke"
                        ev.radius >= 35f -> "explosion_large"
                        else -> "explosion_small"
                    }
                    playSfx(key, 0.95f)
                    triggerHaptic(HapticKind.EXPLOSION)
                }
                is SimEvent.Bounce -> playSfx("roller_bounce", 0.7f)
                is SimEvent.Burrow -> playSfx("drill_burrow", 0.75f)
                is SimEvent.LaserZap -> {
                    playSfx("laser_beam_zap", 0.9f)
                    triggerHaptic(HapticKind.FIRE_HEAVY)
                }
                is SimEvent.DirtSlump -> playSfx("dirt_slump_rumble", 0.45f, minCooldownNs = 160_000_000L)
                is SimEvent.DirtMound -> playSfx("dirt_mound_thump", 0.85f)
                is SimEvent.BridgeDeployed -> playSfx("bridge_deploy_clang", 0.85f)
                is SimEvent.NapalmSplash -> playSfx("napalm_sizzle", 0.8f)
                is SimEvent.ShieldHit -> playSfx(if (ev.ricochet) "shield_ricochet" else "shield_absorb", 0.85f)
                is SimEvent.ParachuteOpen -> playSfx("parachute_pop", 0.8f)
                is SimEvent.CrateCollected -> playSfx("crate_collect", 0.9f)
                is SimEvent.TurnChanged -> if (ev.isHuman) playSfx("turn_chime", 0.65f)
                is SimEvent.TankDestroyed -> {
                    playSfx("explosion_large", 0.95f)
                    triggerHaptic(HapticKind.EXPLOSION)
                }
                is SimEvent.MatchEnded -> triggerHaptic(HapticKind.MATCH_OVER)
                is SimEvent.RoundEnded -> Unit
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

    private fun playSfx(name: String, volume: Float, minCooldownNs: Long = DEFAULT_SFX_COOLDOWN_NS) {
        if (!soundEnabled) return
        val sound = sfxMap[name] ?: return
        val now = System.nanoTime()
        val prev = lastPlayTimeNs[name] ?: 0L
        if (now - prev < minCooldownNs) return
        lastPlayTimeNs[name] = now
        sound.play(volume)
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
            musicMap[desired]?.play()
        }
    }

    private fun stopAllMusic() {
        musicMap.values.forEach { if (it.isPlaying) it.stop() }
        currentTrack = null
    }

    companion object {
        private const val DEFAULT_SFX_COOLDOWN_NS = 50_000_000L // 50 ms >= 45 ms budget
    }
}
