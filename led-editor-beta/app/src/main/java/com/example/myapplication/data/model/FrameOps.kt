package com.example.myapplication.data.model

object FrameOps {
    fun cloneFrame(frame: Frame): Frame {
        return frame.map { row -> row.toMutableList() }.toMutableList()
    }

    fun clearFrame(frame: Frame, color: ColorHex = "#000000") {
        fillFrame(frame, color)
    }

    fun fillFrame(frame: Frame, color: ColorHex) {
        for (row in frame.indices) {
            for (col in frame[row].indices) {
                frame[row][col] = color
            }
        }
    }

    fun swapBlackPixels(frame: Frame, selectedColor: ColorHex) {
        if (selectedColor == "#000000") {
            return
        }
        for (row in frame.indices) {
            for (col in frame[row].indices) {
                when (frame[row][col]) {
                    "#000000" -> frame[row][col] = selectedColor
                    selectedColor -> frame[row][col] = "#000000"
                }
            }
        }
    }

    fun shiftUp(frame: Frame) {
        if (frame.isEmpty()) return
        val first = frame.first()
        for (row in 0 until frame.size - 1) {
            frame[row] = frame[row + 1]
        }
        frame[frame.lastIndex] = first
    }

    fun shiftDown(frame: Frame) {
        if (frame.isEmpty()) return
        val last = frame.last()
        for (row in frame.lastIndex downTo 1) {
            frame[row] = frame[row - 1]
        }
        frame[0] = last
    }

    fun shiftLeft(frame: Frame) {
        for (row in frame.indices) {
            if (frame[row].isEmpty()) continue
            val first = frame[row].first()
            for (col in 0 until frame[row].size - 1) {
                frame[row][col] = frame[row][col + 1]
            }
            frame[row][frame[row].lastIndex] = first
        }
    }

    fun shiftRight(frame: Frame) {
        for (row in frame.indices) {
            if (frame[row].isEmpty()) continue
            val last = frame[row].last()
            for (col in frame[row].lastIndex downTo 1) {
                frame[row][col] = frame[row][col - 1]
            }
            frame[row][0] = last
        }
    }
}
