# LED Editor v2

Version 2 is split into:

- `core` logic (`jt_codec.py`) for encoding and decoding `.jt` payloads
- a minimal desktop UI (`main.py`) using PySide6
- unit tests for the binary format (`tests/test_jt_codec.py`)

## Quick Start

Install dependencies:

```bash
pip install -e .[dev]
```

Run the editor:

```bash
python -m led_editor_v2.main
```

Run tests:

```bash
pytest
```

## Current Scope

- 16x64 editing canvas
- 8-color palette
- Static and animation JT export
- JT load for v2-formatted files created by this tool

This is the initial v2 baseline and is intentionally modular so UI and file format can evolve independently.
