"""Builds assets/sounds/*.wav and assets/music/*.wav for Rival Keeps.

Java's built-in sound only plays WAV, and the free packs ship OGG or MP3, so this script converts them.
It also makes the sounds no pack had (explosion, horn, arrow, alarm...) from plain maths, so those are
original work. Run it once; the game only needs the WAV files it writes.

    python build_audio.py <kenney_interface_Audio> <kenney_rpg_dir> <rpg_sound_pack_dir> <music_dir> <assets_dir>

Needs: numpy, scipy, soundfile (pip install numpy scipy soundfile). These are tools for this script only;
the game itself uses no audio library.
"""
import os
import sys

import numpy as np
import soundfile as sf
from scipy.signal import butter, lfilter, resample_poly

SFX_RATE = 22050
MUSIC_RATE = 32000
rng = np.random.default_rng(7)


def load_mono(path, rate):
    data, sr = sf.read(path, dtype="float64", always_2d=True)
    mono = data.mean(axis=1)
    if sr != rate:
        g = np.gcd(sr, rate)
        mono = resample_poly(mono, rate // g, sr // g)
    return mono


def trim(x, threshold=0.004):
    loud = np.nonzero(np.abs(x) > threshold)[0]
    return x if len(loud) == 0 else x[loud[0]:loud[-1] + 1]


def fade(x, rate, in_ms=2, out_ms=15):
    x = x.copy()
    a, b = min(int(rate * in_ms / 1000), len(x) // 2), min(int(rate * out_ms / 1000), len(x) // 2)
    if a:
        x[:a] *= np.linspace(0, 1, a)
    if b:
        x[-b:] *= np.linspace(1, 0, b)
    return x


def peak(x, level):
    m = np.max(np.abs(x))
    return x if m == 0 else x * (level / m)


def save(path, x, rate):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    sf.write(path, np.clip(x, -1, 1), rate, subtype="PCM_16")


def low(x, hz, rate=SFX_RATE):
    b, a = butter(2, hz / (rate / 2), "low")
    return lfilter(b, a, x)


def high(x, hz, rate=SFX_RATE):
    b, a = butter(2, hz / (rate / 2), "high")
    return lfilter(b, a, x)


def t(seconds):
    return np.arange(int(SFX_RATE * seconds)) / SFX_RATE


def noise(seconds):
    return rng.uniform(-1, 1, int(SFX_RATE * seconds))


# ---- sounds made from maths (original) ----

def pluck(freq, seconds=0.22):
    """A short marimba-like note. The minigame plays these in a rising scale, one per right key."""
    x = t(seconds)
    tone = np.sin(2 * np.pi * freq * x) + 0.35 * np.sin(2 * np.pi * freq * 2 * x) * np.exp(-x * 30)
    tone += 0.15 * np.sin(2 * np.pi * freq * 4 * x) * np.exp(-x * 60)
    return tone * np.exp(-x * 16)


def explosion(seconds=0.9, boom=70):
    x = t(seconds)
    rumble = low(noise(seconds), 500) * np.exp(-x * 5)
    crack = high(noise(seconds), 1500) * np.exp(-x * 35) * 0.5
    thump = np.sin(2 * np.pi * boom * x * np.exp(-x * 2.5)) * np.exp(-x * 7)
    return rumble * 1.6 + crack + thump * 1.2


def whoosh(seconds=0.22, start=2500, end=700):
    x = t(seconds)
    n = noise(seconds)
    out = np.zeros_like(n)
    # A band of noise whose centre falls: split in short blocks and filter each one a little lower.
    blocks = 8
    size = len(n) // blocks
    for i in range(blocks):
        hz = start + (end - start) * i / (blocks - 1)
        seg = n[i * size:(i + 1) * size]
        out[i * size:(i + 1) * size] = low(high(seg, hz * 0.6), hz * 1.4)
    return out * np.sin(np.pi * x / seconds) ** 2


def thud(freq=90, seconds=0.25):
    x = t(seconds)
    return np.sin(2 * np.pi * freq * x * np.exp(-x * 4)) * np.exp(-x * 14) + low(noise(seconds), 300) * np.exp(-x * 30) * 0.5


def horn(freq=146.8, seconds=1.4):
    x = t(seconds)
    wave = sum(np.sin(2 * np.pi * freq * k * x * (1 + 0.003 * np.sin(2 * np.pi * 5 * x))) / k for k in range(1, 9))
    env = np.minimum(1, x / 0.12) * np.minimum(1, (seconds - x) / 0.35)
    return low(wave, 1400) * env


def bell(freq=880, seconds=0.5):
    x = t(seconds)
    return (np.sin(2 * np.pi * freq * x) + 0.5 * np.sin(2 * np.pi * freq * 2.76 * x)) * np.exp(-x * 9)


def alarm():
    gap = np.zeros(int(SFX_RATE * 0.04))
    return np.concatenate([bell(988, 0.22), gap, bell(740, 0.22), gap, bell(988, 0.22), gap, bell(740, 0.4)])


def zap(seconds=0.35):
    x = t(seconds)
    buzz = np.sign(np.sin(2 * np.pi * (900 - 1600 * x) * x)) * 0.5
    return (high(noise(seconds), 2500) * 0.9 + buzz) * np.exp(-x * 10)


def heartbeat():
    lub = thud(70, 0.16)
    return np.concatenate([lub, np.zeros(int(SFX_RATE * 0.09)), lub * 0.7])


def poof(seconds=0.22):
    x = t(seconds)
    return low(noise(seconds), 900) * np.exp(-x * 14)


def rumble_rise(seconds=2.2):
    x = t(seconds)
    return low(noise(seconds), 400) * (x / seconds) ** 2 + 0.4 * np.sin(2 * np.pi * (50 + 40 * x) * x) * (x / seconds)


def chime(notes, step=0.07):
    total = step * len(notes) + 0.5
    out = np.zeros(int(SFX_RATE * total))
    for i, f in enumerate(notes):
        note = bell(f, 0.5)
        at = int(SFX_RATE * step * i)
        out[at:at + len(note)] += note
    return out


def volley():
    out = np.zeros(int(SFX_RATE * 0.9))
    for i in range(7):
        w = whoosh(0.2, 3000 - 150 * i, 900)
        at = int(SFX_RATE * (0.08 * i + rng.uniform(0, 0.03)))
        out[at:at + len(w)] += w
    return out


def bubbles():
    out = np.zeros(int(SFX_RATE * 0.8))
    for i in range(9):
        x = t(0.09)
        f = rng.uniform(180, 420)
        b = np.sin(2 * np.pi * (f + 900 * x) * x) * np.sin(np.pi * x / 0.09) ** 2
        at = int(SFX_RATE * rng.uniform(0, 0.68))
        out[at:at + len(b)] += b
    return out


C_MAJOR_PENTATONIC = [523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.66, 1318.5]


def synthesized():
    made = {f"key_{i + 1}": (pluck(f), 0.6) for i, f in enumerate(C_MAJOR_PENTATONIC)}
    made.update({
        "explosion": (explosion(), 0.9),
        "meteor_impact": (np.concatenate([explosion(1.8, 45), np.zeros(10)]), 1.0),
        "meteor_warning": (rumble_rise(), 0.8),
        "castle_hit": (thud(60, 0.4) + explosion(0.4) * 0.3, 0.85),
        "shot_arrow": (whoosh(), 0.45),
        "shot_heavy": (np.concatenate([whoosh(0.18, 1600, 400), thud(140, 0.12)]), 0.6),
        "shot_fire": (whoosh(0.4, 1200, 300) + poof(0.4) * 0.6, 0.55),
        "death": (poof(), 0.4),
        "build": (np.concatenate([thud(120, 0.12), thud(90, 0.2)]), 0.7),
        "horn": (horn(), 0.8),
        "horn_overtime": (np.concatenate([horn(146.8, 0.9), horn(196.0, 1.6)]), 0.9),
        "alarm": (alarm(), 0.6),
        "lightning": (zap(), 0.7),
        "heartbeat": (heartbeat(), 0.8),
        "volley": (volley(), 0.6),
        "tar": (bubbles(), 0.5),
        "streak_up": (chime([783.99, 1046.5, 1318.5]), 0.5),
        "golden_hour": (chime([659.25, 783.99, 987.77, 1318.5, 1567.98], 0.09), 0.55),
        "countdown": (bell(660, 0.25), 0.6),
        "countdown_go": (bell(1320, 0.6), 0.7),
    })
    return made


# ---- sounds converted from the CC0 packs: output name -> (pack, file, peak level) ----

CONVERTED = {
    "click": ("interface", "select_002.ogg", 0.5),
    "tab": ("interface", "switch_002.ogg", 0.5),
    "deny": ("interface", "error_004.ogg", 0.45),
    "key_wrong": ("interface", "error_006.ogg", 0.7),
    "seq_done": ("interface", "confirmation_002.ogg", 0.7),
    "seq_timeout": ("interface", "error_008.ogg", 0.7),
    "upgrade": ("interface", "confirmation_004.ogg", 0.7),
    "item_spawn": ("interface", "glass_002.ogg", 0.6),
    "challenge": ("interface", "question_003.ogg", 0.7),
    "match_found": ("interface", "confirmation_001.ogg", 0.7),
    "friend": ("interface", "pluck_001.ogg", 0.6),
    "pause": ("interface", "minimize_006.ogg", 0.6),
    "resume": ("interface", "maximize_006.ogg", 0.6),
    "tick": ("interface", "select_006.ogg", 0.5),
    "sell": ("kenney_rpg", "handleCoins2.ogg", 0.6),
    "buy": ("kenney_rpg", "handleCoins.ogg", 0.6),
    "recruit": ("kenney_rpg", "drawKnife2.ogg", 0.55),
    "repair": ("kenney_rpg", "metalPot2.ogg", 0.6),
    "coin": ("rpg_pack", "inventory/coin2.wav", 0.5),
    "chest": ("rpg_pack", "inventory/coin3.wav", 0.7),
    "hit_1": ("rpg_pack", "battle/swing.wav", 0.35),
    "hit_2": ("rpg_pack", "battle/swing2.wav", 0.35),
    "hit_3": ("rpg_pack", "battle/swing3.wav", 0.35),
    "shield": ("rpg_pack", "battle/magic1.wav", 0.6),
    "sabotage": ("rpg_pack", "inventory/wood-small.wav", 0.7),
}

# output name -> (file, loops, loudness). A looping track is cross-faded so its end runs into its start.
MUSIC = {
    "lobby": ("Loop_The_Old_Tower_Inn.wav", True, 0.10),
    "battle": ("battle_1.wav", True, 0.11),
    "overtime": ("battleThemeA.mp3", True, 0.12),
    "victory": ("victory.wav", False, 0.12),
    "defeat": ("defeat.wav", False, 0.12),
}


def loopable(x, rate, overlap_seconds=2.0):
    n = int(rate * overlap_seconds)
    ramp = np.linspace(0, 1, n)
    head = x[:n] * ramp + x[-n:] * (1 - ramp)
    return np.concatenate([head, x[n:-n]])


def main():
    interface, kenney_rpg, rpg_pack, music_dir, assets = sys.argv[1:6]
    packs = {"interface": interface, "kenney_rpg": kenney_rpg, "rpg_pack": rpg_pack}
    for name, (wave, level) in synthesized().items():
        save(os.path.join(assets, "sounds", name + ".wav"), fade(peak(wave, level), SFX_RATE), SFX_RATE)
    for name, (pack, file, level) in CONVERTED.items():
        wave = trim(peak(load_mono(os.path.join(packs[pack], file), SFX_RATE), 1.0), 0.01)[:int(SFX_RATE * 1.5)]
        save(os.path.join(assets, "sounds", name + ".wav"), fade(peak(wave, level), SFX_RATE), SFX_RATE)
    for name, (file, loops, loudness) in MUSIC.items():
        wave = trim(load_mono(os.path.join(music_dir, file), MUSIC_RATE), 0.002)
        wave = wave * (loudness / np.sqrt(np.mean(wave ** 2)))
        wave = loopable(wave, MUSIC_RATE) if loops else fade(wave, MUSIC_RATE, 5, 800)
        save(os.path.join(assets, "music", name + ".wav"), wave, MUSIC_RATE)
    print("done")


if __name__ == "__main__":
    main()
