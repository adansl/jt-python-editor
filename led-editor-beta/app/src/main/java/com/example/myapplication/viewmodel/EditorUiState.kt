package com.example.myapplication.viewmodel

import com.example.myapplication.data.model.ColorHex
import com.example.myapplication.data.model.EditorProjectState

data class EditorUiState(
    val project: EditorProjectState = EditorProjectState(),
    val selectedColor: ColorHex = "#FFFFFF",
    val eraseMode: Boolean = false,
    val onionSkinEnabled: Boolean = false,
    val zoom: Float = 1.0f,
    val delayInput: String = "250",
    val textToolInput: String = "HELLO",
    val isPlaying: Boolean = false,
    val statusMessage: String = "Ready",
) {
    val frameCounterText: String
        get() = "Frame ${project.currentFrameIndex + 1} / ${project.frames.size}"
}
