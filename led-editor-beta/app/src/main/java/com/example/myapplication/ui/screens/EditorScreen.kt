package com.example.myapplication.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myapplication.data.model.ColorPalette
import com.example.myapplication.ui.components.PixelCanvas
import com.example.myapplication.viewmodel.EditorViewModel
import kotlinx.coroutines.launch

private enum class SaveMode {
    STATIC,
    ANIMATION,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(viewModel: EditorViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var pendingSave by remember { mutableStateOf<SaveMode?>(null) }

    fun readTextFromUri(uri: Uri) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Could not open selected file")
        }.onSuccess { raw ->
            viewModel.importFromJson(raw)
        }.onFailure { err ->
            viewModel.setStatus("Open failed: ${err.message}")
        }
    }

    fun writeTextToUri(uri: Uri, text: String) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
                ?: throw IllegalStateException("Could not write selected file")
        }.onSuccess {
            viewModel.setStatus("Saved: ${uri.lastPathSegment ?: "document"}")
        }.onFailure { err ->
            viewModel.setStatus("Save failed: ${err.message}")
        }
    }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        readTextFromUri(uri)
    }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val saveMode = pendingSave
        pendingSave = null
        if (uri == null || saveMode == null) return@rememberLauncherForActivityResult
        val text = when (saveMode) {
            SaveMode.STATIC -> viewModel.exportStaticJson()
            SaveMode.ANIMATION -> viewModel.exportAnimationJson()
        }
        writeTextToUri(uri, text)
    }

    LaunchedEffect(uiState.project.delays) {
        if (uiState.delayInput != uiState.project.delays.toString()) {
            viewModel.setDelayInput(uiState.project.delays.toString())
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text("Project", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    viewModel.newProject()
                    scope.launch { drawerState.close() }
                }) { Text("New Project") }
                TextButton(onClick = {
                    openDocument.launch(arrayOf("application/json", "*/*"))
                    scope.launch { drawerState.close() }
                }) { Text("Open JT") }
                TextButton(onClick = {
                    pendingSave = SaveMode.STATIC
                    createDocument.launch("image_static.jt")
                    scope.launch { drawerState.close() }
                }) { Text("Save Static JT") }
                TextButton(onClick = {
                    pendingSave = SaveMode.ANIMATION
                    createDocument.launch("image_animation.jt")
                    scope.launch { drawerState.close() }
                }) { Text("Save Animation JT") }
            }
        },
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                    Text("☰", style = MaterialTheme.typography.headlineSmall)
                }
                Text("LED Editor", style = MaterialTheme.typography.titleLarge)
                Text(uiState.frameCounterText)
            }

            PixelCanvas(
                frame = uiState.project.frames[uiState.project.currentFrameIndex],
                onionFrame = viewModel.getOnionSkinFrame(),
                width = uiState.project.width,
                height = uiState.project.height,
                zoom = uiState.zoom,
                onPaintAt = viewModel::paintAt,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorPalette.colorMap.values.forEach { colorHex ->
                    val selected = uiState.selectedColor == colorHex && !uiState.eraseMode
                    TextButton(
                        onClick = { viewModel.setSelectedColor(colorHex) },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(colorHex))),
                    ) { Text(if (selected) "✓" else "") }
                }
                Button(onClick = viewModel::toggleEraseMode) {
                    Text(if (uiState.eraseMode) "Erase: ON" else "Erase")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::fillAll) { Text("Fill All") }
                Button(onClick = viewModel::fillBlack) { Text("Fill Black") }
                Button(onClick = viewModel::swapBlack) { Text("Swap Black") }
            }

            OutlinedTextField(
                value = uiState.textToolInput,
                onValueChange = viewModel::setTextToolInput,
                label = { Text("Text Tool") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = viewModel::stampText) { Text("Stamp Text") }
                Text("Draws 5x7 text at top-left")
            }

            HorizontalDivider()

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::prevFrame) { Text("Prev") }
                Button(onClick = viewModel::nextFrame) { Text("Next") }
                Button(onClick = viewModel::addFrame) { Text("Add") }
                Button(onClick = viewModel::deleteFrame) { Text("Delete") }
                Button(onClick = viewModel::cloneFrame) { Text("Clone") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::moveFrameUp) { Text("Move ▲") }
                Button(onClick = viewModel::moveFrameDown) { Text("Move ▼") }
                Button(onClick = viewModel::reverseFrames) { Text("Reverse") }
                Button(onClick = viewModel::togglePlayback) {
                    Text(if (uiState.isPlaying) "⏸ Pause" else "▶ Play")
                }
                Button(onClick = viewModel::toggleOnionSkin) {
                    Text(if (uiState.onionSkinEnabled) "Onion: ON" else "Onion")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::shiftUp) { Text("↑") }
                Button(onClick = viewModel::shiftDown) { Text("↓") }
                Button(onClick = viewModel::shiftLeft) { Text("←") }
                Button(onClick = viewModel::shiftRight) { Text("→") }
            }

            OutlinedTextField(
                value = uiState.delayInput,
                onValueChange = viewModel::setDelayInput,
                label = { Text("Frame Delay (ms)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = viewModel::applyDelayInput) { Text("Apply Delay") }
                Text("Current: ${uiState.project.delays}ms")
            }

            Text("Zoom", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = uiState.zoom,
                onValueChange = viewModel::setZoom,
                valueRange = 0.6f..2.4f,
            )

            Text(
                text = uiState.statusMessage,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
