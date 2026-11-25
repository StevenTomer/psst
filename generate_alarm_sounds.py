"""Regenerate the original bundled alarm tones using only the Python standard library."""

import math
from pathlib import Path
import struct
import wave

RATE = 22050
RAW = Path(__file__).resolve().parent / "app/src/main/res/raw"


def write_tone(name, length, notes, partials):
    samples = [0.0] * round(length * RATE)
    for start, hz, duration, level in notes:
        for i in range(round(duration * RATE)):
            t = i / RATE
            attack = min(1.0, t / 0.015)
            release = min(1.0, (duration - t) / 0.055)
            signal = sum(gain * math.exp(-decay * t) * math.sin(math.tau * hz * ratio * t)
                         for ratio, gain, decay in partials)
            samples[round(start * RATE) + i] += level * attack * release * signal
    peak = max(abs(s) for s in samples)
    pcm = struct.pack(f"<{len(samples)}h", *(round(s * 25000 / peak) for s in samples))
    with wave.open(str(RAW / f"psst_{name}.wav"), "wb") as file:
        file.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        file.writeframes(pcm)


if __name__ == "__main__":
    write_tone("sunrise", 2.6, [(i * .33, hz, .85, 1) for i, hz in enumerate((392, 493.88, 587.33, 783.99))],
               [(1, 1, 2.2), (2, .23, 4), (3, .08, 6)])
    write_tone("bell", 2.6, [(0, 587.33, 1.5, 1), (.65, 659.25, 1.5, .88)],
               [(1, 1, 2.3), (2.01, .42, 4.8), (2.76, .23, 5.4), (4.08, .12, 7)])
    write_tone("marimba", 2.2, [(i * .25, hz, .42, 1) for i, hz in enumerate((392, 523.25, 659.25, 523.25, 783.99))],
               [(1, 1, 5.6), (3.99, .30, 16), (9.02, .09, 22)])
    write_tone("digital", 2.2, [(start, hz, .18, 1) for start, hz in ((0, 784), (.22, 784), (.44, 988), (1.1, 784), (1.32, 784), (1.54, 988))],
               [(1, 1, .15), (3, .19, .5), (5, .06, .8)])
