from __future__ import annotations

import json
from pathlib import Path
from typing import Any

from .models import COLOR_MAP, REVERSE_COLOR_MAP, Frame, normalize_color


def _groups_per_frame(width: int, height: int) -> int:
    return width * ((height + 7) // 8)


def encode_frames_v2(frames: list[Frame], width: int, height: int) -> list[int]:
    """Encode frames into JT v2 channel layout: all red, then green, then blue."""
    red_data: list[int] = []
    green_data: list[int] = []
    blue_data: list[int] = []

    for frame in frames:
        for col in range(width):
            for row_group in range(0, height, 8):
                red_byte = 0
                green_byte = 0
                blue_byte = 0

                for bit in range(8):
                    row = row_group + bit
                    if row >= height:
                        break

                    color = normalize_color(frame[row][col])
                    bgr_bits = REVERSE_COLOR_MAP.get(color, "000")

                    if bgr_bits[2] == "1":
                        red_byte |= 1 << (7 - bit)
                    if bgr_bits[1] == "1":
                        green_byte |= 1 << (7 - bit)
                    if bgr_bits[0] == "1":
                        blue_byte |= 1 << (7 - bit)

                red_data.append(red_byte)
                green_data.append(green_byte)
                blue_data.append(blue_byte)

    return [*red_data, *green_data, *blue_data]


def decode_frames_v2(binary_data: list[int], width: int, height: int, frame_num: int) -> list[Frame]:
    groups = _groups_per_frame(width, height)
    expected = frame_num * groups * 3
    if len(binary_data) != expected:
        raise ValueError(f"Invalid binary data length. Expected {expected}, got {len(binary_data)}")

    red_data = binary_data[0 : frame_num * groups]
    green_data = binary_data[frame_num * groups : frame_num * groups * 2]
    blue_data = binary_data[frame_num * groups * 2 :]

    frames: list[Frame] = []
    for frame_idx in range(frame_num):
        frame: Frame = [["#000000" for _ in range(width)] for _ in range(height)]
        group_idx = 0

        for col in range(width):
            for row_group in range(0, height, 8):
                red_byte = red_data[frame_idx * groups + group_idx]
                green_byte = green_data[frame_idx * groups + group_idx]
                blue_byte = blue_data[frame_idx * groups + group_idx]

                for bit in range(8):
                    row = row_group + bit
                    if row >= height:
                        break

                    mask = 1 << (7 - bit)
                    red = 1 if (red_byte & mask) else 0
                    green = 1 if (green_byte & mask) else 0
                    blue = 1 if (blue_byte & mask) else 0
                    bgr_bits = f"{blue}{green}{red}"
                    frame[row][col] = COLOR_MAP[bgr_bits]

                group_idx += 1

        frames.append(frame)

    return frames


def build_static_payload(frame: Frame, width: int, height: int) -> list[dict[str, Any]]:
    return [
        {
            "dataType": 1,
            "data": {
                "speed": 255,
                "mode": 1,
                "pixelHeight": height,
                "stayTime": 3,
                "graffitiData": encode_frames_v2([frame], width, height),
                "pixelWidth": width,
                "graffitiType": 1,
            },
        }
    ]


def build_animation_payload(frames: list[Frame], width: int, height: int, delays: int) -> list[dict[str, Any]]:
    return [
        {
            "dataType": 0,
            "data": {
                "pixelWidth": width,
                "aniData": encode_frames_v2(frames, width, height),
                "frameNum": len(frames),
                "delays": delays,
                "aniType": 1,
                "pixelHeight": height,
            },
        }
    ]


def save_jt(path: str | Path, payload: list[dict[str, Any]]) -> None:
    output_path = Path(path)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(payload), encoding="utf-8")


def load_jt(path: str | Path) -> tuple[str, int, int, list[Frame], int]:
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    if not isinstance(data, list) or not data:
        raise ValueError("Invalid JT payload structure")

    root = data[0]
    data_type = root["dataType"]
    body = root["data"]

    width = int(body["pixelWidth"])
    height = int(body["pixelHeight"])

    if data_type == 1:
        frames = decode_frames_v2(body["graffitiData"], width, height, 1)
        return "static", width, height, frames, 250

    if data_type == 0:
        frame_num = int(body["frameNum"])
        delays = int(body.get("delays", 250))
        frames = decode_frames_v2(body["aniData"], width, height, frame_num)
        return "animation", width, height, frames, delays

    raise ValueError(f"Unsupported dataType: {data_type}")
