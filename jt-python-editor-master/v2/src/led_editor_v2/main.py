from __future__ import annotations

import copy
import sys
from datetime import datetime
from pathlib import Path
import re

from PySide6.QtCore import QPoint, QRect, Qt, QTimer
from PySide6.QtGui import QColor, QFont, QFontDatabase, QFontMetrics, QImage, QPainter, QPen
from PySide6.QtWidgets import (
    QApplication,
    QCheckBox,
    QComboBox,
    QFileDialog,
    QGridLayout,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QMainWindow,
    QMessageBox,
    QPushButton,
    QSpinBox,
    QVBoxLayout,
    QWidget,
)

from .jt_codec import build_animation_payload, build_static_payload, load_jt, save_jt
from .models import COLOR_MAP, ProjectState, empty_frame

PALETTE = list(COLOR_MAP.values())
ALLOWED_TEXT_RE = re.compile(r"^[A-Z0-9 .,!?\-_]*$")


class PixelCanvas(QWidget):
    def __init__(self, state: ProjectState, get_selected_color, get_onion_frame, parent: QWidget | None = None):
        super().__init__(parent)
        self.state = state
        self.get_selected_color = get_selected_color
        self.get_onion_frame = get_onion_frame
        self.pixel_size = 16
        self.grid_pen = QPen(QColor("#1E1E1E"))
        self.setMinimumSize(self.state.width * self.pixel_size + 1, self.state.height * self.pixel_size + 1)

    def paintEvent(self, event) -> None:  # type: ignore[override]
        painter = QPainter(self)
        frame = self.state.frames[self.state.current_frame_index]

        for row in range(self.state.height):
            for col in range(self.state.width):
                color = QColor(frame[row][col])
                rect = QRect(
                    col * self.pixel_size,
                    row * self.pixel_size,
                    self.pixel_size,
                    self.pixel_size,
                )
                painter.fillRect(rect, color)
                painter.setPen(self.grid_pen)
                painter.drawRect(rect)

        onion_frame = self.get_onion_frame()
        if onion_frame is not None:
            painter.setOpacity(0.3)
            for row in range(self.state.height):
                for col in range(self.state.width):
                    if onion_frame[row][col] != "#000000":
                        rect = QRect(
                            col * self.pixel_size,
                            row * self.pixel_size,
                            self.pixel_size,
                            self.pixel_size,
                        )
                        painter.fillRect(rect, QColor(onion_frame[row][col]))
            painter.setOpacity(1.0)

    def mousePressEvent(self, event) -> None:  # type: ignore[override]
        if event.button() == Qt.LeftButton:
            self._paint_at(event.position().toPoint(), is_rmb=False)
        elif event.button() == Qt.RightButton:
            self._paint_at(event.position().toPoint(), is_rmb=True)

    def mouseMoveEvent(self, event) -> None:  # type: ignore[override]
        if event.buttons() & Qt.LeftButton:
            self._paint_at(event.position().toPoint(), is_rmb=False)
        elif event.buttons() & Qt.RightButton:
            self._paint_at(event.position().toPoint(), is_rmb=True)

    def _paint_at(self, point: QPoint, is_rmb: bool = False) -> None:
        col = point.x() // self.pixel_size
        row = point.y() // self.pixel_size
        if 0 <= col < self.state.width and 0 <= row < self.state.height:
            color = "#000000" if is_rmb else self.get_selected_color()
            self.state.frames[self.state.current_frame_index][row][col] = color
            self.update()


class MainWindow(QMainWindow):
    def __init__(self) -> None:
        super().__init__()
        self.setWindowTitle("LED Editor v2")
        self.state = ProjectState()
        self.selected_color = "#FFFFFF"
        self.font_families: list[str] = []
        self._is_playing = False
        self._play_timer = QTimer(self)
        self._play_timer.timeout.connect(self._advance_playback_frame)
        self._onion_skin_enabled = False

        root = QWidget()
        self.setCentralWidget(root)

        outer = QHBoxLayout(root)
        self.canvas = PixelCanvas(self.state, self._selected_color, self._onion_frame)
        outer.addWidget(self.canvas)

        right = QVBoxLayout()
        outer.addLayout(right)

        right.addWidget(QLabel("Filename"))
        self.filename_input = QLineEdit("image")
        right.addWidget(self.filename_input)

        right.addWidget(QLabel("Frame Delay (ms)"))
        self.delay_input = QSpinBox()
        self.delay_input.setRange(1, 60000)
        self.delay_input.setSuffix(" ms")
        self.delay_input.setValue(self.state.delays)
        self.delay_input.valueChanged.connect(self._on_delay_changed)
        right.addWidget(self.delay_input)

        right.addWidget(QLabel("Palette"))
        palette_layout = QGridLayout()
        for idx, color in enumerate(PALETTE):
            btn = QPushButton()
            btn.setFixedSize(28, 28)
            btn.setStyleSheet(f"background: {color}; border: 1px solid #333;")
            btn.clicked.connect(lambda _checked=False, c=color: self._set_color(c))
            palette_layout.addWidget(btn, idx // 4, idx % 4)
        right.addLayout(palette_layout)

        self.current_color_label = QLabel(f"Selected: {self.selected_color}")
        right.addWidget(self.current_color_label)

        right.addWidget(QLabel("Text"))
        self.text_input = QLineEdit("")
        self.text_input.setPlaceholderText("Type text (A-Z, 0-9, .,!?-_)" )
        right.addWidget(self.text_input)

        text_controls_row = QHBoxLayout()
        self.draw_text_btn = QPushButton("Draw Text")
        self.draw_text_btn.clicked.connect(self.draw_text_on_current_frame)
        text_controls_row.addWidget(self.draw_text_btn)

        self.fit_mode = QComboBox()
        self.fit_mode.addItems(["Clip", "Auto-shrink"])
        text_controls_row.addWidget(self.fit_mode)
        right.addLayout(text_controls_row)

        scroll_row = QHBoxLayout()
        scroll_text_btn = QPushButton("Scroll Text \u2192")
        scroll_text_btn.setToolTip("Generate scrolling marquee animation frames from text")
        scroll_text_btn.clicked.connect(self.generate_scroll_frames)
        scroll_row.addWidget(scroll_text_btn)
        right.addLayout(scroll_row)

        right.addWidget(QLabel("Font Size"))
        self.font_size_input = QSpinBox()
        self.font_size_input.setRange(6, 32)
        self.font_size_input.setValue(12)
        right.addWidget(self.font_size_input)

        right.addWidget(QLabel("Font"))
        font_row = QHBoxLayout()
        self.font_select = QComboBox()
        self._populate_fonts()
        font_row.addWidget(self.font_select)
        self.import_font_btn = QPushButton("Import")
        self.import_font_btn.clicked.connect(self.import_font_file)
        font_row.addWidget(self.import_font_btn)
        right.addLayout(font_row)

        right.addWidget(QLabel("Letter Spacing"))
        self.letter_spacing_input = QSpinBox()
        self.letter_spacing_input.setRange(0, 8)
        self.letter_spacing_input.setValue(1)
        right.addWidget(self.letter_spacing_input)

        right.addWidget(QLabel("Frames"))
        frame_controls = QHBoxLayout()
        prev_btn = QPushButton("Prev")
        prev_btn.clicked.connect(self.prev_frame)
        next_btn = QPushButton("Next")
        next_btn.clicked.connect(self.next_frame)
        add_btn = QPushButton("Add")
        add_btn.clicked.connect(self.add_frame)
        del_btn = QPushButton("Delete")
        del_btn.clicked.connect(self.delete_frame)
        clone_btn = QPushButton("CP")
        clone_btn.setToolTip("Clone current frame and append")
        clone_btn.clicked.connect(self.clone_frame)
        frame_controls.addWidget(prev_btn)
        frame_controls.addWidget(next_btn)
        frame_controls.addWidget(add_btn)
        frame_controls.addWidget(del_btn)
        frame_controls.addWidget(clone_btn)
        right.addLayout(frame_controls)

        frame_order_row = QHBoxLayout()
        move_up_btn = QPushButton("Move \u25b2")
        move_up_btn.setToolTip("Move current frame earlier in sequence")
        move_up_btn.clicked.connect(self.move_frame_up)
        move_down_btn = QPushButton("Move \u25bc")
        move_down_btn.setToolTip("Move current frame later in sequence")
        move_down_btn.clicked.connect(self.move_frame_down)
        reverse_btn = QPushButton("Reverse All")
        reverse_btn.setToolTip("Reverse the order of all frames")
        reverse_btn.clicked.connect(self.reverse_animation)
        frame_order_row.addWidget(move_up_btn)
        frame_order_row.addWidget(move_down_btn)
        frame_order_row.addWidget(reverse_btn)
        right.addLayout(frame_order_row)

        self.frame_label = QLabel()
        right.addWidget(self.frame_label)

        self.play_btn = QPushButton("Play")
        self.play_btn.setToolTip("Play/Pause animation preview")
        self.play_btn.clicked.connect(self.toggle_playback)
        right.addWidget(self.play_btn)

        self.onion_skin_cb = QCheckBox("Onion skin")
        self.onion_skin_cb.setToolTip("Overlay previous frame as a ghost while editing")
        self.onion_skin_cb.toggled.connect(self._on_onion_skin_toggled)
        right.addWidget(self.onion_skin_cb)

        right.addWidget(QLabel("Shift Frame"))
        shift_row = QHBoxLayout()
        for label, slot in (("\u2191", self.shift_image_up), ("\u2193", self.shift_image_down),
                            ("\u2190", self.shift_image_left), ("\u2192", self.shift_image_right)):
            btn = QPushButton(label)
            btn.setFixedWidth(32)
            btn.clicked.connect(slot)
            shift_row.addWidget(btn)
        right.addLayout(shift_row)

        save_static = QPushButton("Save Static .jt")
        save_static.clicked.connect(self.save_static)
        right.addWidget(save_static)

        save_animation = QPushButton("Save Animation .jt")
        save_animation.clicked.connect(self.save_animation)
        right.addWidget(save_animation)

        load_btn = QPushButton("Load .jt")
        load_btn.clicked.connect(self.load_project)
        right.addWidget(load_btn)

        clear_btn = QPushButton("Clear Current Frame")
        clear_btn.clicked.connect(self.clear_current_frame)
        right.addWidget(clear_btn)

        fill_all_btn = QPushButton("Fill All")
        fill_all_btn.setToolTip("Fill entire frame with the selected color")
        fill_all_btn.clicked.connect(self.handle_paint_bucket)
        right.addWidget(fill_all_btn)

        fill_rmb_btn = QPushButton("Fill Black")
        fill_rmb_btn.setToolTip("Fill entire frame with black")
        fill_rmb_btn.clicked.connect(self.handle_rmb_paint_bucket)
        right.addWidget(fill_rmb_btn)

        swap_btn = QPushButton("Swap Black")
        swap_btn.setToolTip("Swap black pixels \u2194 selected color")
        swap_btn.clicked.connect(self.swap_black_pixels)
        right.addWidget(swap_btn)

        right.addStretch(1)
        self.status = QLabel("Ready")
        right.addWidget(self.status)

        self._refresh_frame_label()

    def _selected_color(self) -> str:
        return self.selected_color

    def _set_color(self, color: str) -> None:
        self.selected_color = color
        self.current_color_label.setText(f"Selected: {color}")

    def _on_delay_changed(self, value: int) -> None:
        self.state.delays = value

    def _refresh_frame_label(self) -> None:
        self.frame_label.setText(
            f"Frame {self.state.current_frame_index + 1} / {len(self.state.frames)}"
        )

    def next_frame(self) -> None:
        self.state.current_frame_index = (self.state.current_frame_index + 1) % len(self.state.frames)
        self._refresh_frame_label()
        self.canvas.update()

    def prev_frame(self) -> None:
        self.state.current_frame_index = (self.state.current_frame_index - 1) % len(self.state.frames)
        self._refresh_frame_label()
        self.canvas.update()

    def add_frame(self) -> None:
        self.state.frames.append(empty_frame(self.state.height, self.state.width, "#000000"))
        self.state.current_frame_index = len(self.state.frames) - 1
        self._refresh_frame_label()
        self.canvas.update()

    def delete_frame(self) -> None:
        if len(self.state.frames) == 1:
            self.status.setText("Cannot delete the only frame")
            return
        self.state.frames.pop(self.state.current_frame_index)
        self.state.current_frame_index = max(0, self.state.current_frame_index - 1)
        self._refresh_frame_label()
        self.canvas.update()

    def clone_frame(self) -> None:
        cloned = copy.deepcopy(self.state.frames[self.state.current_frame_index])
        self.state.frames.append(cloned)
        self.state.current_frame_index = len(self.state.frames) - 1
        self._refresh_frame_label()
        self.canvas.update()
        self.status.setText(f"Cloned frame; now on frame {self.state.current_frame_index + 1}")

    def _onion_frame(self):
        if not self._onion_skin_enabled:
            return None
        idx = self.state.current_frame_index
        if idx == 0:
            return None
        return self.state.frames[idx - 1]

    def _on_onion_skin_toggled(self, checked: bool) -> None:
        self._onion_skin_enabled = checked
        self.canvas.update()

    def move_frame_up(self) -> None:
        idx = self.state.current_frame_index
        if idx == 0:
            return
        frames = self.state.frames
        frames[idx - 1], frames[idx] = frames[idx], frames[idx - 1]
        self.state.current_frame_index -= 1
        self._refresh_frame_label()
        self.canvas.update()

    def move_frame_down(self) -> None:
        idx = self.state.current_frame_index
        if idx >= len(self.state.frames) - 1:
            return
        frames = self.state.frames
        frames[idx], frames[idx + 1] = frames[idx + 1], frames[idx]
        self.state.current_frame_index += 1
        self._refresh_frame_label()
        self.canvas.update()

    def reverse_animation(self) -> None:
        self.state.frames.reverse()
        self.state.current_frame_index = len(self.state.frames) - 1 - self.state.current_frame_index
        self._refresh_frame_label()
        self.canvas.update()
        self.status.setText("Animation reversed")

    def generate_scroll_frames(self) -> None:
        raw_text = self.text_input.text().strip()
        if not raw_text:
            self.status.setText("Enter text first")
            return
        text = raw_text.upper()

        canvas_w = self.state.width
        canvas_h = self.state.height
        font = self._build_text_font()
        metrics = QFontMetrics(font)
        text_pixel_width = metrics.horizontalAdvance(text) + 4  # small padding

        big_w = canvas_w * 2 + text_pixel_width
        big_img = QImage(big_w, canvas_h, QImage.Format_RGB32)
        big_img.fill(QColor("#000000"))

        painter = QPainter(big_img)
        painter.setRenderHint(QPainter.RenderHint.TextAntialiasing, False)
        painter.setPen(QColor("#FFFFFF"))
        painter.setFont(font)
        # Vertically centre: place baseline so ascent sits centred
        y_baseline = (canvas_h + metrics.ascent() - metrics.descent()) // 2
        painter.drawText(canvas_w, y_baseline, text)
        painter.end()

        color = self.selected_color
        new_frames: list = []
        total_offsets = canvas_w + text_pixel_width
        for offset in range(total_offsets):
            frame = empty_frame(canvas_h, canvas_w, "#000000")
            for row in range(canvas_h):
                for col in range(canvas_w):
                    src_x = offset + col
                    if src_x < big_w and QColor(big_img.pixel(src_x, row)).value() > 0:
                        frame[row][col] = color
            new_frames.append(frame)

        self.state.frames.extend(new_frames)
        self.state.current_frame_index = len(self.state.frames) - len(new_frames)
        self._refresh_frame_label()
        self.canvas.update()
        self.status.setText(f"Generated {len(new_frames)} scroll frames for \"{text}\"")

    def toggle_playback(self) -> None:
        if self._is_playing:
            self._play_timer.stop()
            self._is_playing = False
            self.play_btn.setText("Play")
            self.status.setText("Playback stopped")
        else:
            if len(self.state.frames) < 2:
                self.status.setText("Need at least 2 frames to play")
                return
            self._is_playing = True
            self.play_btn.setText("Pause")
            self._play_timer.start(self.state.delays)
            self.status.setText("Playing...")

    def _advance_playback_frame(self) -> None:
        self.state.current_frame_index = (self.state.current_frame_index + 1) % len(self.state.frames)
        self._refresh_frame_label()
        self.canvas.update()
        # Keep timer interval in sync in case delay was changed
        if self._play_timer.interval() != self.state.delays:
            self._play_timer.setInterval(self.state.delays)

    def shift_image_up(self) -> None:
        frame = self.state.frames[self.state.current_frame_index]
        frame[:] = frame[1:] + [frame[0]]
        self.canvas.update()

    def shift_image_down(self) -> None:
        frame = self.state.frames[self.state.current_frame_index]
        frame[:] = [frame[-1]] + frame[:-1]
        self.canvas.update()

    def shift_image_left(self) -> None:
        frame = self.state.frames[self.state.current_frame_index]
        for row in frame:
            row[:] = row[1:] + [row[0]]
        self.canvas.update()

    def shift_image_right(self) -> None:
        frame = self.state.frames[self.state.current_frame_index]
        for row in frame:
            row[:] = [row[-1]] + row[:-1]
        self.canvas.update()

    def clear_current_frame(self) -> None:
        self.state.frames[self.state.current_frame_index] = empty_frame(
            self.state.height, self.state.width, "#000000"
        )
        self.canvas.update()

    def handle_paint_bucket(self) -> None:
        """Fill the entire current frame with the selected color."""
        color = self.selected_color
        frame = self.state.frames[self.state.current_frame_index]
        for row in range(self.state.height):
            for col in range(self.state.width):
                frame[row][col] = color
        self.canvas.update()
        self.status.setText(f"Filled frame with {color}")

    def handle_rmb_paint_bucket(self) -> None:
        """Fill the entire current frame with black."""
        frame = self.state.frames[self.state.current_frame_index]
        for row in range(self.state.height):
            for col in range(self.state.width):
                frame[row][col] = "#000000"
        self.canvas.update()
        self.status.setText("Filled frame with black")

    def swap_black_pixels(self) -> None:
        """Swap black pixels with the selected color and vice-versa."""
        color = self.selected_color
        if color == "#000000":
            self.status.setText("Swap Black: selected color is already black — nothing to swap")
            return
        frame = self.state.frames[self.state.current_frame_index]
        for row in range(self.state.height):
            for col in range(self.state.width):
                if frame[row][col] == "#000000":
                    frame[row][col] = color
                elif frame[row][col] == color:
                    frame[row][col] = "#000000"
        self.canvas.update()
        self.status.setText(f"Swapped black \u2194 {color}")

    def draw_text_on_current_frame(self) -> None:
        raw_text = self.text_input.text().strip()
        if not raw_text:
            self.status.setText("Enter text first")
            return

        text = raw_text.upper()
        if not ALLOWED_TEXT_RE.fullmatch(text):
            QMessageBox.warning(
                self,
                "Unsupported characters",
                "Supported characters: A-Z, 0-9, space, and .,!?-_",
            )
            return

        width = self.state.width
        height = self.state.height
        img = QImage(width, height, QImage.Format_RGB32)
        img.fill(QColor("#000000"))

        font = self._build_text_font()

        used_size = font.pointSize()
        if self.fit_mode.currentText() == "Auto-shrink":
            used_size = self._fit_font_size(text, font, width, height)
            font.setPointSize(used_size)

        painter = QPainter(img)
        painter.setRenderHint(QPainter.RenderHint.TextAntialiasing, False)
        painter.setPen(QColor("#FFFFFF"))
        painter.setFont(font)
        painter.drawText(QRect(0, 0, width, height), Qt.AlignmentFlag.AlignCenter, text)
        painter.end()

        frame = self.state.frames[self.state.current_frame_index]
        color = self.selected_color
        painted = 0
        for row in range(height):
            for col in range(width):
                if img.pixelColor(col, row).value() > 0:
                    frame[row][col] = color
                    painted += 1

        self.canvas.update()
        self.status.setText(
            f"Text drawn on frame {self.state.current_frame_index + 1} (pixels: {painted}, size: {used_size}, mode: {self.fit_mode.currentText()}, font: {font.family()})"
        )

    def _build_text_font(self) -> QFont:
        family = self.font_select.currentText() if self.font_select.count() > 0 else ""
        if family:
            font = QFont(family)
        else:
            font = QFontDatabase.systemFont(QFontDatabase.SystemFont.FixedFont)
        font.setPointSize(self.font_size_input.value())
        font.setLetterSpacing(QFont.SpacingType.AbsoluteSpacing, float(self.letter_spacing_input.value()))
        return font

    def _populate_fonts(self) -> None:
        db = QFontDatabase()
        preferred = [
            "Roboto",
            "Roboto Light",
            "Consolas",
            "Courier New",
            "DejaVu Sans Mono",
            "Arial",
        ]
        available = sorted(set(db.families()))

        ordered: list[str] = []
        for name in preferred:
            if name in available and name not in ordered:
                ordered.append(name)

        for name in available:
            if name not in ordered:
                ordered.append(name)

        self.font_families = ordered
        self.font_select.clear()
        self.font_select.addItems(self.font_families)

        default_name = "Roboto Light" if "Roboto Light" in self.font_families else "Consolas"
        if default_name in self.font_families:
            self.font_select.setCurrentText(default_name)

    def import_font_file(self) -> None:
        path, _ = QFileDialog.getOpenFileName(
            self,
            "Import Font",
            "",
            "Font Files (*.ttf *.otf)",
        )
        if not path:
            return

        font_id = QFontDatabase.addApplicationFont(path)
        if font_id < 0:
            QMessageBox.warning(self, "Import failed", "Could not import this font file.")
            return

        families = QFontDatabase.applicationFontFamilies(font_id)
        self._populate_fonts()
        if families:
            self.font_select.setCurrentText(families[0])
            self.status.setText(f"Imported font: {families[0]}")
        else:
            self.status.setText("Font imported")

    def _fit_font_size(self, text: str, base_font: QFont, width: int, height: int) -> int:
        size = base_font.pointSize()
        while size > 6:
            test_font = QFont(base_font)
            test_font.setPointSize(size)
            metrics = QFontMetrics(test_font)
            if metrics.horizontalAdvance(text) <= width and metrics.height() <= height:
                return size
            size -= 1
        return 6

    def _default_output_path(self) -> Path:
        timestamp = datetime.now().strftime("%Y%m%d%H%M%S")
        base = self.filename_input.text().strip() or "image"
        return Path("downloads") / f"{base}_{timestamp}.jt"

    def save_static(self) -> None:
        path, _ = QFileDialog.getSaveFileName(self, "Save static JT", str(self._default_output_path()), "JT Files (*.jt)")
        if not path:
            return
        payload = build_static_payload(
            self.state.frames[self.state.current_frame_index], self.state.width, self.state.height
        )
        save_jt(path, payload)
        self.status.setText(f"Saved static: {path}")

    def save_animation(self) -> None:
        path, _ = QFileDialog.getSaveFileName(self, "Save animation JT", str(self._default_output_path()), "JT Files (*.jt)")
        if not path:
            return
        payload = build_animation_payload(self.state.frames, self.state.width, self.state.height, self.state.delays)
        save_jt(path, payload)
        self.status.setText(f"Saved animation: {path}")

    def load_project(self) -> None:
        path, _ = QFileDialog.getOpenFileName(self, "Load JT", "", "JT Files (*.jt)")
        if not path:
            return
        try:
            mode, width, height, frames, delays = load_jt(path)
            if width != self.state.width or height != self.state.height:
                raise ValueError("Only 16x64 files are currently supported in this v2 baseline.")

            self.state.mode = mode
            self.state.frames = frames
            self.state.current_frame_index = 0
            self.state.delays = delays
            self.delay_input.setValue(delays)
            self._refresh_frame_label()
            self.canvas.update()
            self.status.setText(f"Loaded: {path}")
        except Exception as exc:  # noqa: BLE001
            QMessageBox.critical(self, "Load failed", str(exc))


def main() -> None:
    app = QApplication(sys.argv)
    window = MainWindow()
    window.show()
    sys.exit(app.exec())


if __name__ == "__main__":
    main()
