"""Render the Finder launch sound with only oscillators and envelopes."""
import math
from pathlib import Path
import struct
import wave

RATE = 24000
DEST = Path(__file__).resolve().parents[1] / "app/src/full/res/raw/finder_chime.wav"


def strike(t, pitch, decay):
    if t <= 0:
        return 0
    # A short pitch drop and woody attack above the low note for small TV speakers.
    phase = math.tau * (pitch * t + 1.8 * (1 - math.exp(-t / 0.027)))
    attack = 1 - math.exp(-t / 0.003)
    body = math.sin(phase) + 0.52 * math.sin(2 * phase) + 0.28 * math.sin(3 * phase)
    mallet = math.sin(5.07 * phase) + 0.35 * math.sin(8.3 * phase)
    return attack * (body * math.exp(-t / decay) + 0.4 * mallet * math.exp(-t / 0.035))


def sample(t):
    # A muted A followed by a lower D with a ringing open fifth.
    note = 0.62 * strike(t - 0.056, 110, 0.092) + strike(t - 0.35, 73.416, 0.19)
    ring = strike(t - 0.476, 220, 0.23) + 0.45 * strike(t - 0.482, 293.665, 0.2)
    fade = min(1, (1.3 - t) / 0.12)
    return round(15500 * math.tanh(note + 0.15 * ring) * fade)


if __name__ == "__main__":
    with wave.open(str(DEST), "wb") as sound:
        sound.setparams((1, 2, RATE, 0, "NONE", ""))
        sound.writeframes(b"".join(struct.pack("<h", sample(i / RATE)) for i in range(13 * RATE // 10)))
