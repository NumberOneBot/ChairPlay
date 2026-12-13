"""Makes src/main/resources/hrtf/kemar.bin, the left ear's magnitude for every direction of MIT KEMAR's compact set.

The compact set (https://sound.media.mit.edu/resources/KEMAR/compact.zip, Gardner and Martin, MIT Media Lab, 1994)
holds 128-sample stereo HRIRs at 44.1 kHz for azimuths 0 to 180 (to the right), one folder per elevation; it is
symmetric, made from the left ear: a file's left channel is the left ear at its azimuth, its right channel the left ear
at the mirrored one. So the left ear is known all round, and the right ear is its mirror (ChairPlay's HeadRenderer).

Only magnitudes are kept: ChairPlay makes minimum-phase relative filters from them. Run with the folder the zip was
unpacked into (untrusted data: python -I, this script outside it):
    python -I tools/hrtf/kemar_table.py <unpacked compact.zip> src/main/resources/hrtf/kemar.bin

kemar.bin, little-endian: "KEMR", u16 bins (65: 0 to 22050 Hz in steps of 44100/128), u16 rings; per ring, from the
lowest elevation up: i16 elevation in degrees, u16 count, then count directions at azimuths i * 360 / count (clockwise
from ahead, to the right), each bins i16 levels in hundredths of a dB.
"""
import cmath
import math
import os
import struct
import sys
import wave

TAPS = 128
BINS = TAPS // 2 + 1
FLOOR_DB = -100.0


def read_pair(path):
    with wave.open(path, "rb") as w:
        if w.getnchannels() != 2 or w.getsampwidth() != 2 or w.getframerate() != 44100:
            raise ValueError(f"{path}: not 16-bit stereo at 44.1 kHz")
        frames = w.readframes(w.getnframes())
    samples = struct.unpack("<%dh" % (len(frames) // 2), frames)
    left = list(samples[0::2])[:TAPS]
    right = list(samples[1::2])[:TAPS]
    left += [0] * (TAPS - len(left))
    right += [0] * (TAPS - len(right))
    return left, right


def levels(h):
    out = []
    for k in range(BINS):
        s = sum(x * cmath.exp(-2j * math.pi * k * n / TAPS) for n, x in enumerate(h))
        out.append(max(FLOOR_DB, 20 * math.log10(abs(s) / 32768 + 1e-12)))
    return out


def main(folder, target):
    rings = []
    for name in os.listdir(folder):
        if not name.startswith("elev"):
            continue
        elevation = int(name[4:])
        files = {}
        for f in os.listdir(os.path.join(folder, name)):
            # H<el>e<az>a.wav
            az = int(f[f.index("e") + 1:f.index("a.wav")])
            files[az] = os.path.join(folder, name, f)
        # Even steps round the circle, given in whole degrees (6.43 at -40): 0 and 180 both there, or 180 missing (50).
        n = len(files)
        count = 1 if n == 1 else 2 * (n - 1) if 180 in files else 2 * n - 1
        ring = [None] * count
        for az, path in files.items():
            left, right = read_pair(path)
            ring[round(az * count / 360) % count] = levels(left)
            ring[round((360 - az) * count / 360) % count] = levels(right)
        if any(r is None for r in ring):
            raise ValueError(f"{name}: azimuths missing")
        rings.append((elevation, ring))
    rings.sort()
    with open(target, "wb") as out:
        out.write(b"KEMR" + struct.pack("<HH", BINS, len(rings)))
        for elevation, ring in rings:
            out.write(struct.pack("<hH", elevation, len(ring)))
            for direction in ring:
                out.write(struct.pack("<%dh" % BINS, *(round(v * 100) for v in direction)))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
