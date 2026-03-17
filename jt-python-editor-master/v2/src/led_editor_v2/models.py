from __future__ import annotations

from dataclasses import dataclass, field

ColorHex = str
Frame = list[list[ColorHex]]

COLOR_MAP: dict[str, ColorHex] = {
    "000": "#000000",  # black
    "001": "#FF0000",  # red
    "010": "#00FF00",  # green
    "011": "#FFFF00",  # yellow
    "100": "#0000FF",  # blue
    "101": "#FF00FF",  # magenta
    "110": "#00FFFF",  # cyan
    "111": "#FFFFFF",  # white
}

REVERSE_COLOR_MAP: dict[ColorHex, str] = {v: k for k, v in COLOR_MAP.items()}


@dataclass
class ProjectState:
    width: int = 64
    height: int = 16
    mode: str = "static"
    delays: int = 250
    current_frame_index: int = 0
    frames: list[Frame] = field(default_factory=list)

    def __post_init__(self) -> None:
        if not self.frames:
            self.frames = [empty_frame(self.height, self.width, "#000000")]


def empty_frame(height: int, width: int, color: ColorHex = "#000000") -> Frame:
    return [[color for _ in range(width)] for _ in range(height)]


def normalize_color(color: str) -> str:
    return color.upper()
