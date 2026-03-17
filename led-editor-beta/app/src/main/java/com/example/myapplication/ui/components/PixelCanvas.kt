package com.example.myapplication.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.myapplication.data.model.Frame
import kotlin.math.floor

@Composable
fun PixelCanvas(
    frame: Frame,
    onionFrame: Frame? = null,
    width: Int,
    height: Int,
    zoom: Float,
    onPaintAt: (row: Int, col: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val canvasHeightDp = maxWidth * (height.toFloat() / width.toFloat()) * zoom

        fun paintFromOffset(offset: Offset, drawWidth: Float, drawHeight: Float) {
            if (offset.x < 0f || offset.y < 0f || offset.x >= drawWidth || offset.y >= drawHeight) {
                return
            }
            val cellW = drawWidth / width
            val cellH = drawHeight / height
            val col = floor(offset.x / cellW).toInt().coerceIn(0, width - 1)
            val row = floor(offset.y / cellH).toInt().coerceIn(0, height - 1)
            onPaintAt(row, col)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeightDp)
                .pointerInput(width, height, zoom) {
                    detectTapGestures(onTap = { pos -> paintFromOffset(pos, size.width.toFloat(), size.height.toFloat()) })
                }
                .pointerInput(width, height, zoom) {
                    detectDragGestures(
                        onDragStart = { pos -> paintFromOffset(pos, size.width.toFloat(), size.height.toFloat()) },
                        onDrag = { change, _ ->
                            paintFromOffset(change.position, size.width.toFloat(), size.height.toFloat())
                            change.consume()
                        },
                    )
                },
        ) {
            val cellW = size.width / width.toFloat()
            val cellH = size.height / height.toFloat()

            for (row in 0 until height) {
                for (col in 0 until width) {
                    val color = Color(android.graphics.Color.parseColor(frame[row][col]))
                    val left = col * cellW
                    val top = row * cellH
                    drawRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(cellW, cellH),
                    )

                    val onionColorHex = onionFrame?.get(row)?.get(col)
                    if (!onionColorHex.isNullOrEmpty() && onionColorHex != "#000000") {
                        val onionColor = Color(android.graphics.Color.parseColor(onionColorHex)).copy(alpha = 0.3f)
                        drawRect(
                            color = onionColor,
                            topLeft = Offset(left, top),
                            size = Size(cellW, cellH),
                        )
                    }

                    drawRect(
                        color = Color(0xFF1E1E1E),
                        topLeft = Offset(left, top),
                        size = Size(cellW, cellH),
                        style = Stroke(width = 1f),
                    )
                }
            }
        }
    }
}
