#!/usr/bin/env python3
"""
16-bit SNES SPC700 / Sega Genesis YM2612-inspired procedural audio synthesizer
for Crater Command (22050 Hz 16-bit signed mono PCM WAV).

Produces:
- 5 full-arrangement 16-bit music tracks (-6.0 dB peak, seamless circular wraparound)
- 25 multi-layered DSP/FM SFX (-0.7 dB peak)
- 2 phase-locked seamless ambience/engine loops (-4.0 dB peak)
"""
from __future__ import annotations

import math
import os
import wave
import numpy as np
from scipy import signal

SR = 22050
NYQ = SR * 0.5
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SFX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sfx")
MUSIC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "music")


def t_axis(dur_sec: float) -> np.ndarray:
    n = max(1, int(round(dur_sec * SR)))
    return np.arange(n, dtype=np.float64) / SR


def midi_hz(note: float) -> float:
    return 440.0 * (2.0 ** ((note - 69.0) / 12.0))


def write_wav(path: str, samples: np.ndarray, target_db: float) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    # Remove DC offset cleanly
    samples = samples - np.mean(samples)
    # Soft-clip tiny spikes before peak normalization so punch stays loud & warm
    peak = float(np.max(np.abs(samples)))
    if peak < 1e-8:
        norm = np.zeros_like(samples)
    else:
        scaled = samples / peak
        warm = np.tanh(scaled * 1.15) / np.tanh(1.15)
        target_amp = 10.0 ** (target_db / 20.0)
        norm = warm * target_amp
    pcm = np.clip(np.round(norm * 32767.0), -32768, 32767).astype(np.int16)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


def butter_lp(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    wn = min(0.95, max(0.005, cutoff_hz / NYQ))
    b, a = signal.butter(order, wn, btype="low")
    return signal.lfilter(b, a, x)


def butter_hp(x: np.ndarray, cutoff_hz: float, order: int = 2) -> np.ndarray:
    wn = min(0.95, max(0.005, cutoff_hz / NYQ))
    b, a = signal.butter(order, wn, btype="high")
    return signal.lfilter(b, a, x)


def butter_bp(x: np.ndarray, lo_hz: float, hi_hz: float, order: int = 2) -> np.ndarray:
    w0 = min(0.92, max(0.004, lo_hz / NYQ))
    w1 = min(0.97, max(w0 + 0.01, hi_hz / NYQ))
    b, a = signal.butter(order, [w0, w1], btype="band")
    return signal.lfilter(b, a, x)


def snes_echo(buf: np.ndarray, loop: bool, delay_sec: float = 0.18, feedback: float = 0.32, mix: float = 0.24) -> np.ndarray:
    """SNES SPC700-style damped low-pass echo with optional seamless circular loop wrap."""
    n = len(buf)
    d = max(1, int(round(delay_sec * SR)))
    wet = np.zeros(n, dtype=np.float64)
    tap_gain = mix
    src = butter_lp(buf, 3400.0, order=2)
    for k in range(1, 5):
        shift = d * k
        if loop:
            wet += np.roll(src, shift) * tap_gain
        elif shift < n:
            wet[shift:] += src[: n - shift] * tap_gain
        src = butter_lp(src, 2400.0, order=1)
        tap_gain *= feedback
    return buf + wet


def place(buf: np.ndarray, src: np.ndarray, start_sec: float, gain: float = 1.0, wrap: bool = False) -> None:
    idx = int(round(start_sec * SR))
    n = len(buf)
    m = len(src)
    if wrap:
        for offset in range(0, m, n):
            chunk = src[offset : min(m, offset + n)]
            pos = (idx + offset) % n
            first = min(len(chunk), n - pos)
            buf[pos : pos + first] += gain * chunk[:first]
            rem = len(chunk) - first
            if rem > 0:
                buf[0:rem] += gain * chunk[first : first + rem]
        return
    if idx >= n or idx + m <= 0:
        return
    s0 = max(0, -idx)
    d0 = max(0, idx)
    cnt = min(m - s0, n - d0)
    if cnt > 0:
        buf[d0 : d0 + cnt] += gain * src[s0 : s0 + cnt]


def sweep_sine(f0: float, f1: float, dur: float) -> np.ndarray:
    t = t_axis(dur)
    u = t / max(dur, 1e-6)
    freq = f0 * ((f1 / f0) ** u)
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase)


def fm_brass(freq: float, dur: float, mod_idx: float = 2.1, vib_hz: float = 5.4) -> np.ndarray:
    """YM2612 / 16-bit heroic brass lead with harmonic swell + subtle vibrato."""
    t = t_axis(dur)
    atk = np.minimum(1.0, t / 0.022)
    rel = np.minimum(1.0, np.maximum(0.0, (dur - t) / 0.035))
    env = atk * rel * (0.68 + 0.32 * np.exp(-t * 3.8))
    vib = 1.0 + 0.0045 * np.sin(2.0 * np.pi * vib_hz * t) * np.minimum(1.0, t / 0.14)
    ph = 2.0 * np.pi * np.cumsum(freq * vib) / SR
    mod1 = np.sin(ph * 1.0) * (mod_idx * (0.45 + 0.55 * np.exp(-t * 4.5)))
    mod2 = np.sin(ph * 2.0) * (mod_idx * 0.35 * np.exp(-t * 6.0))
    sig = np.sin(ph + mod1 + mod2) * env
    return butter_lp(sig, min(6800.0, freq * 8.5), order=2)


def fm_slap_bass(freq: float, dur: float) -> np.ndarray:
    """Punchy Sega Genesis YM2612 FM slap/synth bass."""
    t = t_axis(dur)
    rel = np.minimum(1.0, np.maximum(0.0, (dur - t) / 0.02))
    env = np.minimum(1.0, t / 0.004) * rel * (0.55 + 0.45 * np.exp(-t * 9.0))
    ph = 2.0 * np.pi * freq * t
    slap = np.sin(ph * 2.0) * (3.2 * np.exp(-t * 24.0) + 0.85 * np.exp(-t * 5.0))
    body = np.sin(ph + slap) + 0.45 * np.sin(ph)
    return butter_lp(body * env, 2600.0, order=2)


def snes_string_chord(notes: list[int], dur: float, cutoff: float = 1850.0) -> np.ndarray:
    """Warm detuned 16-bit SNES string/brass chord pad."""
    t = t_axis(dur)
    atk = np.minimum(1.0, t / 0.06)
    rel = np.minimum(1.0, np.maximum(0.0, (dur - t) / 0.08))
    env = atk * rel
    acc = np.zeros_like(t)
    for n in notes:
        f = midi_hz(n)
        for detune in (-0.004, 0.004):
            ff = f * (1.0 + detune)
            saw = 2.0 * ((t * ff) % 1.0) - 1.0
            acc += saw
    acc /= max(1, len(notes) * 2)
    return butter_lp(acc * env, cutoff, order=3)


def fm_pluck(freq: float, dur: float) -> np.ndarray:
    """Crisp 16-bit tactical synth pluck / bell."""
    t = t_axis(dur)
    env = np.minimum(1.0, t / 0.003) * np.exp(-t * 8.5)
    ph = 2.0 * np.pi * freq * t
    mod = np.sin(ph * 3.0) * (1.8 * np.exp(-t * 16.0))
    return butter_lp(np.sin(ph + mod) * env, 5600.0, order=2)


def drum_kick_16(dur: float = 0.16) -> np.ndarray:
    t = t_axis(dur)
    sub = sweep_sine(165.0, 38.0, dur) * np.exp(-t * 19.0)
    click = sweep_sine(1400.0, 220.0, dur) * np.exp(-t * 95.0) * 0.45
    return butter_lp(sub + click, 4200.0, order=2)


def drum_snare_16(rng: np.random.Generator, dur: float = 0.15) -> np.ndarray:
    t = t_axis(dur)
    noise = butter_bp(rng.normal(0.0, 1.0, len(t)), 900.0, 6500.0, order=2)
    body = sweep_sine(245.0, 145.0, dur) * np.exp(-t * 24.0) * 0.65
    wires = noise * np.exp(-t * 20.0) * 0.85
    return body + wires


def drum_tom_16(freq: float, dur: float = 0.16) -> np.ndarray:
    t = t_axis(dur)
    return sweep_sine(freq * 1.35, freq * 0.72, dur) * np.exp(-t * 16.0)


def drum_hat_16(rng: np.random.Generator, dur: float = 0.055, open_hat: bool = False) -> np.ndarray:
    t = t_axis(dur)
    noise = butter_hp(rng.normal(0.0, 1.0, len(t)), 5200.0, order=2)
    decay = 16.0 if open_hat else 58.0
    metallic = np.sin(2.0 * np.pi * 6120.0 * t) * 0.25 + np.sin(2.0 * np.pi * 7840.0 * t) * 0.20
    return (noise + metallic) * np.exp(-t * decay)


def gen_music(rng: np.random.Generator) -> None:
    # 1. title_command.wav (Heroic 16-bit military brass & snare march, D-minor/Dorian, 64 steps @ 126 BPM)
    step = 60.0 / 126.0 / 2.0
    steps = 64
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    lead = [
        # Section A: Heroic brass call
        62, 0, 69, 69, 67, 65, 64, 62,  65, 0, 72, 72, 70, 69, 67, 69,
        74, 0, 72, 70, 69, 67, 65, 64,  62, 64, 65, 69, 67, 65, 64, 0,
        # Section B: Rising triumphant counter-melody
        69, 0, 74, 74, 72, 70, 69, 67,  65, 67, 69, 72, 70, 69, 67, 65,
        67, 0, 70, 72, 74, 72, 70, 69,  69, 67, 65, 64, 62, 0, 64, 67,
    ]
    chords = [
        (0, [50, 53, 57]), (8, [53, 57, 60]), (16, [55, 58, 62]), (24, [57, 60, 64]),
        (32, [50, 53, 57]), (40, [48, 52, 55]), (48, [46, 50, 53]), (56, [45, 49, 52]),
    ]
    bass_pat = [
        38, 38, 45, 38, 38, 45, 41, 45,  41, 41, 48, 41, 41, 48, 43, 45,
        43, 43, 50, 43, 43, 50, 46, 43,  45, 45, 52, 45, 45, 43, 41, 40,
        38, 38, 45, 38, 38, 45, 41, 38,  36, 36, 43, 36, 36, 43, 40, 36,
        34, 34, 41, 34, 34, 41, 38, 34,  33, 33, 40, 33, 33, 36, 38, 40,
    ]
    for st, notes in chords:
        place(buf, snes_string_chord(notes, step * 7.8, cutoff=1750.0), st * step, 0.30, wrap=True)
    for i in range(steps):
        t0 = i * step
        if lead[i] > 0:
            dur_mult = 1.85 if (i + 1 < steps and lead[i + 1] == 0) else 0.96
            place(buf, fm_brass(midi_hz(lead[i]), step * dur_mult, 2.1), t0, 0.56, wrap=True)
        place(buf, fm_slap_bass(midi_hz(bass_pat[i]), step * 0.88), t0, 0.44, wrap=True)
        if i % 4 == 0 or (i % 16 == 14):
            place(buf, drum_kick_16(), t0, 0.68, wrap=True)
        if i % 4 == 2 or i % 16 == 15 or (i in (30, 31, 62, 63)):
            place(buf, drum_snare_16(rng), t0, 0.48, wrap=True)
        if i == 61:
            place(buf, drum_tom_16(175.0), t0, 0.42, wrap=True)
        place(buf, drum_hat_16(rng, open_hat=(i % 8 == 6)), t0, 0.16, wrap=True)
    buf = snes_echo(buf, loop=True, delay_sec=step * 1.5, feedback=0.28, mix=0.20)
    write_wav(os.path.join(MUSIC_DIR, "title_command.wav"), buf, -6.0)

    # 2. armory_shop.wav (Groovy 16-bit tactical synth-funk, A-Dorian, 64 steps @ 118 BPM)
    step = 60.0 / 118.0 / 2.0
    steps = 64
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    arp = [
        69, 64, 67, 72, 71, 67, 64, 62,  67, 62, 64, 69, 67, 64, 62, 59,
        69, 64, 67, 74, 72, 69, 67, 64,  67, 69, 71, 74, 72, 71, 69, 64,
    ] * 2
    sbass = [
        45, 0, 45, 48, 50, 0, 48, 45,  43, 0, 43, 47, 48, 0, 47, 43,
        45, 0, 45, 50, 52, 0, 50, 48,  43, 45, 47, 48, 50, 48, 47, 43,
    ] * 2
    pad_chords = [
        (0, [57, 60, 64, 67]), (8, [55, 59, 62, 66]),
        (16, [57, 60, 64, 69]), (24, [55, 59, 62, 67]),
        (32, [57, 60, 64, 67]), (40, [53, 57, 60, 64]),
        (48, [55, 59, 62, 67]), (56, [52, 55, 59, 64]),
    ]
    for st, notes in pad_chords:
        place(buf, snes_string_chord(notes, step * 7.6, cutoff=1500.0), st * step, 0.24, wrap=True)
    for i in range(steps):
        t0 = i * step
        place(buf, fm_pluck(midi_hz(arp[i]), step * 0.95), t0, 0.36, wrap=True)
        if sbass[i] > 0:
            place(buf, fm_slap_bass(midi_hz(sbass[i]), step * 1.15), t0, 0.56, wrap=True)
        if i % 4 == 0 or i % 8 == 6:
            place(buf, drum_kick_16(), t0, 0.55, wrap=True)
        if i % 4 == 2:
            place(buf, drum_snare_16(rng), t0, 0.36, wrap=True)
        place(buf, drum_hat_16(rng, open_hat=(i % 8 == 7)), t0, 0.20, wrap=True)
    buf = snes_echo(buf, loop=True, delay_sec=step * 1.5, feedback=0.26, mix=0.22)
    write_wav(os.path.join(MUSIC_DIR, "armory_shop.wav"), buf, -6.0)

    # 3. battle_skirmish.wav (Driving 16-bit tactical artillery groove, E-minor, 64 steps @ 132 BPM)
    step = 60.0 / 132.0 / 2.0
    steps = 64
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    mel = [
        64, 0, 67, 64, 71, 0, 69, 67,  64, 0, 62, 64, 67, 69, 67, 62,
        64, 0, 67, 71, 74, 0, 72, 71,  69, 67, 64, 67, 66, 0, 62, 0,
        71, 0, 74, 71, 76, 0, 74, 71,  72, 0, 71, 69, 67, 69, 71, 0,
        69, 0, 67, 66, 64, 67, 69, 71,  67, 66, 64, 62, 64, 0, 59, 0,
    ]
    bs = [
        40, 40, 47, 40, 43, 43, 47, 43,  45, 45, 52, 45, 43, 43, 42, 40,
        40, 40, 47, 40, 43, 43, 50, 43,  45, 45, 48, 45, 47, 47, 42, 38,
    ] * 2
    b_chords = [
        (0, [52, 55, 59]), (8, [55, 59, 62]), (16, [57, 60, 64]), (24, [59, 62, 66]),
        (32, [52, 55, 59]), (40, [48, 52, 55]), (48, [50, 54, 57]), (56, [47, 51, 54]),
    ]
    for st, notes in b_chords:
        place(buf, snes_string_chord(notes, step * 7.6, cutoff=1650.0), st * step, 0.24, wrap=True)
    for i in range(steps):
        t0 = i * step
        if mel[i] > 0:
            dur_m = 1.75 if (i + 1 < steps and mel[i + 1] == 0) else 0.92
            place(buf, fm_brass(midi_hz(mel[i]), step * dur_m, 1.9), t0, 0.46, wrap=True)
        if i % 2 == 0:
            place(buf, fm_pluck(midi_hz(bs[i] + 24), step * 0.65), t0, 0.20, wrap=True)
        place(buf, fm_slap_bass(midi_hz(bs[i]), step * 0.85), t0, 0.44, wrap=True)
        if i % 4 == 0 or i % 16 == 10:
            place(buf, drum_kick_16(), t0, 0.62, wrap=True)
        if i % 4 == 2 or i in (31, 62, 63):
            place(buf, drum_snare_16(rng), t0, 0.44, wrap=True)
        if i == 60:
            place(buf, drum_tom_16(200.0), t0, 0.40, wrap=True)
        if i == 61:
            place(buf, drum_tom_16(150.0), t0, 0.40, wrap=True)
        place(buf, drum_hat_16(rng, open_hat=(i % 8 == 6)), t0, 0.18, wrap=True)
    buf = snes_echo(buf, loop=True, delay_sec=step * 1.5, feedback=0.25, mix=0.18)
    write_wav(os.path.join(MUSIC_DIR, "battle_skirmish.wav"), buf, -6.0)

    # 4. battle_sudden_death.wav (High-urgency 16-bit boss/final-duel pulse, A-minor, 64 steps @ 152 BPM)
    step = 60.0 / 152.0 / 2.0
    steps = 64
    buf = np.zeros(int(round(steps * step * SR)), dtype=np.float64)
    mel = [
        69, 72, 76, 72, 75, 72, 74, 71,  69, 72, 76, 79, 76, 74, 72, 71,
        72, 76, 79, 76, 77, 76, 74, 72,  71, 74, 76, 74, 72, 71, 69, 68,
    ] * 2
    bs = [
        45, 45, 52, 45, 48, 45, 47, 45,  45, 45, 52, 45, 44, 44, 43, 43,
        41, 41, 48, 41, 43, 43, 50, 43,  40, 40, 47, 40, 44, 44, 47, 44,
    ] * 2
    sd_chords = [
        (0, [57, 60, 64]), (16, [53, 57, 60]), (32, [55, 59, 62]), (48, [52, 56, 59]),
    ]
    for st, notes in sd_chords:
        place(buf, snes_string_chord(notes, step * 15.5, cutoff=2000.0), st * step, 0.22, wrap=True)
    for i in range(steps):
        t0 = i * step
        place(buf, fm_brass(midi_hz(mel[i]), step * 0.90, 2.4), t0, 0.46, wrap=True)
        place(buf, fm_slap_bass(midi_hz(bs[i]), step * 0.82), t0, 0.44, wrap=True)
        place(buf, drum_hat_16(rng, open_hat=(i % 8 == 7)), t0, 0.20, wrap=True)
        if i % 2 == 0:
            place(buf, drum_kick_16(), t0, 0.66, wrap=True)
        if i % 4 == 2 or i in (31, 61, 62, 63):
            place(buf, drum_snare_16(rng), t0, 0.50, wrap=True)
    buf = snes_echo(buf, loop=True, delay_sec=step * 2.0, feedback=0.28, mix=0.18)
    write_wav(os.path.join(MUSIC_DIR, "battle_sudden_death.wav"), buf, -6.0)

    # 5. victory_fanfare.wav (Triumphant 16-bit SNES brass fanfare + bell sparkle, 3.8s)
    dur = 3.8
    buf = np.zeros(int(round(dur * SR)), dtype=np.float64)
    notes = [
        (0.00, 60, 0.14), (0.14, 64, 0.14), (0.28, 67, 0.14), (0.42, 72, 0.48),
        (0.92, 67, 0.18), (1.10, 72, 0.22), (1.32, 76, 1.65),
    ]
    for t0, n, d in notes:
        place(buf, fm_brass(midi_hz(n), d, 2.3), t0, 0.60)
        place(buf, fm_brass(midi_hz(n - 5), d * 0.95, 1.6), t0, 0.30)
        place(buf, fm_pluck(midi_hz(n + 12), min(0.55, d)), t0, 0.26)
    place(buf, snes_string_chord([60, 64, 67, 72], 2.0, cutoff=2400.0), 1.32, 0.34)
    for t0 in (0.0, 0.28, 0.42, 1.10, 1.32):
        place(buf, drum_snare_16(rng), t0, 0.46)
        place(buf, drum_kick_16(), t0, 0.58)
    buf = snes_echo(buf, loop=False, delay_sec=0.22, feedback=0.36, mix=0.28)
    write_wav(os.path.join(MUSIC_DIR, "victory_fanfare.wav"), buf, -6.0)


def gen_sfx(rng: np.random.Generator) -> None:
    # 1. cannon_fire_light.wav (crisp metallic breech click + punchy propellant pop + sub thump)
    dur = 0.28
    t = t_axis(dur)
    sub = sweep_sine(310.0, 52.0, dur) * np.exp(-t * 17.0)
    crack = butter_bp(rng.normal(0.0, 1.0, len(t)), 700.0, 4800.0) * np.exp(-t * 32.0) * 0.85
    breech = (np.sin(2 * np.pi * 1680 * t) + 0.5 * np.sin(2 * np.pi * 2410 * t)) * np.exp(-t * 70.0) * 0.35
    tail = butter_lp(rng.normal(0.0, 1.0, len(t)), 680.0) * np.exp(-t * 11.0) * 0.45
    write_wav(os.path.join(SFX_DIR, "cannon_fire_light.wav"), sub + crack + breech + tail, -0.7)

    # 2. cannon_fire_heavy.wav (heavy artillery howitzer boom + shock crack + canyon tail)
    dur = 0.52
    t = t_axis(dur)
    sub = sweep_sine(225.0, 32.0, dur) * np.exp(-t * 8.5)
    crack = butter_bp(rng.normal(0.0, 1.0, len(t)), 450.0, 3800.0) * np.exp(-t * 22.0) * 0.95
    roar = butter_lp(rng.normal(0.0, 1.0, len(t)), 520.0) * np.exp(-t * 6.5) * 0.80
    breech = np.sin(2 * np.pi * 1180 * t) * np.exp(-t * 55.0) * 0.32
    s = snes_echo(sub + crack + roar + breech, loop=False, delay_sec=0.09, feedback=0.22, mix=0.18)
    write_wav(os.path.join(SFX_DIR, "cannon_fire_heavy.wav"), s, -0.7)

    # 3. shell_whistle_down.wav (iconic Doppler falling artillery whistle + wind rush)
    dur = 0.58
    t = t_axis(dur)
    env = np.sin(np.pi * t / dur) ** 0.7 * np.exp(-t * 1.4)
    whistle = sweep_sine(1680.0, 410.0, dur) * 0.72 + sweep_sine(3360.0, 820.0, dur) * 0.18
    air = butter_bp(rng.normal(0.0, 1.0, len(t)), 900.0, 3200.0) * 0.16
    write_wav(os.path.join(SFX_DIR, "shell_whistle_down.wav"), (whistle + air) * env, -0.7)

    # 4. mirv_split_pop.wav (rapid ascending pneumatic warhead canister burst)
    buf = np.zeros(int(0.38 * SR))
    for k in range(5):
        st = k * 0.042
        pop = sweep_sine(680.0 + k * 140.0, 220.0 + k * 35.0, 0.085) * np.exp(-t_axis(0.085) * 28.0)
        hiss = butter_hp(rng.normal(0.0, 1.0, len(pop)), 2200.0) * np.exp(-t_axis(0.085) * 35.0) * 0.40
        place(buf, pop + hiss, st, 0.78)
    write_wav(os.path.join(SFX_DIR, "mirv_split_pop.wav"), buf, -0.7)

    # 5. explosion_small.wav (4-layer 16-bit crater blast: crack + sub + fireball + grit)
    dur = 0.50
    t = t_axis(dur)
    crack = butter_bp(rng.normal(0.0, 1.0, len(t)), 900.0, 5200.0) * np.exp(-t * 36.0) * 0.90
    sub = sweep_sine(180.0, 34.0, dur) * np.exp(-t * 10.5) * 1.10
    fire = butter_lp(rng.normal(0.0, 1.0, len(t)), 850.0) * np.exp(-t * 7.8) * 0.85
    grit = butter_bp(rng.normal(0.0, 1.0, len(t)), 1800.0, 4600.0) * (np.abs(np.sin(2 * np.pi * 24 * t)) ** 2) * np.exp(-t * 9.0) * 0.30
    write_wav(os.path.join(SFX_DIR, "explosion_small.wav"), crack + sub + fire + grit, -0.7)

    # 6. explosion_large.wav (heavy artillery crater detonation + rolling rumble echo)
    dur = 0.86
    t = t_axis(dur)
    crack = butter_bp(rng.normal(0.0, 1.0, len(t)), 600.0, 4400.0) * np.exp(-t * 24.0) * 0.95
    sub = sweep_sine(148.0, 26.0, dur) * np.exp(-t * 5.8) * 1.25
    roar = butter_lp(rng.normal(0.0, 1.0, len(t)), 580.0) * np.exp(-t * 4.4) * 0.95
    debris = butter_bp(rng.normal(0.0, 1.0, len(t)), 1400.0, 4200.0) * np.exp(-t * 5.8) * 0.32
    s = snes_echo(crack + sub + roar + debris, loop=False, delay_sec=0.11, feedback=0.28, mix=0.22)
    write_wav(os.path.join(SFX_DIR, "explosion_large.wav"), s, -0.7)

    # 7. explosion_nuke.wav (colossal Megaton shockwave + deep seismic sub + double canyon echo)
    dur = 1.65
    t = t_axis(dur)
    flash = butter_bp(rng.normal(0.0, 1.0, len(t)), 800.0, 6200.0) * np.exp(-t * 16.0) * 1.05
    sub1 = sweep_sine(125.0, 20.0, dur) * np.exp(-t * 2.5) * 1.35
    sub2 = sweep_sine(85.0, 24.0, dur) * np.exp(-np.maximum(0.0, t - 0.14) * 3.0) * (t >= 0.14) * 0.70
    roar = butter_lp(rng.normal(0.0, 1.0, len(t)), 420.0) * np.exp(-t * 2.1) * 1.10
    crackle = butter_bp(rng.normal(0.0, 1.0, len(t)), 1600.0, 4800.0) * np.exp(-t * 3.2) * 0.35
    s = snes_echo(flash + sub1 + sub2 + roar + crackle, loop=False, delay_sec=0.17, feedback=0.35, mix=0.28)
    write_wav(os.path.join(SFX_DIR, "explosion_nuke.wav"), s, -0.7)

    # 8. roller_bounce.wav (metallic armored ball clank & springy rebound)
    dur = 0.17
    t = t_axis(dur)
    boing = sweep_sine(210.0, 520.0, dur) * np.exp(-t * 20.0)
    clank = (np.sin(2 * np.pi * 880 * t) + 0.6 * np.sin(2 * np.pi * 1390 * t)) * np.exp(-t * 38.0) * 0.45
    write_wav(os.path.join(SFX_DIR, "roller_bounce.wav"), boing + clank, -0.7)

    # 9. drill_burrow.wav (chunky grinding rock-auger rumble + grit)
    dur = 0.36
    t = t_axis(dur)
    env = np.minimum(1.0, t / 0.02) * np.exp(-t * 4.2)
    ph = 2.0 * np.pi * 92.0 * t
    grind = np.sin(ph + 2.8 * np.sin(ph * 1.5)) * (0.6 + 0.4 * np.sin(2 * np.pi * 28.0 * t))
    grit = butter_bp(rng.normal(0.0, 1.0, len(t)), 650.0, 2800.0) * 0.55
    write_wav(os.path.join(SFX_DIR, "drill_burrow.wav"), (grind + grit) * env, -0.7)

    # 10. laser_beam_zap.wav (16-bit Neo-Geo energy cannon discharge + harmonic shimmer)
    dur = 0.38
    t = t_axis(dur)
    zap = sweep_sine(3100.0, 210.0, dur) * np.exp(-t * 7.5)
    fm = np.sin(2 * np.pi * 920 * t + 3.0 * np.sin(2 * np.pi * 340 * t)) * np.exp(-t * 9.5) * 0.55
    sizzle = butter_hp(rng.normal(0.0, 1.0, len(t)), 3200.0) * np.exp(-t * 14.0) * 0.35
    write_wav(os.path.join(SFX_DIR, "laser_beam_zap.wav"), zap + fm + sizzle, -0.7)

    # 11. dirt_slump_rumble.wav (organic cascading gravel & soil avalanche)
    dur = 0.38
    t = t_axis(dur)
    env = np.sin(np.pi * t / dur)
    rumble = butter_lp(rng.normal(0.0, 1.0, len(t)), 460.0) * 0.85
    pebbles = butter_bp(rng.normal(0.0, 1.0, len(t)), 1100.0, 3200.0) * (0.5 + 0.5 * np.sin(2 * np.pi * 19 * t)) * 0.35
    write_wav(os.path.join(SFX_DIR, "dirt_slump_rumble.wav"), (rumble + pebbles) * env, -0.7)

    # 12. dirt_mound_thump.wav (heavy earthy splat + low thud)
    dur = 0.32
    t = t_axis(dur)
    thud = sweep_sine(165.0, 40.0, dur) * np.exp(-t * 13.0)
    splat = butter_bp(rng.normal(0.0, 1.0, len(t)), 300.0, 1600.0) * np.exp(-t * 16.0) * 0.65
    write_wav(os.path.join(SFX_DIR, "dirt_mound_thump.wav"), thud + splat, -0.7)

    # 13. bridge_deploy_clang.wav (industrial steel girder lock-in clang)
    dur = 0.42
    t = t_axis(dur)
    clang = (
        np.sin(2 * np.pi * 390 * t)
        + 0.75 * np.sin(2 * np.pi * 642 * t)
        + 0.55 * np.sin(2 * np.pi * 1118 * t)
        + 0.35 * np.sin(2 * np.pi * 1890 * t)
    ) * np.exp(-t * 9.5)
    thump = sweep_sine(180.0, 60.0, dur) * np.exp(-t * 22.0) * 0.65
    write_wav(os.path.join(SFX_DIR, "bridge_deploy_clang.wav"), clang + thump, -0.7)

    # 14. napalm_sizzle.wav (whooshing liquid-fire ignition + crackling hiss)
    dur = 0.55
    t = t_axis(dur)
    whoosh = butter_bp(rng.normal(0.0, 1.0, len(t)), 280.0, 1400.0) * np.exp(-t * 5.2) * 0.75
    sizzle = butter_hp(rng.normal(0.0, 1.0, len(t)), 2400.0) * np.exp(-t * 4.5) * 0.70
    write_wav(os.path.join(SFX_DIR, "napalm_sizzle.wav"), whoosh + sizzle, -0.7)

    # 15. shield_absorb.wav (resonant sci-fi forcefield hum-absorption)
    dur = 0.32
    t = t_axis(dur)
    sh = sweep_sine(480.0, 1280.0, dur) * np.exp(-t * 11.0)
    harm = np.sin(2 * np.pi * 760 * t + 2.0 * np.sin(2 * np.pi * 240 * t)) * np.exp(-t * 12.0) * 0.45
    write_wav(os.path.join(SFX_DIR, "shield_absorb.wav"), sh + harm, -0.7)

    # 16. shield_ricochet.wav (classic metallic plasma deflection zing!)
    dur = 0.32
    t = t_axis(dur)
    zing = sweep_sine(2400.0, 560.0, dur) * np.exp(-t * 10.5)
    ping = np.sin(2 * np.pi * 1920 * t) * np.exp(-t * 22.0) * 0.50
    write_wav(os.path.join(SFX_DIR, "shield_ricochet.wav"), zing + ping, -0.7)

    # 17. parachute_pop.wav (canopy snap + fabric billow)
    dur = 0.26
    t = t_axis(dur)
    snap = sweep_sine(210.0, 620.0, dur) * np.exp(-t * 16.0)
    billow = butter_bp(rng.normal(0.0, 1.0, len(t)), 350.0, 2200.0) * np.exp(-t * 15.0) * 0.65
    write_wav(os.path.join(SFX_DIR, "parachute_pop.wav"), snap + billow, -0.7)

    # 18. crate_collect.wav (bright 16-bit FM pickup arpeggio chime)
    buf = np.zeros(int(0.36 * SR))
    for i, note in enumerate((72, 76, 79, 84)):
        place(buf, fm_pluck(midi_hz(note), 0.16), i * 0.055, 0.72)
    write_wav(os.path.join(SFX_DIR, "crate_collect.wav"), buf, -0.7)

    # 19. aim_tick_detent.wav (crisp mechanical brass artillery gear click)
    dur = 0.042
    t = t_axis(dur)
    s = (np.sin(2.0 * np.pi * 1380.0 * t) + 0.5 * np.sin(2.0 * np.pi * 2760.0 * t)) * np.exp(-t * 90.0)
    write_wav(os.path.join(SFX_DIR, "aim_tick_detent.wav"), s, -0.7)

    # 20. shop_buy_clink.wav (16-bit golden coin + register chime)
    buf = np.zeros(int(0.28 * SR))
    place(buf, fm_pluck(midi_hz(81), 0.12), 0.0, 0.70)
    place(buf, fm_pluck(midi_hz(88), 0.18), 0.065, 0.90)
    write_wav(os.path.join(SFX_DIR, "shop_buy_clink.wav"), buf, -0.7)

    # 21. turn_chime.wav (clean tactical two-tone brass alert)
    buf = np.zeros(int(0.32 * SR))
    place(buf, fm_brass(midi_hz(74), 0.13, 1.2), 0.0, 0.65)
    place(buf, fm_brass(midi_hz(81), 0.20, 1.2), 0.095, 0.78)
    write_wav(os.path.join(SFX_DIR, "turn_chime.wav"), buf, -0.7)

    # 22. ui_tap.wav (tactile crisp micro-switch click)
    dur = 0.048
    t = t_axis(dur)
    s = sweep_sine(1100.0, 520.0, dur) * np.exp(-t * 72.0)
    write_wav(os.path.join(SFX_DIR, "ui_tap.wav"), s, -0.7)

    # 23. NEW: tank_land_thud.wav (armored suspension crunch & steel thud)
    dur = 0.30
    t = t_axis(dur)
    thud = sweep_sine(135.0, 32.0, dur) * np.exp(-t * 14.0) * 1.1
    crunch = butter_bp(rng.normal(0.0, 1.0, len(t)), 420.0, 2100.0) * np.exp(-t * 19.0) * 0.65
    clank = np.sin(2 * np.pi * 540 * t) * np.exp(-t * 28.0) * 0.35
    write_wav(os.path.join(SFX_DIR, "tank_land_thud.wav"), thud + crunch + clank, -0.7)

    # 24. NEW: tank_destroy_boom.wav (ammo cook-off pop + massive secondary tank explosion)
    dur = 1.15
    t = t_axis(dur)
    cookoff = butter_bp(rng.normal(0.0, 1.0, len(t)), 1200.0, 4800.0) * np.exp(-t * 18.0) * 0.70
    main_sub = sweep_sine(155.0, 24.0, dur) * np.exp(-np.maximum(0.0, t - 0.06) * 4.0) * (t >= 0.06) * 1.30
    main_roar = butter_lp(rng.normal(0.0, 1.0, len(t)), 620.0) * np.exp(-np.maximum(0.0, t - 0.05) * 3.4) * (t >= 0.05) * 1.05
    metal = (np.sin(2 * np.pi * 340 * t) + 0.6 * np.sin(2 * np.pi * 790 * t)) * np.exp(-t * 11.0) * 0.40
    s = snes_echo(cookoff + main_sub + main_roar + metal, loop=False, delay_sec=0.13, feedback=0.30, mix=0.24)
    write_wav(os.path.join(SFX_DIR, "tank_destroy_boom.wav"), s, -0.7)

    # 25. NEW: shield_break.wav (crystalline forcefield shatter + power-down drop)
    dur = 0.44
    t = t_axis(dur)
    drop = sweep_sine(1650.0, 180.0, dur) * np.exp(-t * 6.5) * 0.85
    shards = np.zeros_like(t)
    for k in range(6):
        f = 1900.0 + k * 470.0
        place(shards, np.sin(2 * np.pi * f * t_axis(0.14)) * np.exp(-t_axis(0.14) * 24.0), k * 0.025, 0.35)
    spark = butter_hp(rng.normal(0.0, 1.0, len(t)), 3400.0) * np.exp(-t * 12.0) * 0.50
    write_wav(os.path.join(SFX_DIR, "shield_break.wav"), drop + shards + spark, -0.7)

    # Managed Seamless Loops (-4.0 dB peak)
    # 26. tank_tread_loop.wav (phase-locked diesel engine + rhythmic steel track clink)
    dur = 0.64
    t = t_axis(dur)
    engine = np.sin(2 * np.pi * (25.0 / dur) * t) * 0.55 + np.sin(2 * np.pi * (50.0 / dur) * t) * 0.30
    clinks = np.zeros_like(t)
    for k in range(8):
        clink = butter_bp(rng.normal(0.0, 1.0, int(0.05 * SR)), 900.0, 3200.0) * np.exp(-t_axis(0.05) * 45.0)
        place(clinks, clink, k * (dur / 8.0), 0.60, wrap=True)
    write_wav(os.path.join(SFX_DIR, "tank_tread_loop.wav"), butter_lp(engine + clinks, 3400.0), -4.0)

    # 27. wind_ambience_loop.wav (seamlessly crossfaded dual-band canyon wind howl)
    dur = 1.80
    n = int(round(dur * SR))
    raw = rng.normal(0.0, 1.0, n + SR)
    w1 = butter_bp(raw, 180.0, 620.0, order=2)
    w2 = butter_bp(raw, 480.0, 1150.0, order=2) * 0.38
    combined = w1 + w2
    # Circular crossfade last 0.25s into start for guaranteed click-free seamless loop
    xf = int(0.25 * SR)
    loop_buf = combined[xf : xf + n].copy()
    fade = np.linspace(0.0, 1.0, xf)
    loop_buf[:xf] = loop_buf[:xf] * fade + combined[xf + n : xf + n + xf] * (1.0 - fade)
    t = np.arange(n, dtype=np.float64) / SR
    swell = 0.72 + 0.28 * np.sin(2.0 * np.pi * (t / dur))
    write_wav(os.path.join(SFX_DIR, "wind_ambience_loop.wav"), loop_buf * swell, -4.0)


def main() -> None:
    rng = np.random.default_rng(19910515)
    gen_music(rng)
    gen_sfx(rng)
    print("Generated 5 16-bit FM/SNES music tracks + 25 layered SFX + 2 seamless loops.")


if __name__ == "__main__":
    main()
