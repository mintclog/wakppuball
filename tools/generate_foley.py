"""Generate original wax-shell crack foley for the Android app."""

from __future__ import annotations

import math
import random
import struct
import sys
import wave
from pathlib import Path


SAMPLE_RATE = 44_100
RANDOM = random.Random(20260731)


def empty_track(seconds: float) -> list[float]:
    return [0.0] * int(SAMPLE_RATE * seconds)


def add_snap(
    track: list[float],
    start: float,
    amplitude: float,
    duration: float,
    brightness: float,
) -> None:
    first = int(start * SAMPLE_RATE)
    length = int(duration * SAMPLE_RATE)
    previous_noise = 0.0
    low_noise = 0.0
    for offset in range(length):
        index = first + offset
        if index >= len(track):
            break
        time = offset / SAMPLE_RATE
        envelope = math.exp(-time / max(0.00035, duration * 0.16))
        noise = RANDOM.uniform(-1.0, 1.0)
        high_pass = noise - previous_noise
        previous_noise = noise
        low_noise = low_noise * 0.68 + high_pass * 0.32
        first_ring = math.sin(
            2.0 * math.pi * (720.0 + brightness * 680.0) * time
        )
        second_ring = math.sin(
            2.0 * math.pi * (1_480.0 + brightness * 1_120.0) * time
        )
        track[index] += amplitude * envelope * (
            low_noise * 0.34 + first_ring * 0.42 + second_ring * 0.24
        )


def add_crumble(
    track: list[float],
    start: float,
    duration: float,
    amplitude: float,
) -> None:
    event_count = max(4, int(duration * 38))
    for event in range(event_count):
        event_time = start + (event / event_count) * duration
        event_time += RANDOM.uniform(-0.006, 0.006)
        decay = 1.0 - event / (event_count * 1.15)
        add_snap(
            track,
            max(0.0, event_time),
            amplitude * decay * RANDOM.uniform(0.28, 0.72),
            RANDOM.uniform(0.005, 0.013),
            RANDOM.random(),
        )


def add_thump(
    track: list[float],
    start: float,
    duration: float,
    amplitude: float,
) -> None:
    first = int(start * SAMPLE_RATE)
    length = int(duration * SAMPLE_RATE)
    phase = 0.0
    for offset in range(length):
        index = first + offset
        if index >= len(track):
            break
        time = offset / SAMPLE_RATE
        frequency = 430.0 - 170.0 * (time / duration)
        phase += 2.0 * math.pi * frequency / SAMPLE_RATE
        envelope = math.exp(-time * 34.0)
        upper_ring = math.sin(2.0 * math.pi * 980.0 * time) * math.exp(-time * 58.0)
        track[index] += (math.sin(phase) * 0.72 + upper_ring * 0.28) * envelope * amplitude


def add_squish(
    track: list[float],
    start: float,
    duration: float,
    amplitude: float,
) -> None:
    first = int(start * SAMPLE_RATE)
    length = int(duration * SAMPLE_RATE)
    smoothed_noise = 0.0
    for offset in range(length):
        index = first + offset
        if index >= len(track):
            break
        time = offset / SAMPLE_RATE
        noise = RANDOM.uniform(-1.0, 1.0)
        smoothed_noise = smoothed_noise * 0.91 + noise * 0.09
        envelope = math.sin(math.pi * min(1.0, time / duration)) ** 1.5
        wobble = math.sin(2.0 * math.pi * (85.0 + time * 42.0) * time)
        track[index] += amplitude * envelope * (smoothed_noise * 0.74 + wobble * 0.26)


def fade_edges(track: list[float], milliseconds: float = 2.0) -> None:
    count = min(int(SAMPLE_RATE * milliseconds / 1000.0), len(track) // 2)
    for index in range(count):
        scale = index / max(1, count - 1)
        track[index] *= scale
        track[-1 - index] *= scale


def write_wave(path: Path, track: list[float]) -> None:
    fade_edges(track)
    peak = max(max(abs(value) for value in track), 0.001)
    gain = min(0.92 / peak, 1.35)
    pcm = bytearray()
    for value in track:
        sample = int(max(-1.0, min(1.0, value * gain)) * 32_767)
        pcm.extend(struct.pack("<h", sample))

    path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(path), "wb") as output:
        output.setnchannels(1)
        output.setsampwidth(2)
        output.setframerate(SAMPLE_RATE)
        output.writeframes(pcm)


def generate_micro_crack() -> list[float]:
    track = empty_track(0.075)
    add_snap(track, 0.003, 0.92, 0.008, 0.48)
    add_snap(track, 0.018, 0.54, 0.007, 0.72)
    add_snap(track, 0.039, 0.31, 0.006, 0.36)
    return track


def generate_crackle() -> list[float]:
    track = empty_track(0.26)
    add_snap(track, 0.006, 0.82, 0.015, 0.78)
    add_crumble(track, 0.030, 0.15, 0.48)
    add_snap(track, 0.086, 0.62, 0.014, 0.52)
    add_snap(track, 0.164, 0.44, 0.010, 0.91)
    return track


def generate_break() -> list[float]:
    track = empty_track(0.22)
    for start, amplitude, brightness in (
        (0.003, 1.00, 0.34),
        (0.014, 0.82, 0.58),
        (0.030, 0.91, 0.43),
        (0.049, 0.68, 0.71),
        (0.073, 0.74, 0.29),
        (0.102, 0.53, 0.62),
        (0.137, 0.46, 0.40),
        (0.176, 0.30, 0.68),
    ):
        add_snap(track, start, amplitude, 0.009, brightness)
    add_thump(track, 0.003, 0.075, 0.26)
    return track


def main() -> None:
    output_dir = (
        Path(sys.argv[1])
        if len(sys.argv) > 1
        else Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res" / "raw"
    )
    sounds = {
        "wax_micro_crack.wav": generate_micro_crack(),
        "wax_break.wav": generate_break(),
    }
    for filename, track in sounds.items():
        path = output_dir / filename
        write_wave(path, track)
        print(f"generated {path} ({len(track) / SAMPLE_RATE:.2f}s)")


if __name__ == "__main__":
    main()
