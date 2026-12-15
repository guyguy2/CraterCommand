#!/usr/bin/env python3
"""
Deterministic 22050 Hz 16-bit mono PCM WAV synthesizer for Crater Command.
Produces 5 music tracks (-6.0 dB peak), 22 SFX (-0.7 dB peak), and 2 loops (-4.0 dB peak).
"""
from __future__ import annotations

import os
import wave
import numpy as np

SR = 22050
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SFX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sfx")
MUSIC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "music")


def t_axis(dur_sec: float) -> np.ndarray:
    n = int(round(dur_sec * SR))
    return np.arange(n, dtype=np.float64) / SR


def write_wav(path: str, samples: np.ndarray, target_db: float) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    peak = float(np.max(np.abs(samples)))
    if peak < 1e-8:
        norm = np.zeros_like(samples)
    else:
        target_amp = 10.0 ** (target_db / 20.0)
        norm = samples * (target_amp / peak)
    pcm = np.clip(np.round(norm * 32767.0), -32768, 32767).astype(np.int16)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


def osc_square(freq: float, dur: float, duty: float = 0.5) -> np.ndarray:
    t = t_axis(dur)
    phase = (t * freq) % 1.0
    return np.where(phase < duty, 1.0, -1.0)


def osc_saw(freq: float, dur: float) -> np.ndarray:
    t = t_axis(dur)
    return 2.0 * ((t * freq) % 1.0) - 1.0


def fm_brass(freq: float, dur: float, mod_idx: float = 1.8) -> np.ndarray:
    t = t_axis(dur)
    env = np.minimum(1.0, t / 0.025) * np.exp(-t * 2.2)
    mod = np.sin(2.0 * np.pi * freq * 2.0 * t) * mod_idx * np.exp(-t * 3.0)
    return np.sin(2.0 * np.pi * freq * t + mod) * env


def sweep_sine(f0: float, f1: float, dur: float) -> np.ndarray:
    t = t_axis(dur)
    u = t / max(dur, 1e-6)
    freq = f0 * ((f1 / f0) ** u)
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase)


def place(buf: np.ndarray, src: np.ndarray, start_sec: float, gain: float = 1.0) -> None:
    idx = int(round(start_sec * SR))
    if idx >= len(buf) or idx + len(src) <= 0:
        return
    s0 = max(0, -idx)
    d0 = max(0, idx)
    cnt = min(len(src) - s0, len(buf) - d0)
    if cnt > 0:
        buf[d0 : d0 + cnt] += gain * src[s0 : s0 + cnt]


def midi_hz(note: int) -> float:
    return 440.0 * (2.0 ** ((note - 69) / 12.0))


def drum_kick(dur: float = 0.14) -> np.ndarray:
    t = t_axis(dur)
    return sweep_sine(140.0, 38.0, dur) * np.exp(-t * 22.0)


def drum_snare(rng: np.random.Generator, dur: float = 0.12) -> np.ndarray:
    t = t_axis(dur)
    n = int(round(dur * SR))
    noise = rng.normal(0.0, 1.0, n)
    tone = np.sin(2.0 * np.pi * 195.0 * t) * 0.45
    return (noise * 0.65 + tone) * np.exp(-t * 26.0)


def drum_hat(rng: np.random.Generator, dur: float = 0.05) -> np.ndarray:
    t = t_axis(dur)
    n = int(round(dur * SR))
    noise = rng.normal(0.0, 1.0, n)
    diff = np.diff(noise, prepend=0.0)
    return diff * np.exp(-t * 55.0)


def gen_music(rng: np.random.Generator) -> None:
    # 1. title_command.wav (Heroic 16-bit military brass & snare march, 12.8s @ 125 BPM)
    step = 60.0 / 125.0 / 2.0  # eighth note = 0.24s
    steps = 48
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    lead = [62, 62, 69, 69, 67, 65, 64, 62, 65, 65, 72, 72, 70, 69, 67, 69,
            74, 74, 72, 70, 69, 67, 65, 64, 62, 64, 65, 69, 67, 65, 64, 62,
            62, 69, 67, 69, 70, 69, 67, 65, 64, 65, 67, 69, 72, 70, 69, 64]
    bass = [38, 38, 45, 38, 41, 41, 43, 45] * 6
    for i in range(steps):
        t0 = i * step
        place(buf, fm_brass(midi_hz(lead[i]), step * 1.15, 2.0), t0, 0.55)
        place(buf, osc_saw(midi_hz(bass[i]), step * 0.85) * np.exp(-t_axis(step * 0.85) * 5.0), t0, 0.30)
        if i % 4 == 0:
            place(buf, drum_kick(), t0, 0.70)
        if i % 4 == 2 or i % 8 == 7:
            place(buf, drum_snare(rng), t0, 0.45)
        place(buf, drum_hat(rng), t0, 0.18)
    write_wav(os.path.join(MUSIC_DIR, "title_command.wav"), buf, -6.0)

    # 2. armory_shop.wav (Groovy tactical synth-bass loop, 120 BPM)
    step = 0.25
    steps = 32
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    arp = [57, 60, 64, 67, 69, 67, 64, 60, 55, 59, 62, 67, 64, 62, 59, 55] * 2
    sbass = [45, 45, 48, 45, 43, 43, 47, 43] * 4
    for i in range(steps):
        t0 = i * step
        place(buf, osc_square(midi_hz(arp[i]), step * 0.7, 0.25) * np.exp(-t_axis(step * 0.7) * 6.0), t0, 0.35)
        place(buf, fm_brass(midi_hz(sbass[i]), step * 0.9, 1.4), t0, 0.50)
        if i % 4 == 0:
            place(buf, drum_kick(), t0, 0.55)
        if i % 4 == 2:
            place(buf, drum_hat(rng), t0, 0.25)
    write_wav(os.path.join(MUSIC_DIR, "armory_shop.wav"), buf, -6.0)

    # 3. battle_skirmish.wav (Tense driving underscore, 132 BPM)
    step = 60.0 / 132.0 / 2.0
    steps = 48
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    mel = [64, 0, 67, 64, 71, 0, 69, 67, 64, 0, 62, 64, 67, 69, 67, 62] * 3
    bs = [40, 40, 43, 40, 45, 45, 43, 40] * 6
    for i in range(steps):
        t0 = i * step
        if mel[i] > 0:
            place(buf, osc_square(midi_hz(mel[i]), step * 0.9, 0.4) * np.exp(-t_axis(step * 0.9) * 4.0), t0, 0.38)
        place(buf, osc_saw(midi_hz(bs[i]), step * 0.85) * np.exp(-t_axis(step * 0.85) * 6.0), t0, 0.35)
        if i % 2 == 0:
            place(buf, drum_hat(rng), t0, 0.22)
        if i % 4 == 0:
            place(buf, drum_kick(), t0, 0.60)
        if i % 4 == 2:
            place(buf, drum_snare(rng), t0, 0.42)
    write_wav(os.path.join(MUSIC_DIR, "battle_skirmish.wav"), buf, -6.0)

    # 4. battle_sudden_death.wav (High-urgency pulse, 152 BPM)
    step = 60.0 / 152.0 / 2.0
    steps = 48
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    mel = [69, 72, 76, 72, 75, 72, 74, 71] * 6
    bs = [45, 45, 48, 45, 47, 45, 44, 43] * 6
    for i in range(steps):
        t0 = i * step
        place(buf, fm_brass(midi_hz(mel[i]), step * 0.85, 2.3), t0, 0.42)
        place(buf, osc_square(midi_hz(bs[i]), step * 0.8, 0.35) * np.exp(-t_axis(step * 0.8) * 7.0), t0, 0.34)
        place(buf, drum_hat(rng), t0, 0.24)
        if i % 2 == 0:
            place(buf, drum_kick(), t0, 0.65)
        if i % 4 == 2:
            place(buf, drum_snare(rng), t0, 0.50)
    write_wav(os.path.join(MUSIC_DIR, "battle_sudden_death.wav"), buf, -6.0)

    # 5. victory_fanfare.wav (Celebratory trumpet & chime cue)
    dur = 3.2
    buf = np.zeros(int(round(dur * SR)), dtype=np.float64)
    notes = [(0.0, 60, 0.16), (0.16, 64, 0.16), (0.32, 67, 0.16), (0.48, 72, 0.45),
             (0.95, 67, 0.20), (1.15, 72, 1.4)]
    for t0, n, d in notes:
        place(buf, fm_brass(midi_hz(n), d, 2.2), t0, 0.65)
        place(buf, fm_brass(midi_hz(n + 12), d * 0.8, 1.2), t0, 0.25)
    for t0 in (0.0, 0.32, 0.48, 1.15):
        place(buf, drum_snare(rng), t0, 0.45)
        place(buf, drum_kick(), t0, 0.55)
    write_wav(os.path.join(MUSIC_DIR, "victory_fanfare.wav"), buf, -6.0)


def gen_sfx(rng: np.random.Generator) -> None:
    # 1. cannon_fire_light.wav
    t = t_axis(0.24)
    s = sweep_sine(280.0, 58.0, 0.24) * np.exp(-t * 16.0) + rng.normal(0.0, 0.45, len(t)) * np.exp(-t * 20.0)
    write_wav(os.path.join(SFX_DIR, "cannon_fire_light.wav"), s, -0.7)

    # 2. cannon_fire_heavy.wav
    t = t_axis(0.40)
    s = sweep_sine(210.0, 36.0, 0.40) * np.exp(-t * 9.5) + rng.normal(0.0, 0.65, len(t)) * np.exp(-t * 12.0)
    write_wav(os.path.join(SFX_DIR, "cannon_fire_heavy.wav"), s, -0.7)

    # 3. shell_whistle_down.wav
    t = t_axis(0.45)
    s = sweep_sine(1400.0, 420.0, 0.45) * np.exp(-t * 3.0)
    write_wav(os.path.join(SFX_DIR, "shell_whistle_down.wav"), s, -0.7)

    # 4. mirv_split_pop.wav
    buf = np.zeros(int(0.32 * SR))
    for k in range(4):
        place(buf, sweep_sine(760.0 + k * 90.0, 220.0, 0.08) * np.exp(-t_axis(0.08) * 28.0), k * 0.045, 0.7)
    write_wav(os.path.join(SFX_DIR, "mirv_split_pop.wav"), buf, -0.7)

    # 5. explosion_small.wav
    t = t_axis(0.42)
    s = rng.normal(0.0, 1.0, len(t)) * np.exp(-t * 9.5) + sweep_sine(160.0, 38.0, 0.42) * np.exp(-t * 11.0)
    write_wav(os.path.join(SFX_DIR, "explosion_small.wav"), s, -0.7)

    # 6. explosion_large.wav
    t = t_axis(0.70)
    raw = rng.normal(0.0, 1.0, len(t))
    lp = np.convolve(raw, np.ones(6) / 6.0, mode="same")
    s = lp * np.exp(-t * 5.2) + sweep_sine(130.0, 28.0, 0.70) * np.exp(-t * 6.5)
    write_wav(os.path.join(SFX_DIR, "explosion_large.wav"), s, -0.7)

    # 7. explosion_nuke.wav
    t = t_axis(1.25)
    raw = rng.normal(0.0, 1.0, len(t))
    lp = np.convolve(raw, np.ones(11) / 11.0, mode="same")
    s = lp * np.exp(-t * 2.8) + sweep_sine(110.0, 22.0, 1.25) * np.exp(-t * 3.2)
    write_wav(os.path.join(SFX_DIR, "explosion_nuke.wav"), s, -0.7)

    # 8. roller_bounce.wav
    t = t_axis(0.14)
    s = sweep_sine(240.0, 480.0, 0.14) * np.exp(-t * 22.0)
    write_wav(os.path.join(SFX_DIR, "roller_bounce.wav"), s, -0.7)

    # 9. drill_burrow.wav
    t = t_axis(0.36)
    s = osc_saw(110.0, 0.36) * (0.5 + 0.5 * np.sin(2.0 * np.pi * 24.0 * t)) * np.exp(-t * 4.5)
    write_wav(os.path.join(SFX_DIR, "drill_burrow.wav"), s, -0.7)

    # 10. laser_beam_zap.wav
    t = t_axis(0.32)
    s = (sweep_sine(2400.0, 260.0, 0.32) + osc_square(880.0, 0.32, 0.2) * 0.4) * np.exp(-t * 9.0)
    write_wav(os.path.join(SFX_DIR, "laser_beam_zap.wav"), s, -0.7)

    # 11. dirt_slump_rumble.wav
    t = t_axis(0.35)
    lp = np.convolve(rng.normal(0.0, 1.0, len(t)), np.ones(12) / 12.0, mode="same")
    s = lp * np.sin(np.pi * t / 0.35)
    write_wav(os.path.join(SFX_DIR, "dirt_slump_rumble.wav"), s, -0.7)

    # 12. dirt_mound_thump.wav
    t = t_axis(0.28)
    s = sweep_sine(150.0, 45.0, 0.28) * np.exp(-t * 14.0) + rng.normal(0.0, 0.3, len(t)) * np.exp(-t * 18.0)
    write_wav(os.path.join(SFX_DIR, "dirt_mound_thump.wav"), s, -0.7)

    # 13. bridge_deploy_clang.wav
    t = t_axis(0.36)
    s = (np.sin(2 * np.pi * 420 * t) + 0.7 * np.sin(2 * np.pi * 685 * t) + 0.5 * np.sin(2 * np.pi * 1140 * t)) * np.exp(-t * 11.0)
    write_wav(os.path.join(SFX_DIR, "bridge_deploy_clang.wav"), s, -0.7)

    # 14. napalm_sizzle.wav
    t = t_axis(0.45)
    diff = np.diff(rng.normal(0.0, 1.0, len(t)), prepend=0.0)
    s = diff * np.exp(-t * 5.0)
    write_wav(os.path.join(SFX_DIR, "napalm_sizzle.wav"), s, -0.7)

    # 15. shield_absorb.wav
    t = t_axis(0.28)
    s = sweep_sine(520.0, 1180.0, 0.28) * np.exp(-t * 12.0)
    write_wav(os.path.join(SFX_DIR, "shield_absorb.wav"), s, -0.7)

    # 16. shield_ricochet.wav
    t = t_axis(0.26)
    s = sweep_sine(1800.0, 620.0, 0.26) * np.exp(-t * 13.0)
    write_wav(os.path.join(SFX_DIR, "shield_ricochet.wav"), s, -0.7)

    # 17. parachute_pop.wav
    t = t_axis(0.22)
    s = sweep_sine(220.0, 560.0, 0.22) * np.exp(-t * 15.0) + rng.normal(0.0, 0.25, len(t)) * np.exp(-t * 20.0)
    write_wav(os.path.join(SFX_DIR, "parachute_pop.wav"), s, -0.7)

    # 18. crate_collect.wav
    buf = np.zeros(int(0.30 * SR))
    place(buf, fm_brass(660.0, 0.12, 1.0), 0.0, 0.7)
    place(buf, fm_brass(880.0, 0.14, 1.0), 0.08, 0.7)
    place(buf, fm_brass(1320.0, 0.16, 1.0), 0.16, 0.8)
    write_wav(os.path.join(SFX_DIR, "crate_collect.wav"), buf, -0.7)

    # 19. aim_tick_detent.wav
    t = t_axis(0.04)
    s = np.sin(2.0 * np.pi * 1120.0 * t) * np.exp(-t * 85.0)
    write_wav(os.path.join(SFX_DIR, "aim_tick_detent.wav"), s, -0.7)

    # 20. shop_buy_clink.wav
    buf = np.zeros(int(0.24 * SR))
    place(buf, np.sin(2.0 * np.pi * 1320.0 * t_axis(0.10)) * np.exp(-t_axis(0.10) * 30.0), 0.0, 0.7)
    place(buf, np.sin(2.0 * np.pi * 1980.0 * t_axis(0.14)) * np.exp(-t_axis(0.14) * 24.0), 0.07, 0.9)
    write_wav(os.path.join(SFX_DIR, "shop_buy_clink.wav"), buf, -0.7)

    # 21. turn_chime.wav
    buf = np.zeros(int(0.28 * SR))
    place(buf, fm_brass(587.3, 0.14, 0.8), 0.0, 0.7)
    place(buf, fm_brass(880.0, 0.18, 0.8), 0.10, 0.8)
    write_wav(os.path.join(SFX_DIR, "turn_chime.wav"), buf, -0.7)

    # 22. ui_tap.wav
    t = t_axis(0.05)
    s = sweep_sine(900.0, 460.0, 0.05) * np.exp(-t * 65.0)
    write_wav(os.path.join(SFX_DIR, "ui_tap.wav"), s, -0.7)

    # Managed Loops (-4.0 dB peak)
    # 23. tank_tread_loop.wav
    t = t_axis(0.60)
    clatter = osc_square(48.0, 0.60, 0.35) * 0.45 + np.convolve(rng.normal(0.0, 0.6, len(t)), np.ones(5) / 5.0, mode="same")
    write_wav(os.path.join(SFX_DIR, "tank_tread_loop.wav"), clatter, -4.0)

    # 24. wind_ambience_loop.wav
    t = t_axis(1.50)
    wind_noise = np.convolve(rng.normal(0.0, 1.0, len(t)), np.ones(18) / 18.0, mode="same")
    mod = 0.65 + 0.35 * np.sin(2.0 * np.pi * 0.666 * t)
    write_wav(os.path.join(SFX_DIR, "wind_ambience_loop.wav"), wind_noise * mod, -4.0)


def main() -> None:
    rng = np.random.default_rng(19910515)
    gen_music(rng)
    gen_sfx(rng)
    print("Generated 5 music tracks + 22 SFX + 2 loops.")


if __name__ == "__main__":
    main()
