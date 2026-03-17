package com.example.myapplication

import com.example.myapplication.data.model.FrameOps
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameOpsTest {
    @Test
    fun shiftLeftWrapsRow() {
        val frame = mutableListOf(
            mutableListOf("A", "B", "C"),
            mutableListOf("D", "E", "F"),
        )

        FrameOps.shiftLeft(frame)

        assertEquals(listOf("B", "C", "A"), frame[0])
        assertEquals(listOf("E", "F", "D"), frame[1])
    }

    @Test
    fun shiftUpWrapsRows() {
        val frame = mutableListOf(
            mutableListOf("A", "B"),
            mutableListOf("C", "D"),
            mutableListOf("E", "F"),
        )

        FrameOps.shiftUp(frame)

        assertEquals(listOf("C", "D"), frame[0])
        assertEquals(listOf("E", "F"), frame[1])
        assertEquals(listOf("A", "B"), frame[2])
    }

    @Test
    fun swapBlackPixelsSwapsOnlyBlackAndSelected() {
        val frame = mutableListOf(
            mutableListOf("#000000", "#FFFFFF", "#FF0000"),
            mutableListOf("#000000", "#FF0000", "#000000"),
        )

        FrameOps.swapBlackPixels(frame, "#FF0000")

        assertEquals(listOf("#FF0000", "#FFFFFF", "#000000"), frame[0])
        assertEquals(listOf("#FF0000", "#000000", "#FF0000"), frame[1])
    }
}
