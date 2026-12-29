"""Writes BloodyCocoon's own sounds: python make.py. Needs nothing but Python.

Every sound is made here from plain waves: short, soft and round, in the spirit of handheld menus. None is a recording.
"""
import math
import os
import struct
import wave

RATE = 48000  # What Android mixes at, so that it plays without being converted.


def note(name):
    """The pitch of a name such as A5 or F#6."""
    step = {"C": -9, "D": -7, "E": -5, "F": -4, "G": -2, "A": 0, "B": 2}[name[0]] + name.count("#")
    return 440 * 2 ** ((step + 12 * (int(name[-1]) - 4)) / 12)


def tone(at, pitch, long, loud, fall=5.0, bend=0.0, bright=0.25, rise=0.002):
    """One struck note: a sine with a little of its octaves, fading out. bend is how far it slides, in octaves."""
    out = [0.0] * int((at + long) * RATE)
    turn = 0.0
    for i in range(int(long * RATE)):
        t = i / RATE
        turn += 2 * math.pi * pitch * 2 ** (bend * t / long) / RATE
        fade = math.exp(-fall * t / long) * min(1.0, t / rise) * min(1.0, (long - t) / 0.004)
        body = math.sin(turn) + bright * math.sin(2 * turn) * math.exp(-9 * t / long) + bright * 0.5 * math.sin(4 * turn) * math.exp(-22 * t / long)
        out[int(at * RATE) + i] = loud * fade * body
    return out


def mix(*parts):
    out = [0.0] * max(len(p) for p in parts)
    for p in parts:
        for i, x in enumerate(p):
            out[i] += x
    return out


SOUNDS = {
    # The one heard most, so the shortest and quietest.
    "move": mix(tone(0, note("E6"), 0.055, 0.30, 6), tone(0, note("B6"), 0.030, 0.10, 7)),
    # Nowhere further to go.
    "stop": tone(0, note("D4"), 0.085, 0.34, 5, bend=-0.35, bright=0.4),
    "page": mix(tone(0, note("B5"), 0.06, 0.22, 5), tone(0.035, note("E6"), 0.08, 0.24, 5)),
    "tab": mix(tone(0, note("G5"), 0.07, 0.26, 5), tone(0.03, note("D6"), 0.10, 0.24, 5)),
    "ok": mix(tone(0, note("A5"), 0.07, 0.28, 4), tone(0.05, note("E6"), 0.16, 0.30, 5)),
    "open": mix(tone(0, note("E5"), 0.06, 0.22, 4), tone(0.035, note("A5"), 0.07, 0.24, 4), tone(0.07, note("C#6"), 0.15, 0.26, 5)),
    # Picking something up, and putting it down again.
    "lift": mix(tone(0, note("E5"), 0.09, 0.30, 4, bend=0.45), tone(0.05, note("E6"), 0.07, 0.16, 6)),
    "drop": mix(tone(0, note("A5"), 0.07, 0.28, 5, bend=-0.4), tone(0.05, note("E4"), 0.10, 0.34, 6, bright=0.4)),
    "back": mix(tone(0, note("C#6"), 0.06, 0.24, 4), tone(0.045, note("F#5"), 0.13, 0.27, 5)),
    # A game is starting.
    "start": mix(tone(0, note("A5"), 0.10, 0.24, 4), tone(0.07, note("C#6"), 0.10, 0.24, 4), tone(0.14, note("E6"), 0.12, 0.26, 4),
                 tone(0.21, note("A6"), 0.42, 0.30, 5.5), tone(0.21, note("E6"), 0.38, 0.14, 5)),
}

if __name__ == "__main__":
    to = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets")
    for name, wave_ in SOUNDS.items():
        with wave.open(os.path.join(to, name + ".wav"), "wb") as f:
            f.setnchannels(1)
            f.setsampwidth(2)
            f.setframerate(RATE)
            f.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x)) * 32000)) for x in wave_))
