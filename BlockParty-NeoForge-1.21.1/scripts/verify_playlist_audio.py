#!/usr/bin/env python3
"""Incremental, content-addressed verification and normalization for BlockParty playlist audio."""

import argparse
import hashlib
import json
import math
import pathlib
import re
import shutil
import subprocess
import sys


def run(command, **kwargs):
    return subprocess.run(command, check=True, text=True, **kwargs)


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def probe(path, entry):
    result = run([
        "ffprobe", "-v", "error", "-show_entries", entry,
        "-of", "csv=p=0", str(path)
    ], capture_output=True)
    return result.stdout.strip()


def verify_audio(source, normalized, track_id):
    run([
        "ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(source),
        "-map", "0:a:0", "-vn", "-map_metadata", "-1",
        "-af", "loudnorm=I=-14:TP=-1.0:LRA=11", "-ac", "2", "-ar", "44100",
        "-c:a", "libvorbis", "-q:a", "0", str(normalized)
    ])
    if not normalized.is_file() or normalized.stat().st_size == 0:
        raise SystemExit(f"Normalization produced an empty file for {track_id}.ogg")

    codec = probe(normalized, "stream=codec_name,sample_rate,channels").replace("\n", ",")
    if codec != "vorbis,44100,2":
        raise SystemExit(f"Unexpected normalized audio format for {track_id}.ogg: {codec}")

    decode = run([
        "ffmpeg", "-hide_banner", "-nostats", "-v", "info", "-i", str(normalized),
        "-af", "volumedetect", "-f", "null", "-"
    ], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    volume_lines = re.findall(r"mean_volume:\s*(-?[\d.]+)\s*dB", decode.stderr)
    if not volume_lines or volume_lines[-1] == "-inf":
        raise SystemExit(f"No decodable audio signal found in {track_id}.ogg")

    duration_text = probe(normalized, "format=duration")
    try:
        duration = float(duration_text)
    except ValueError:
        raise SystemExit(f"Could not read audio duration for {track_id}.ogg: {duration_text!r}")
    if not math.isfinite(duration) or not (0 < duration < 3600):
        raise SystemExit(f"Invalid audio duration for {track_id}.ogg: {duration_text}")

    return codec, f"{duration:.3f}", volume_lines[-1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--main-playlist", required=True, type=pathlib.Path)
    parser.add_argument("--xmas-playlist", required=True, type=pathlib.Path)
    parser.add_argument("--sound-events", required=True, type=pathlib.Path)
    parser.add_argument("--music-dir", required=True, type=pathlib.Path)
    parser.add_argument("--output-dir", required=True, type=pathlib.Path)
    parser.add_argument("--cache-dir", required=True, type=pathlib.Path)
    parser.add_argument("--profile", required=True)
    parser.add_argument("--skip-verification", action="store_true")
    args = parser.parse_args()

    events = json.loads(args.sound_events.read_text(encoding="utf-8"))
    playlists = [
        (args.main_playlist, json.loads(args.main_playlist.read_text(encoding="utf-8")), True),
        (args.xmas_playlist, json.loads(args.xmas_playlist.read_text(encoding="utf-8")), False),
    ]

    seen = set()
    tracks = []
    for playlist_path, playlist, is_main in playlists:
        entries = playlist.get("tracks")
        if not isinstance(entries, list) or not entries:
            raise SystemExit(f"{playlist_path.name} must contain a non-empty tracks array")
        if len(entries) > 36:
            raise SystemExit(f"{playlist_path.name} has {len(entries)} tracks; the voting menu supports 36")

        for entry in entries:
            if not isinstance(entry, dict):
                raise SystemExit("Every playlist track must be a JSON object")
            track_id = entry.get("id", "")
            if not isinstance(track_id, str) or not re.fullmatch(r"[a-z0-9_]{1,48}", track_id):
                raise SystemExit(f"Invalid track id: {track_id!r}")
            if track_id in seen:
                raise SystemExit(f"Duplicate track id across playlists: {track_id}")
            seen.add(track_id)

            for field in ("name", "artist"):
                if not isinstance(entry.get(field), str) or not entry[field].strip():
                    raise SystemExit(f"Track {track_id} needs a non-empty {field}")
            if is_main:
                bpm = entry.get("bpm")
                if isinstance(bpm, bool) or not isinstance(bpm, (int, float)) or not math.isfinite(bpm) or not 60 <= bpm <= 220:
                    raise SystemExit(f"Main-arena track {track_id} needs BPM between 60 and 220; got {bpm!r}")
                offset = entry.get("beatOffsetMs")
                if not isinstance(offset, int) or offset < 0 or offset > 5000:
                    raise SystemExit(f"Main-arena track {track_id} needs beatOffsetMs between 0 and 5000; got {offset!r}")

            source = args.music_dir / f"{track_id}.ogg"
            if not source.is_file() or source.stat().st_size == 0:
                raise SystemExit(f"Missing or empty playlist audio file: {source}")
            event_name = f"music_{track_id}"
            event = events.get(event_name)
            names = [sound.get("name") for sound in event.get("sounds", []) if isinstance(sound, dict)] if event else []
            if f"blockparty:music/{track_id}" not in names:
                raise SystemExit(f"{event_name} must map to blockparty:music/{track_id}")
            tracks.append((track_id, source))

    for slot in range(1, 9):
        track_id = f"custom_{slot}"
        event = events.get(f"music_{track_id}")
        names = [sound.get("name") for sound in event.get("sounds", []) if isinstance(sound, dict)] if event else []
        if f"blockparty:music/{track_id}" not in names:
            raise SystemExit(f"Custom slot {track_id} is not correctly pre-wired")

    if args.output_dir.exists():
        shutil.rmtree(args.output_dir)
    args.output_dir.mkdir(parents=True, exist_ok=True)
    args.cache_dir.mkdir(parents=True, exist_ok=True)

    duration_path = args.output_dir / "assets/blockparty/music_durations.properties"
    duration_path.parent.mkdir(parents=True, exist_ok=True)
    duration_lines = ["# Measured from final normalized OGG files by FFprobe."]

    for track_id, source in tracks:
        source_hash = sha256(source)
        cache_key = hashlib.sha256(f"{source_hash}|{args.profile}".encode("utf-8")).hexdigest()
        cached_audio = args.cache_dir / f"{track_id}-{cache_key}.ogg"
        cached_meta = args.cache_dir / f"{track_id}-{cache_key}.txt"
        # Migrate the previous workflow's source-hash cache entries without reprocessing audio.
        legacy_audio = args.cache_dir / f"{track_id}-{source_hash}.ogg"
        legacy_meta = args.cache_dir / f"{track_id}-{source_hash}.txt"
        if not cached_audio.is_file() and legacy_audio.is_file() and legacy_meta.is_file():
            shutil.copy2(legacy_audio, cached_audio)
            shutil.copy2(legacy_meta, cached_meta)

        if cached_audio.is_file() and cached_audio.stat().st_size > 0 and cached_meta.is_file():
            parts = cached_meta.read_text(encoding="utf-8").strip().split("|")
            if len(parts) != 3:
                raise SystemExit(f"Invalid cached verification metadata for {track_id}.ogg")
            codec, duration, mean_volume = parts
            print(f"Audio cache hit: {track_id}.ogg ({source_hash[:12]})", flush=True)
        else:
            if args.skip_verification:
                raise SystemExit(
                    f"Verified audio cache miss for {track_id}.ogg during a Java-only build. "
                    "Run the workflow with audio verification enabled."
                )
            if shutil.which("ffmpeg") is None:
                raise SystemExit("ffmpeg is required when new or modified playlist audio must be verified.")
            temporary = args.output_dir / f"{track_id}.normalized.ogg"
            codec, duration, mean_volume = verify_audio(source, temporary, track_id)
            shutil.copy2(temporary, cached_audio)
            cached_meta.write_text(f"{codec}|{duration}|{mean_volume}\n", encoding="utf-8")
            print(
                f"Verified and cached {track_id}.ogg: {codec}, {duration}s, mean volume {mean_volume}dB",
                flush=True
            )
            temporary.unlink(missing_ok=True)

        if codec != "vorbis,44100,2":
            raise SystemExit(f"Invalid cached audio metadata for {track_id}.ogg: {codec}")
        if not (0 < float(duration) < 3600):
            raise SystemExit(f"Invalid cached audio duration for {track_id}.ogg: {duration}")

        destination = args.output_dir / f"assets/blockparty/sounds/music/{track_id}.ogg"
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(cached_audio, destination)
        duration_lines.append(f"{track_id}={duration}")

    # Keep every bundled music asset in the JAR, including inactive tracks and custom_1..custom_8.
    active_ids = {track_id for track_id, _ in tracks}
    for source in sorted(args.music_dir.glob("*.ogg")):
        if source.stem in active_ids:
            continue
        destination = args.output_dir / f"assets/blockparty/sounds/music/{source.name}"
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(source, destination)

    duration_path.write_text("\n".join(duration_lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
