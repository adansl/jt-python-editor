import json

import pytest

from led_editor_v2.jt_codec import (
    build_animation_payload,
    build_static_payload,
    decode_frames_v2,
    encode_frames_v2,
    load_jt,
    save_jt,
)
from led_editor_v2.models import empty_frame


def test_static_payload_has_expected_shape() -> None:
    frame = empty_frame(16, 64, "#000000")
    payload = build_static_payload(frame, 64, 16)

    assert payload[0]["dataType"] == 1
    data = payload[0]["data"]
    assert data["pixelWidth"] == 64
    assert data["pixelHeight"] == 16
    assert len(data["graffitiData"]) == 64 * 2 * 3


def test_encode_single_red_pixel_position() -> None:
    frame = empty_frame(16, 64, "#000000")
    frame[0][0] = "#FF0000"

    encoded = encode_frames_v2([frame], 64, 16)

    assert encoded[0] == 128
    assert sum(encoded) == 128


def test_animation_round_trip_two_frames() -> None:
    frame_a = empty_frame(16, 64, "#000000")
    frame_b = empty_frame(16, 64, "#000000")
    frame_a[0][0] = "#FFFFFF"
    frame_b[8][63] = "#0000FF"

    encoded = encode_frames_v2([frame_a, frame_b], 64, 16)
    decoded = decode_frames_v2(encoded, 64, 16, 2)

    assert decoded[0][0][0] == "#FFFFFF"
    assert decoded[1][8][63] == "#0000FF"

    payload = build_animation_payload([frame_a, frame_b], 64, 16, 180)
    assert payload[0]["data"]["frameNum"] == 2
    assert payload[0]["data"]["delays"] == 180


def test_decode_rejects_invalid_length() -> None:
    with pytest.raises(ValueError, match="Invalid binary data length"):
        decode_frames_v2([0, 1, 2], 64, 16, 1)


def test_unknown_color_falls_back_to_black() -> None:
    frame = empty_frame(16, 64, "#000000")
    frame[0][0] = "#123456"

    encoded = encode_frames_v2([frame], 64, 16)
    decoded = decode_frames_v2(encoded, 64, 16, 1)

    assert decoded[0][0][0] == "#000000"


def test_round_trip_with_height_not_divisible_by_8() -> None:
    frame = empty_frame(10, 3, "#000000")
    frame[9][2] = "#00FF00"
    frame[0][1] = "#FF00FF"

    encoded = encode_frames_v2([frame], 3, 10)
    decoded = decode_frames_v2(encoded, 3, 10, 1)

    assert decoded[0][9][2] == "#00FF00"
    assert decoded[0][0][1] == "#FF00FF"


def test_save_and_load_static_payload(tmp_path) -> None:
    frame = empty_frame(16, 64, "#000000")
    frame[4][7] = "#00FFFF"
    payload = build_static_payload(frame, 64, 16)

    out = tmp_path / "static_test.jt"
    save_jt(out, payload)

    mode, width, height, frames, delays = load_jt(out)
    assert mode == "static"
    assert width == 64
    assert height == 16
    assert delays == 250
    assert frames[0][4][7] == "#00FFFF"


def test_save_and_load_animation_payload(tmp_path) -> None:
    frame_a = empty_frame(16, 64, "#000000")
    frame_b = empty_frame(16, 64, "#000000")
    frame_a[2][2] = "#FFFF00"
    frame_b[15][63] = "#FFFFFF"
    payload = build_animation_payload([frame_a, frame_b], 64, 16, 90)

    out = tmp_path / "anim_test.jt"
    save_jt(out, payload)

    mode, width, height, frames, delays = load_jt(out)
    assert mode == "animation"
    assert width == 64
    assert height == 16
    assert delays == 90
    assert len(frames) == 2
    assert frames[0][2][2] == "#FFFF00"
    assert frames[1][15][63] == "#FFFFFF"


def test_load_rejects_invalid_payload_structure(tmp_path) -> None:
    out = tmp_path / "bad.jt"
    out.write_text(json.dumps({"not": "a list"}), encoding="utf-8")

    with pytest.raises(ValueError, match="Invalid JT payload structure"):
        load_jt(out)


def test_load_rejects_unsupported_data_type(tmp_path) -> None:
    out = tmp_path / "unsupported.jt"
    out.write_text(
        json.dumps(
            [
                {
                    "dataType": 99,
                    "data": {
                        "pixelWidth": 64,
                        "pixelHeight": 16,
                    },
                }
            ]
        ),
        encoding="utf-8",
    )

    with pytest.raises(ValueError, match="Unsupported dataType"):
        load_jt(out)
