"""Prepare locally owned/licensed videos for the Azure draft import pipeline.

Install faster-whisper and FFmpeg separately. This command never uploads or
publishes media. Run with --help for the explicit rights and source arguments.
"""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import tempfile
from pathlib import Path


def timestamp(seconds: float) -> str:
    milliseconds = max(0, round(seconds * 1000))
    hours, remainder = divmod(milliseconds, 3_600_000)
    minutes, remainder = divmod(remainder, 60_000)
    secs, millis = divmod(remainder, 1000)
    return f"{hours:02}:{minutes:02}:{secs:02},{millis:03}"


def prepare(video: Path, output: Path, model, source: str, license_text: str, ffmpeg: str) -> None:
    destination = output / video.stem
    if destination.exists():
        raise FileExistsError(f"Destination exists; preserving it: {destination}")
    with tempfile.TemporaryDirectory(prefix="etv-prepare-", dir=output) as tmp:
        stage = Path(tmp) / "lesson"
        stage.mkdir()
        shutil.copy2(video, stage / ("video" + video.suffix.lower()))
        subprocess.run([ffmpeg, "-v", "error", "-ss", "0", "-i", str(video), "-frames:v", "1", "-q:v", "3", str(stage / "thumbnail.jpg")], check=True, timeout=120)
        segments, _ = model.transcribe(str(video), language="en", vad_filter=True)
        lines = []
        previous_end = 0.0
        for item in segments:
            text = " ".join(item.text.split())
            start = max(float(item.start), previous_end)
            end = float(item.end)
            if not text or end <= start:
                continue
            lines.append(f"{len(lines)+1}\n{timestamp(start)} --> {timestamp(end)}\n{text}\n")
            previous_end = end
        if not lines:
            raise ValueError("No English speech detected; no draft created")
        (stage / "subtitle.srt").write_text("\n".join(lines), encoding="utf-8")
        metadata = {"title": video.stem, "source_url": source, "license": license_text,
                    "rights_confirmed": True, "description": "Phụ đề tự động; cần kiểm tra trước khi xuất bản."}
        (stage / "metadata.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8")
        stage.rename(destination)
    print(f"Prepared {destination.name}: {len(lines)} subtitle segments")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path, help="Folder containing MP4/WebM/MOV files")
    parser.add_argument("output", type=Path, help="Folder to receive prepared lessons")
    parser.add_argument("--source", required=True, help="Source URL or rights-holder reference")
    parser.add_argument("--license", required=True, help="Actual permission or license for these videos")
    parser.add_argument("--confirm-rights", action="store_true", help="Confirm you have rights to transcribe and redistribute every input video")
    parser.add_argument("--model", default="base.en", help="faster-whisper model (default: base.en)")
    parser.add_argument("--limit", type=int, default=10)
    args = parser.parse_args()
    if not args.confirm_rights:
        parser.error("--confirm-rights is required")
    if not args.source.strip() or not args.license.strip():
        parser.error("--source and --license must not be empty")
    if not args.input.is_dir():
        parser.error("input folder does not exist")
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        try:
            from imageio_ffmpeg import get_ffmpeg_exe
            ffmpeg = get_ffmpeg_exe()
        except ImportError:
            parser.error("Install FFmpeg or imageio-ffmpeg first")
    try:
        from faster_whisper import WhisperModel
    except ImportError:
        parser.error("Install faster-whisper in your Python environment first")
    args.output.mkdir(parents=True, exist_ok=True)
    videos = sorted(p for p in args.input.iterdir() if p.is_file() and p.suffix.lower() in {".mp4", ".webm", ".mov"})[:max(1, min(args.limit, 10))]
    if not videos:
        print("No video files found.")
        return 0
    model = WhisperModel(args.model, device="cpu", compute_type="int8")
    failed = 0
    for video in videos:
        try:
            prepare(video, args.output, model, args.source, args.license, ffmpeg)
        except Exception as error:
            failed += 1
            print(f"FAILED {video.name}: {error}")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
