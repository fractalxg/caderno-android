"""Render the original instrumental loops used by Caderno's palettes."""
from math import pi
import numpy as np
from scipy.signal import butter, sosfilt
from pathlib import Path
import wave

RATE = 16000
TAU = 2 * pi
MAJOR = (0, 2, 4, 5, 7, 9, 11)
MINOR = (0, 2, 3, 5, 7, 8, 10)
DORIAN = (0, 2, 3, 5, 7, 9, 10)
LYDIAN = (0, 2, 4, 6, 7, 9, 11)
MIXOLYDIAN = (0, 2, 4, 5, 7, 9, 10)
# Each piece specifies tempo, key, mode, harmony, melody and instrument independently.
SCORES = {
    "lavender": (70, 57, LYDIAN, (0, 4, 1, 3), (7, 9, 11, 10, 8, 6, 5, 3), "pad", "drift"),
    "cobalt": (88, 55, MAJOR, (0, 3, 4, 0), (4, 7, 8, 11, 12, 9, 7, 4), "keys", "walk"),
    "peony": (82, 58, DORIAN, (0, 2, 5, 3), (7, 12, 10, 11, 14, 13, 11, 8), "glass", "drift"),
    "graphite": (60, 57, MINOR, (0, 6, 0, 4), (4, 6, 2, 7, 5, 3, 1, 0), "bell", "still"),
    "apricot": (96, 52, DORIAN, (0, 0, 5, 4), (0, 3, 5, 4, 7, 6, 5, 2), "guitar", "pulse"),
    "ocean": (76, 60, MAJOR, (0, 4, 5, 3), (4, 2, 0, 4, 7, 5, 3, 2), "flute", "tide"),
    "forest": (83, 55, DORIAN, (0, 1, 3, 0), (2, 5, 4, 2, 8, 7, 5, 2), "pluck", "walk"),
    "terracotta": (106, 53, MIXOLYDIAN, (0, 3, 6, 4), (4, 4, 7, 9, 5, 10, 7, 6), "marimba", "pulse"),
    "juniper": (72, 62, MAJOR, (0, 1, 5, 3), (4, 6, 9, 8, 11, 10, 6, 3), "keys", "tide"),
    "honey": (92, 57, MIXOLYDIAN, (0, 3, 0, 6), (7, 5, 4, 2, 1, 3, 5, 6), "marimba", "walk"),
    "midnight": (69, 52, MINOR, (0, 5, 2, 6), (9, 11, 14, 12, 15, 13, 10, 7), "glass", "drift"),
    "plum": (108, 53, MINOR, (0, 4, 3, 1), (0, 7, 2, 8, 0, 9, 5, 1), "bell", "pulse"),
    "ember": (91, 55, MINOR, (0, 3, 5, 4), (2, 6, 9, 13, 16, 14, 11, 6), "synth", "pulse"),
    "onyx": (58, 51, MINOR, (0, 1, 0, 6), (6, 4, 1, 2, 8, 2, 1, 0), "glass", "still"),
    "indigo": (75, 59, LYDIAN, (0, 2, 4, 1), (7, 11, 9, 14, 13, 10, 12, 6), "bell", "orbit"),
    "pine": (65, 52, DORIAN, (0, 3, 1, 0), (4, 2, 5, 7, 3, 4, 6, 2), "flute", "still"),
    "aubergine": (94, 56, MINOR, (0, 2, 5, 6), (7, 8, 10, 9, 5, 6, 4, 2), "marimba", "tide"),
    "deep_teal": (61, 48, MINOR, (0, 5, 3, 4), (2, 8, 7, 9, 5, 4, 1, 0), "pad", "still"),
    "wine": (85, 57, DORIAN, (0, 3, 6, 4), (5, 6, 7, 9, 8, 5, 4, 2), "pluck", "orbit"),
    "bronze": (73, 54, MIXOLYDIAN, (0, 6, 3, 0), (4, 3, 7, 6, 2, 1, 5, 4), "synth", "tide"),
}

RHYTHMS = {
    "drift": ((0.25, 1.45, 2.7), (0.0, 1.8, 3.1)),
    "walk": ((0.0, 0.75, 1.75, 3.0), (0.4, 1.3, 2.4, 3.5)),
    "still": ((0.3, 2.1), (0.0, 2.6)),
    "pulse": ((0.0, 0.5, 1.25, 2.0, 3.2), (0.0, 0.8, 1.6, 2.5, 3.4)),
    "orbit": ((0.0, 0.66, 1.33, 2.67), (0.33, 1.0, 2.0, 3.33)),
    "tide": ((0.2, 1.1, 2.3), (0.6, 1.55, 3.0)),
}


# Arrangement and soundscape are assigned independently of the harmonic score.
PRODUCTION = {
    "lavender": ("ambient", "nebula"), "cobalt": ("indie", "wind"),
    "peony": ("downtempo", "aurora"), "graphite": ("minimal", "radio"),
    "apricot": ("rock", "mars"), "ocean": ("chill", "surf"),
    "forest": ("acoustic", "bubbles"), "terracotta": ("tropical", "reef"),
    "juniper": ("lofi", "shallows"), "honey": ("acoustic", "surf"),
    "midnight": ("ambient", "nebula"), "plum": ("electro", "pulsar"),
    "ember": ("synthwave", "flare"), "onyx": ("minimal", "eclipse"),
    "indigo": ("downtempo", "rings"), "pine": ("ambient", "kelp"),
    "aubergine": ("lofi", "bubbles"), "deep_teal": ("ambient", "abyss"),
    "wine": ("tropical", "reef"), "bronze": ("electro", "night_coast"),
}
BARS = 20


def note_for(key, scale, degree):
    octave, index = divmod(degree, 7)
    return key + 12 * octave + scale[index]


def clock(seconds):
    return np.arange(round(seconds * RATE), dtype=np.float32) / RATE


def add(buffer, start, signal, gain=1.0):
    start = round(start * RATE) % len(buffer)
    head = min(len(signal), len(buffer) - start)
    buffer[start:start + head] += gain * signal[:head]
    if head < len(signal):
        buffer[:len(signal) - head] += gain * signal[head:]


def voice(kind, phase, t):
    root = np.sin(phase)
    if kind == "pad":
        return 0.52 * root + 0.26 * np.sin(phase * 1.003 + 0.25) + 0.12 * np.sin(2 * phase)
    if kind == "flute":
        return 0.82 * np.sin(phase + 0.15 * np.sin(TAU * 4.1 * t)) + 0.09 * np.sin(2 * phase)
    if kind == "glass":
        return 0.66 * root + 0.22 * np.exp(-3 * t) * np.sin(3.01 * phase) + 0.10 * np.sin(2 * phase)
    if kind == "bell":
        return 0.59 * root + 0.29 * np.exp(-6 * t) * np.sin(2.32 * phase) + 0.11 * np.sin(4.1 * phase)
    if kind == "marimba":
        return 0.78 * root + 0.20 * np.exp(-11 * t) * np.sin(4 * phase)
    if kind == "pluck":
        return 0.68 * root + 0.20 * np.exp(-4 * t) * np.sin(2 * phase) + 0.07 * np.sin(3 * phase)
    if kind == "synth":
        saw = sum(np.sin(phase * i) / i ** 1.34 for i in range(1, 6))
        return 0.54 * saw + 0.18 * np.sin(phase * 1.004) + 0.12 * np.sin(phase / 2)
    if kind == "guitar":
        body = sum(np.exp(-i * 0.52 * t) * np.sin(phase * i) / i ** 0.79 for i in range(1, 8))
        return np.tanh(body * 2.4) * (0.66 + 0.13 * np.sin(TAU * 4.2 * t))
    if kind == "bass":
        return 0.76 * root + 0.18 * np.sin(2 * phase) + 0.07 * np.sin(3 * phase)
    return 0.70 * root + 0.18 * np.sin(2.002 * phase) + 0.08 * np.exp(-3 * t) * np.sin(3.001 * phase)


def play(buffer, start, duration, midi, kind, gain):
    attack = 0.15 if kind in ("pad", "flute") else 0.012
    tail = 0.52 if kind in ("pad", "glass", "bell") else 0.21
    t = clock(duration + tail)
    frequency = 440 * 2 ** ((midi - 69) / 12)
    envelope = np.minimum(1, t / attack) * np.clip((duration + tail - t) / tail, 0, 1)
    decay = 3.6 if kind in ("pluck", "marimba", "guitar") else 0.65
    add(buffer, start, envelope * np.exp(-decay * t) * voice(kind, TAU * frequency * t, t), gain)


def drum_samples(rng, style):
    live = style in ("rock", "indie", "acoustic")
    t = clock(0.35)
    kick = np.sin(TAU * (46 * t + 4.8 * (1 - np.exp(-31 * t)))) * np.exp(-13 * t)
    snare_noise = rng.standard_normal(len(t))
    body = np.sin(TAU * (153 * t + 0.33 * (1 - np.exp(-29 * t))))
    snare = (0.43 * snare_noise + 0.40 * body) * np.exp((-17 if live else -21) * t)
    if style == "synthwave":
        snare += 0.18 * np.roll(snare, round(0.055 * RATE)) * (t > 0.055)
    t = clock(0.13)
    noise = rng.standard_normal(len(t))
    hat = np.diff(noise, prepend=0) * np.exp((-45 if live else -61) * t) * 0.36
    perc = np.sin(TAU * (320 * t + 0.78 * (1 - np.exp(-40 * t)))) * np.exp(-36 * t)
    return kick, snare, hat, perc


def soundscape(buffer, kind, rng):
    length = len(buffer) / RATE
    t = clock(length)
    noise = rng.standard_normal(len(t))
    waves = 0.54 + 0.26 * np.sin(TAU * 7 * t / length) + 0.15 * np.sin(TAU * 11 * t / length + 0.9)
    cutoff = {"mars": 310, "wind": 460, "surf": 710, "night_coast": 500, "reef": 330,
              "abyss": 84, "kelp": 180, "shallows": 420}.get(kind, 180)
    air = sosfilt(butter(2, cutoff, fs=RATE, output="sos"), np.tile(noise, 2))[len(t):]
    gain = 0.076 if kind in ("mars", "surf", "night_coast") else 0.041
    buffer += gain * air * waves
    if kind in ("reef", "bubbles", "shallows", "kelp"):
        for _ in range({"reef": 82, "bubbles": 60, "shallows": 40, "kelp": 27}[kind]):
            start = rng.uniform(0, length)
            q = clock(rng.uniform(0.06, 0.25))
            f = rng.uniform(270, 1400)
            chirp = np.sin(TAU * (f * q + f * 0.85 * q * q))
            add(buffer, start, chirp * np.minimum(1, q / 0.007) * np.exp(-23 * q), rng.uniform(0.015, 0.055))
    if kind == "reef":
        # Contoured whistles and short broadband clicks, synthesized from underwater acoustic references.
        for moment in (0.08, 0.34, 0.62, 0.86):
            for offset, speed in ((0, 1.0), (0.43, 1.18), (0.81, 0.92)):
                q = clock(0.40 / speed)
                phase = TAU * (2100 * q + 72 * (1 - np.cos(TAU * 2.25 * q)) + 510 * q * q)
                whistle = np.sin(phase) * np.sin(pi * q / (0.40 / speed)) ** 2
                add(buffer, moment * length + offset, whistle, 0.065 - offset * 0.035)
            for click in range(7):
                q = clock(0.012)
                add(buffer, moment * length + 1.1 + click * 0.047,
                    rng.standard_normal(len(q)) * np.exp(-550 * q), 0.024)
    if kind in ("radio", "pulsar", "eclipse", "flare", "nebula", "aurora", "rings", "abyss"):
        for position in (0.04, 0.29, 0.58, 0.82):
            q = clock(1.95)
            base = rng.choice((42.0, 56.0, 70.0)) if kind == "abyss" else rng.uniform(94, 260)
            motion = np.sin(TAU * (base * q + 18 * q * q + 1.7 * np.sin(q * 3)))
            if kind == "pulsar":
                motion *= 0.5 + 0.5 * np.sin(TAU * 7 * q)
            add(buffer, length * position, motion * np.sin(pi * q / 1.95) ** 2, 0.039)


def render(name, piece, path):
    bpm, key, mode, chords, motif, lead, rhythm = piece
    style, environment = PRODUCTION[name]
    rng = np.random.default_rng(491 + list(SCORES).index(name) * 17)
    beat = 60 / bpm
    samples = np.zeros(round(BARS * 4 * beat * RATE), dtype=np.float32)
    ambience = np.zeros_like(samples)
    soundscape(ambience, environment, rng)
    kick, snare, hat, percussion = drum_samples(rng, style)
    phrase_index = 0
    for measure in range(BARS):
        section, bar = divmod(measure, 4)
        start = measure * 4 * beat
        progression = chords if section in (0, 1, 4) else (chords[2], chords[3], chords[0], chords[1])
        root = progression[bar]
        if measure == BARS - 1:
            root = chords[0]
        busy = section in (1, 3, 4)
        drive = style not in ("ambient", "minimal") and busy
        backing = "synth" if style == "synthwave" and busy else "pad"
        for j, offset in enumerate((0, 2, 4, 6 if section == 3 else 7)):
            play(samples, start + beat * j * 0.07, 3.7 * beat,
                 note_for(key, mode, root + offset - 7), backing, 0.039 if j == 3 else 0.048)
        hits = (0, 0.5, 1, 1.75, 2, 2.5, 3, 3.5) if drive and style in ("rock", "synthwave", "electro") else (0, 2.5)
        for i, hit in enumerate(hits):
            bass_note = note_for(key, mode, root + (4 if i % 4 == 3 else 0) - 14)
            play(samples, start + hit * beat, beat * (0.38 if len(hits) > 2 else 1.12),
                 bass_note, "bass", 0.15 if i == 0 else 0.092)
        if drive and style == "rock":
            for hit in (0, 0.75, 1.5, 2, 2.75, 3.25):
                for shift, chromatic in enumerate((0, 7, 12)):
                    play(samples, start + beat * hit + shift * 0.009, beat * 0.62,
                         note_for(key, mode, root - 7) + chromatic, "guitar", 0.090 / (shift * 0.25 + 1))
        elif drive and style in ("synthwave", "electro", "downtempo"):
            for step in range(8):
                arp = (0, 4, 7, 9, 7, 4, 2, 4)[(step + section) % 8]
                play(samples, start + beat * (step / 2), beat * 0.28,
                     note_for(key, mode, root + arp), "glass" if style == "downtempo" else "synth", 0.069)
        elif drive and style in ("tropical", "chill", "lofi"):
            for hit in (0.62, 1.58, 2.62, 3.38):
                play(samples, start + beat * hit, beat * 0.45, note_for(key, mode, root + 2),
                     "marimba" if style == "tropical" else "keys", 0.090)
        rhythm_steps = RHYTHMS[rhythm][bar % 2]
        if section == 0 and bar < 2:
            rhythm_steps = rhythm_steps[:2]
        if section == 2:
            rhythm_steps = rhythm_steps[::2]
        for i, hit in enumerate(rhythm_steps):
            degree = motif[(phrase_index + (2 if section == 3 else 0)) % len(motif)]
            if section == 3 and i % 2 == 0:
                degree += 2
            phrase_index += 1
            if measure == BARS - 1 and i == len(rhythm_steps) - 1:
                degree = 7
            duration = beat * (1.35 if section == 2 else 0.7 if rhythm in ("pulse", "walk") else 1.1)
            midi = note_for(key, mode, degree - (7 if section == 2 else 0))
            play(samples, start + beat * hit, duration, midi, lead, 0.22 if i == 0 else 0.15)
            if section == 4 and i in (0, 2):
                play(samples, start + beat * (hit + 0.08), duration, midi + 12,
                     "glass" if style in ("ambient", "electro", "synthwave") else "flute", 0.041)
        if drive:
            kicks = (0, 1, 2, 3) if style in ("synthwave", "electro") else (0, 1.66, 2.50)
            for hit in kicks:
                add(samples, start + hit * beat, kick, 0.20 if style == "rock" else 0.17)
            for hit in (1, 3):
                add(samples, start + hit * beat, snare, 0.14 if style in ("rock", "synthwave") else 0.09)
            for i in range(8):
                hit = i / 2 + (0.045 if style in ("lofi", "tropical") and i % 2 else 0)
                add(samples, start + hit * beat, hat, 0.068 if i % 2 else 0.045)
            if style == "tropical":
                for hit in (0.75, 1.5, 2.75, 3.5):
                    add(samples, start + beat * hit, percussion, 0.11)
        if bar == 3 and section in (1, 3):
            for hit in (3.30, 3.55, 3.80):
                add(samples, start + beat * hit, percussion if style == "tropical" else snare, 0.062)
    delay_a = round(beat * 0.42 * RATE)
    delay_b = round(beat * 0.76 * RATE)
    mixed = samples + 0.17 * np.roll(samples, delay_a) + 0.08 * np.roll(samples, delay_b) + ambience
    encoded = (22000 * np.tanh(mixed * 1.8)).astype("<i2")
    with wave.open(str(path), "wb") as output:
        output.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        output.writeframes(encoded.tobytes())


if __name__ == "__main__":
    raw = Path(__file__).resolve().parents[1] / "app/src/main/res/raw"
    for name, piece in SCORES.items():
        render(name, piece, raw / f"theme_{name}.wav")
