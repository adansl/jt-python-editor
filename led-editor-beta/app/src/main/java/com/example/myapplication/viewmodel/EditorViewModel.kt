package com.example.myapplication.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.codec.JtCodec
import com.example.myapplication.data.model.EditorMode
import com.example.myapplication.data.model.EditorProjectState
import com.example.myapplication.data.model.FrameOps
import com.example.myapplication.data.model.emptyFrame
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.max

class EditorViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var _playbackJob: Job? = null

    private val textGlyphs: Map<Char, List<String>> = mapOf(
        ' ' to listOf("000", "000", "000", "000", "000", "000", "000"),
        '?' to listOf("111", "001", "001", "010", "010", "000", "010"),
        '!' to listOf("1", "1", "1", "1", "1", "0", "1"),
        '.' to listOf("0", "0", "0", "0", "0", "0", "1"),
        '-' to listOf("000", "000", "000", "111", "000", "000", "000"),
        '0' to listOf("111", "101", "101", "101", "101", "101", "111"),
        '1' to listOf("010", "110", "010", "010", "010", "010", "111"),
        '2' to listOf("111", "001", "001", "111", "100", "100", "111"),
        '3' to listOf("111", "001", "001", "111", "001", "001", "111"),
        '4' to listOf("101", "101", "101", "111", "001", "001", "001"),
        '5' to listOf("111", "100", "100", "111", "001", "001", "111"),
        '6' to listOf("111", "100", "100", "111", "101", "101", "111"),
        '7' to listOf("111", "001", "001", "010", "010", "010", "010"),
        '8' to listOf("111", "101", "101", "111", "101", "101", "111"),
        '9' to listOf("111", "101", "101", "111", "001", "001", "111"),
        'A' to listOf("111", "101", "101", "111", "101", "101", "101"),
        'B' to listOf("110", "101", "101", "110", "101", "101", "110"),
        'C' to listOf("111", "100", "100", "100", "100", "100", "111"),
        'D' to listOf("110", "101", "101", "101", "101", "101", "110"),
        'E' to listOf("111", "100", "100", "111", "100", "100", "111"),
        'F' to listOf("111", "100", "100", "111", "100", "100", "100"),
        'G' to listOf("111", "100", "100", "101", "101", "101", "111"),
        'H' to listOf("101", "101", "101", "111", "101", "101", "101"),
        'I' to listOf("111", "010", "010", "010", "010", "010", "111"),
        'J' to listOf("001", "001", "001", "001", "101", "101", "111"),
        'K' to listOf("101", "101", "110", "100", "110", "101", "101"),
        'L' to listOf("100", "100", "100", "100", "100", "100", "111"),
        'M' to listOf("101", "111", "111", "101", "101", "101", "101"),
        'N' to listOf("101", "111", "111", "111", "111", "111", "101"),
        'O' to listOf("111", "101", "101", "101", "101", "101", "111"),
        'P' to listOf("111", "101", "101", "111", "100", "100", "100"),
        'Q' to listOf("111", "101", "101", "101", "111", "001", "011"),
        'R' to listOf("111", "101", "101", "111", "110", "101", "101"),
        'S' to listOf("111", "100", "100", "111", "001", "001", "111"),
        'T' to listOf("111", "010", "010", "010", "010", "010", "010"),
        'U' to listOf("101", "101", "101", "101", "101", "101", "111"),
        'V' to listOf("101", "101", "101", "101", "101", "101", "010"),
        'W' to listOf("101", "101", "101", "101", "111", "111", "101"),
        'X' to listOf("101", "101", "101", "010", "101", "101", "101"),
        'Y' to listOf("101", "101", "101", "010", "010", "010", "010"),
        'Z' to listOf("111", "001", "001", "010", "100", "100", "111"),
    )

    fun togglePlayback() {
        if (_uiState.value.isPlaying) stopPlayback() else startPlayback()
    }

    fun startPlayback() {
        _playbackJob?.cancel()
        _uiState.value = _uiState.value.copy(isPlaying = true, statusMessage = "Playing…")
        _playbackJob = viewModelScope.launch {
            try {
                while (_uiState.value.project.currentFrameIndex < _uiState.value.project.frames.lastIndex) {
                    delay(_uiState.value.project.delays.toLong())
                    mutateProject(null) { p ->
                        if (p.currentFrameIndex < p.frames.lastIndex) p.currentFrameIndex++
                    }
                }
            } finally {
                _uiState.value = _uiState.value.copy(isPlaying = false, statusMessage = "Playback done")
            }
        }
    }

    fun stopPlayback() {
        _playbackJob?.cancel()
        _playbackJob = null
        _uiState.value = _uiState.value.copy(isPlaying = false, statusMessage = "Playback stopped")
    }

    override fun onCleared() {
        super.onCleared()
        _playbackJob?.cancel()
    }

    fun setDelayInput(input: String) {
        val sanitized = input.filter { it.isDigit() }
        _uiState.value = _uiState.value.copy(delayInput = sanitized)
    }

    fun setTextToolInput(input: String) {
        _uiState.value = _uiState.value.copy(textToolInput = input.take(24))
    }

    fun stampText() {
        val rawText = _uiState.value.textToolInput.trim().uppercase()
        if (rawText.isEmpty()) {
            _uiState.value = _uiState.value.copy(statusMessage = "Text is empty")
            return
        }

        mutateProject("Stamped text") { project ->
            val frame = project.frames[project.currentFrameIndex]
            val ink = if (_uiState.value.eraseMode) "#000000" else _uiState.value.selectedColor
            val maxRow = project.height - 1
            val maxCol = project.width - 1
            var cursorCol = 0

            rawText.forEach { ch ->
                val glyph = textGlyphs[ch] ?: textGlyphs['?']!!
                val glyphWidth = glyph.maxOfOrNull { it.length } ?: 0
                if (cursorCol > maxCol) return@forEach

                glyph.forEachIndexed { rowIdx, bits ->
                    val row = rowIdx
                    if (row > maxRow) return@forEachIndexed

                    bits.forEachIndexed { colIdx, bit ->
                        val col = cursorCol + colIdx
                        if (col <= maxCol && bit == '1') {
                            frame[row][col] = ink
                        }
                    }
                }

                cursorCol += glyphWidth + 1
            }
        }
    }

    fun applyDelayInput() {
        val parsed = _uiState.value.delayInput.toIntOrNull()
        if (parsed == null) {
            _uiState.value = _uiState.value.copy(statusMessage = "Invalid delay value")
            return
        }

        val delay = parsed.coerceIn(1, 60000)
        mutateProject("Delay set to ${delay}ms") { project ->
            project.delays = delay
        }
        _uiState.value = _uiState.value.copy(delayInput = delay.toString())
    }

    fun prevFrame() {
        mutateProject(null) { project ->
            project.currentFrameIndex = if (project.currentFrameIndex == 0) {
                project.frames.lastIndex
            } else {
                project.currentFrameIndex - 1
            }
        }
    }

    fun nextFrame() {
        mutateProject(null) { project ->
            project.currentFrameIndex = (project.currentFrameIndex + 1) % project.frames.size
        }
    }

    fun addFrame() {
        mutateProject("Frame added") { project ->
            project.frames.add(emptyFrame(project.height, project.width, "#000000"))
            project.currentFrameIndex = project.frames.lastIndex
        }
    }

    fun deleteFrame() {
        val current = _uiState.value.project
        if (current.frames.size <= 1) {
            _uiState.value = _uiState.value.copy(statusMessage = "Cannot delete the only frame")
            return
        }

        mutateProject("Frame deleted") { project ->
            project.frames.removeAt(project.currentFrameIndex)
            project.currentFrameIndex = max(0, project.currentFrameIndex - 1)
        }
    }

    fun cloneFrame() {
        mutateProject("Frame cloned") { project ->
            val cloned = FrameOps.cloneFrame(project.frames[project.currentFrameIndex])
            project.frames.add(cloned)
            project.currentFrameIndex = project.frames.lastIndex
        }
    }

    fun setSelectedColor(color: String) {
        _uiState.value = _uiState.value.copy(selectedColor = color, eraseMode = false)
    }

    fun toggleEraseMode() {
        _uiState.value = _uiState.value.copy(eraseMode = !_uiState.value.eraseMode)
    }

    fun toggleOnionSkin() {
        val enabled = !_uiState.value.onionSkinEnabled
        _uiState.value = _uiState.value.copy(
            onionSkinEnabled = enabled,
            statusMessage = if (enabled) "Onion skin enabled" else "Onion skin disabled",
        )
    }

    fun getOnionSkinFrame() = _uiState.value.let { state ->
        if (!state.onionSkinEnabled || state.project.frames.size < 2) {
            return@let null
        }
        val idx = state.project.currentFrameIndex
        val prevIdx = if (idx == 0) state.project.frames.lastIndex else idx - 1
        state.project.frames[prevIdx]
    }

    fun setZoom(zoom: Float) {
        _uiState.value = _uiState.value.copy(zoom = zoom.coerceIn(0.6f, 2.4f))
    }

    fun paintAt(row: Int, col: Int) {
        mutateProject(null) { project ->
            if (row !in 0 until project.height || col !in 0 until project.width) {
                return@mutateProject
            }
            val frame = project.frames[project.currentFrameIndex]
            frame[row][col] = if (_uiState.value.eraseMode) "#000000" else _uiState.value.selectedColor
        }
    }

    fun fillAll() {
        mutateProject("Filled frame") { project ->
            val frame = project.frames[project.currentFrameIndex]
            FrameOps.fillFrame(frame, _uiState.value.selectedColor)
        }
    }

    fun fillBlack() {
        mutateProject("Filled black") { project ->
            val frame = project.frames[project.currentFrameIndex]
            FrameOps.fillFrame(frame, "#000000")
        }
    }

    fun swapBlack() {
        mutateProject("Swapped black") { project ->
            val frame = project.frames[project.currentFrameIndex]
            FrameOps.swapBlackPixels(frame, _uiState.value.selectedColor)
        }
    }

    fun shiftUp() {
        mutateProject("Shifted up") { project ->
            FrameOps.shiftUp(project.frames[project.currentFrameIndex])
        }
    }

    fun shiftDown() {
        mutateProject("Shifted down") { project ->
            FrameOps.shiftDown(project.frames[project.currentFrameIndex])
        }
    }

    fun shiftLeft() {
        mutateProject("Shifted left") { project ->
            FrameOps.shiftLeft(project.frames[project.currentFrameIndex])
        }
    }

    fun shiftRight() {
        mutateProject("Shifted right") { project ->
            FrameOps.shiftRight(project.frames[project.currentFrameIndex])
        }
    }

    fun moveFrameUp() {
        mutateProject(null) { project ->
            val idx = project.currentFrameIndex
            if (idx == 0) return@mutateProject
            val temp = project.frames[idx - 1]
            project.frames[idx - 1] = project.frames[idx]
            project.frames[idx] = temp
            project.currentFrameIndex = idx - 1
        }
    }

    fun moveFrameDown() {
        mutateProject(null) { project ->
            val idx = project.currentFrameIndex
            if (idx >= project.frames.lastIndex) return@mutateProject
            val temp = project.frames[idx + 1]
            project.frames[idx + 1] = project.frames[idx]
            project.frames[idx] = temp
            project.currentFrameIndex = idx + 1
        }
    }

    fun reverseFrames() {
        mutateProject("Animation reversed") { project ->
            val idx = project.currentFrameIndex
            project.frames.reverse()
            project.currentFrameIndex = project.frames.lastIndex - idx
        }
    }

    fun newProject() {
        _uiState.value = EditorUiState(statusMessage = "New project")
    }

    fun exportStaticJson(): String {
        val project = _uiState.value.project
        return JtCodec.staticPayloadJson(
            frame = project.frames[project.currentFrameIndex],
            width = project.width,
            height = project.height,
        )
    }

    fun exportAnimationJson(): String {
        val project = _uiState.value.project
        return JtCodec.animationPayloadJson(
            frames = project.frames,
            width = project.width,
            height = project.height,
            delays = project.delays,
        )
    }

    fun importFromJson(raw: String) {
        try {
            val loaded = JtCodec.loadFromRaw(raw)
            val current = _uiState.value
            current.project.mode = loaded.mode
            current.project.delays = loaded.delays
            current.project.currentFrameIndex = 0
            current.project.frames.clear()
            current.project.frames.addAll(loaded.frames.map { FrameOps.cloneFrame(it) })
            _uiState.value = current.copy(
                delayInput = loaded.delays.toString(),
                statusMessage = "Loaded ${loaded.frames.size} frame(s)",
            )
        } catch (exc: Exception) {
            _uiState.value = _uiState.value.copy(statusMessage = "Load failed: ${exc.message}")
        }
    }

    fun setStatus(message: String) {
        _uiState.value = _uiState.value.copy(statusMessage = message)
    }

    private fun mutateProject(statusMessage: String?, block: (EditorProjectState) -> Unit) {
        val current = _uiState.value
        block(current.project)
        _uiState.value = current.copy(
            project = current.project,
            statusMessage = statusMessage ?: current.statusMessage,
        )
    }
}
