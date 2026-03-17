package com.example.myapplication

import com.example.myapplication.data.codec.JtCodec
import com.example.myapplication.data.model.EditorMode
import com.example.myapplication.data.model.emptyFrame
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class JtCodecTest {
    @Test
    fun encodeDecodeRoundTripSingleFrame() {
        val frame = emptyFrame(height = 16, width = 64, color = "#000000")
        frame[0][0] = "#FF0000"
        frame[1][1] = "#00FF00"
        frame[2][2] = "#0000FF"
        frame[3][3] = "#FFFFFF"

        val encoded = JtCodec.encodeFramesV2(listOf(frame), width = 64, height = 16)
        val decoded = JtCodec.decodeFramesV2(encoded, width = 64, height = 16, frameNum = 1)

        assertEquals(frame, decoded[0])
    }

    @Test
    fun saveAndLoadAnimationPayload() {
        val frame1 = emptyFrame(height = 16, width = 64, color = "#000000")
        val frame2 = emptyFrame(height = 16, width = 64, color = "#000000")
        frame1[0][0] = "#FFFFFF"
        frame2[15][63] = "#00FFFF"

        val payload = JtCodec.buildAnimationPayload(
            frames = listOf(frame1, frame2),
            width = 64,
            height = 16,
            delays = 333,
        )

        val tempFile = Files.createTempFile("jt_codec_test", ".jt")
        try {
            JtCodec.saveJt(tempFile, payload)
            val loaded = JtCodec.loadJt(tempFile)

            assertEquals(EditorMode.ANIMATION, loaded.mode)
            assertEquals(64, loaded.width)
            assertEquals(16, loaded.height)
            assertEquals(333, loaded.delays)
            assertEquals(2, loaded.frames.size)
            assertEquals("#FFFFFF", loaded.frames[0][0][0])
            assertEquals("#00FFFF", loaded.frames[1][15][63])
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }
}
