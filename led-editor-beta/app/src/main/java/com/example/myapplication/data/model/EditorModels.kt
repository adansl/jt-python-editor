package com.example.myapplication.data.model

enum class EditorMode {
    STATIC,
    ANIMATION,
}

typealias ColorHex = String
typealias Frame = MutableList<MutableList<ColorHex>>

object ColorPalette {
    val colorMap: Map<String, ColorHex> = mapOf(
        "000" to "#000000",
        "001" to "#FF0000",
        "010" to "#00FF00",
        "011" to "#FFFF00",
        "100" to "#0000FF",
        "101" to "#FF00FF",
        "110" to "#00FFFF",
        "111" to "#FFFFFF",
    )

    val reverseColorMap: Map<ColorHex, String> = colorMap.entries.associate { (bits, color) ->
        color to bits
    }
}

data class EditorProjectState(
    val width: Int = 64,
    val height: Int = 16,
    var mode: EditorMode = EditorMode.STATIC,
    var delays: Int = 250,
    var currentFrameIndex: Int = 0,
    val frames: MutableList<Frame> = mutableListOf(),
) {
    init {
        if (frames.isEmpty()) {
            frames.add(emptyFrame(height, width, "#000000"))
        }
    }
}

fun emptyFrame(height: Int, width: Int, color: ColorHex = "#000000"): Frame {
    return MutableList(height) { MutableList(width) { color } }
}

fun normalizeColor(color: String): String = color.uppercase()
