"""Render the original instrumental loops used by Caderno's palettes."""
from array import array
from math import exp, pi, sin, tanh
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
    "apricot": (96, 52, DORIAN, (0, 0, 5, 4), (0, 3, 5, 4, 7, 6, 5, 2), "pluck", "pulse"),
    "ocean": (76, 60, MAJOR, (0, 4, 5, 3), (4, 2, 0, 4, 7, 5, 3, 2), "flute", "tide"),
    "forest": (83, 55, DORIAN, (0, 1, 3, 0), (2, 5, 4, 2, 8, 7, 5, 2), "pluck", "walk"),
    "terracotta": (106, 53, MIXOLYDIAN, (0, 3, 6, 4), (4, 4, 7, 9, 5, 10, 7, 6), "marimba", "pulse"),
    "juniper": (72, 62, MAJOR, (0, 1, 5, 3), (4, 6, 9, 8, 11, 10, 6, 3), "keys", "tide"),
    "honey": (92, 57, MIXOLYDIAN, (0, 3, 0, 6), (7, 5, 4, 2, 1, 3, 5, 6), "marimba", "walk"),
    "midnight": (69, 52, MINOR, (0, 5, 2, 6), (9, 11, 14, 12, 15, 13, 10, 7), "glass", "drift"),
    "plum": (108, 53, MINOR, (0, 4, 3, 1), (0, 7, 2, 8, 0, 9, 5, 1), "bell", "pulse"),
    "ember": (91, 55, MINOR, (0, 3, 5, 4), (2, 6, 9, 13, 16, 14, 11, 6), "keys", "pulse"),
    "onyx": (58, 51, MINOR, (0, 1, 0, 6), (6, 4, 1, 2, 8, 2, 1, 0), "glass", "still"),
    "indigo": (75, 59, LYDIAN, (0, 2, 4, 1), (7, 11, 9, 14, 13, 10, 12, 6), "bell", "orbit"),
    "pine": (65, 52, DORIAN, (0, 3, 1, 0), (4, 2, 5, 7, 3, 4, 6, 2), "flute", "still"),
    "aubergine": (94, 56, MINOR, (0, 2, 5, 6), (7, 8, 10, 9, 5, 6, 4, 2), "marimba", "tide"),
    "deep_teal": (61, 48, MINOR, (0, 5, 3, 4), (2, 8, 7, 9, 5, 4, 1, 0), "pad", "still"),
    "wine": (85, 57, DORIAN, (0, 3, 6, 4), (5, 6, 7, 9, 8, 5, 4, 2), "pluck", "orbit"),
    "bronze": (73, 54, MIXOLYDIAN, (0, 6, 3, 0), (4, 3, 7, 6, 2, 1, 5, 4), "flute", "tide"),
}

RHYTHMS = {
    "drift": ((0.25, 1.45, 2.7), (0.0, 1.8, 3.1)),
    "walk": ((0.0, 0.75, 1.75, 3.0), (0.4, 1.3, 2.4, 3.5)),
    "still": ((0.3, 2.1), (0.0, 2.6)),
    "pulse": ((0.0, 0.5, 1.25, 2.0, 3.2), (0.0, 0.8, 1.6, 2.5, 3.4)),
    "orbit": ((0.0, 0.66, 1.33, 2.67), (0.33, 1.0, 2.0, 3.33)),
    "tide": ((0.2, 1.1, 2.3), (0.6, 1.55, 3.0)),
}


def note_for(key, scale, degree):
    octave, index = divmod(degree, 7)
    return key + 12 * octave + scale[index]


def voice(kind, phase, t):
    root = sin(phase)
    if kind == "pad":
        return 0.56 * root + 0.25 * sin(phase * 1.003 + 0.25) + 0.15 * sin(2 * phase)
    if kind == "flute":
        return 0.85 * sin(phase + 0.15 * sin(TAU * 4.1 * t)) + 0.09 * sin(2 * phase)
    if kind == "glass":
        return 0.67 * root + 0.23 * exp(-3 * t) * sin(3.01 * phase) + 0.1 * sin(2 * phase)
    if kind == "bell":
        return 0.59 * root + 0.29 * exp(-6 * t) * sin(2.32 * phase) + 0.11 * sin(4.1 * phase)
    if kind == "marimba":
        return 0.78 * root + 0.2 * exp(-11 * t) * sin(4 * phase)
    if kind == "pluck":
        return 0.68 * root + 0.20 * exp(-4 * t) * sin(2 * phase) + 0.07 * sin(3 * phase)
    return 0.72 * root + 0.16 * sin(2.002 * phase) + 0.08 * exp(-3 * t) * sin(3.001 * phase)


def play(buffer, start, duration, midi, kind, gain):
    frequency = 440 * 2 ** ((midi - 69) / 12)
    attack = 0.12 if kind in ("pad", "flute") else 0.012
    tail = 0.45 if kind in ("pad", "glass", "bell") else 0.23
    decay = 4.5 if kind in ("pluck", "marimba") else 0.85
    position = round(start * RATE)
    for sample in range(round((duration + tail) * RATE)):
        t = sample / RATE
        envelope = min(1.0, t / attack) * max(0.0, min(1.0, (duration + tail - t) / tail))
        buffer[(position + sample) % len(buffer)] += gain * envelope * exp(-decay * t) * voice(kind, TAU * frequency * t, t)


def render(piece, path):
    bpm, key, mode, chords, motif, lead, rhythm = piece
    beat = 60 / bpm
    samples = array("f", [0]) * round(16 * beat * RATE)
    phrase_index = 0
    for measure, root in enumerate(chords):
        start = measure * 4 * beat
        play(samples, start, 3.35 * beat, note_for(key, mode, root - 14), "pad", 0.08)
        for j, offset in enumerate((0, 2, 4)):
            play(samples, start + beat * (0.19 + j * 0.12), 3.15 * beat,
                 note_for(key, mode, root + offset - 7), "pad", 0.05)
        for i, offset in enumerate(RHYTHMS[rhythm][measure % 2]):
            degree = motif[phrase_index % len(motif)]
            phrase_index += 1
            length = (0.65 if rhythm in ("pulse", "walk") else 1.30) * beat
            play(samples, start + offset * beat, length, note_for(key, mode, degree), lead,
                 0.20 if i == 0 else 0.14)
        if rhythm in ("orbit", "walk", "pulse"):
            play(samples, start + beat * 2.55, beat * 0.7,
                 note_for(key, mode, root + 4 - 14), "pluck", 0.095)
    delay_a = round(beat * 0.47 * RATE)
    delay_b = round(beat * 0.81 * RATE)
    encoded = array("h", (int(17000 * tanh(2.5 * (v + samples[i - delay_a] * 0.19 + samples[i - delay_b] * 0.07)))
                          for i, v in enumerate(samples)))
    with wave.open(str(path), "wb") as output:
        output.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        output.writeframes(encoded.tobytes())


if __name__ == "__main__":
    raw = Path(__file__).resolve().parents[1] / "app/src/main/res/raw"
    for name, piece in SCORES.items():
        render(piece, raw / f"theme_{name}.wav")
