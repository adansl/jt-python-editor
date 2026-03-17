package com.example.myapplication.data.codec

import com.example.myapplication.data.model.ColorPalette
import com.example.myapplication.data.model.EditorMode
import com.example.myapplication.data.model.Frame
import com.example.myapplication.data.model.emptyFrame
import com.example.myapplication.data.model.normalizeColor
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

data class LoadedJt(
    val mode: EditorMode,
    val width: Int,
    val height: Int,
    val frames: List<Frame>,
    val delays: Int,
)

object JtCodec {
    private val gson = Gson()

    private fun groupsPerFrame(width: Int, height: Int): Int = width * ((height + 7) / 8)

    fun encodeFramesV2(frames: List<Frame>, width: Int, height: Int): List<Int> {
        val redData = mutableListOf<Int>()
        val greenData = mutableListOf<Int>()
        val blueData = mutableListOf<Int>()

        for (frame in frames) {
            for (col in 0 until width) {
                var rowGroup = 0
                while (rowGroup < height) {
                    var redByte = 0
                    var greenByte = 0
                    var blueByte = 0

                    for (bit in 0 until 8) {
                        val row = rowGroup + bit
                        if (row >= height) {
                            break
                        }

                        val color = normalizeColor(frame[row][col])
                        val bgrBits = ColorPalette.reverseColorMap[color] ?: "000"

                        if (bgrBits[2] == '1') {
                            redByte = redByte or (1 shl (7 - bit))
                        }
                        if (bgrBits[1] == '1') {
                            greenByte = greenByte or (1 shl (7 - bit))
                        }
                        if (bgrBits[0] == '1') {
                            blueByte = blueByte or (1 shl (7 - bit))
                        }
                    }

                    redData.add(redByte)
                    greenData.add(greenByte)
                    blueData.add(blueByte)
                    rowGroup += 8
                }
            }
        }

        return buildList(redData.size + greenData.size + blueData.size) {
            addAll(redData)
            addAll(greenData)
            addAll(blueData)
        }
    }

    fun decodeFramesV2(binaryData: List<Int>, width: Int, height: Int, frameNum: Int): List<Frame> {
        val groups = groupsPerFrame(width, height)
        val expected = frameNum * groups * 3
        require(binaryData.size == expected) {
            "Invalid binary data length. Expected $expected, got ${binaryData.size}"
        }

        val redData = binaryData.subList(0, frameNum * groups)
        val greenData = binaryData.subList(frameNum * groups, frameNum * groups * 2)
        val blueData = binaryData.subList(frameNum * groups * 2, binaryData.size)

        val frames = mutableListOf<Frame>()

        for (frameIdx in 0 until frameNum) {
            val frame = emptyFrame(height, width, "#000000")
            var groupIdx = 0

            for (col in 0 until width) {
                var rowGroup = 0
                while (rowGroup < height) {
                    val redByte = redData[frameIdx * groups + groupIdx]
                    val greenByte = greenData[frameIdx * groups + groupIdx]
                    val blueByte = blueData[frameIdx * groups + groupIdx]

                    for (bit in 0 until 8) {
                        val row = rowGroup + bit
                        if (row >= height) {
                            break
                        }

                        val mask = 1 shl (7 - bit)
                        val red = if ((redByte and mask) != 0) 1 else 0
                        val green = if ((greenByte and mask) != 0) 1 else 0
                        val blue = if ((blueByte and mask) != 0) 1 else 0
                        val bgrBits = "$blue$green$red"
                        frame[row][col] = ColorPalette.colorMap[bgrBits] ?: "#000000"
                    }

                    groupIdx += 1
                    rowGroup += 8
                }
            }

            frames.add(frame)
        }

        return frames
    }

    fun buildStaticPayload(frame: Frame, width: Int, height: Int): JsonArray {
        val data = JsonObject().apply {
            addProperty("speed", 255)
            addProperty("mode", 1)
            addProperty("pixelHeight", height)
            addProperty("stayTime", 3)
            add("graffitiData", toJsonArray(encodeFramesV2(listOf(frame), width, height)))
            addProperty("pixelWidth", width)
            addProperty("graffitiType", 1)
        }

        val root = JsonObject().apply {
            addProperty("dataType", 1)
            add("data", data)
        }

        return JsonArray().apply { add(root) }
    }

    fun buildAnimationPayload(frames: List<Frame>, width: Int, height: Int, delays: Int): JsonArray {
        val data = JsonObject().apply {
            addProperty("pixelWidth", width)
            add("aniData", toJsonArray(encodeFramesV2(frames, width, height)))
            addProperty("frameNum", frames.size)
            addProperty("delays", delays)
            addProperty("aniType", 1)
            addProperty("pixelHeight", height)
        }

        val root = JsonObject().apply {
            addProperty("dataType", 0)
            add("data", data)
        }

        return JsonArray().apply { add(root) }
    }

    fun staticPayloadJson(frame: Frame, width: Int, height: Int): String {
        return gson.toJson(buildStaticPayload(frame, width, height))
    }

    fun animationPayloadJson(frames: List<Frame>, width: Int, height: Int, delays: Int): String {
        return gson.toJson(buildAnimationPayload(frames, width, height, delays))
    }

    @Throws(IOException::class)
    fun saveJt(path: Path, payload: JsonArray) {
        val parent = path.parent
        if (parent != null) {
            Files.createDirectories(parent)
        }
        Files.writeString(path, gson.toJson(payload), StandardCharsets.UTF_8)
    }

    @Throws(IOException::class)
    fun loadJt(path: Path): LoadedJt {
        val raw = Files.readString(path, StandardCharsets.UTF_8)
        return loadFromRaw(raw)
    }

    fun loadFromRaw(raw: String): LoadedJt {
        val data = JsonParser.parseString(raw).asJsonArray
        require(data.size() > 0) { "Invalid JT payload structure" }

        val root = data[0].asJsonObject
        val dataType = root["dataType"].asInt
        val body = root["data"].asJsonObject

        val width = body["pixelWidth"].asInt
        val height = body["pixelHeight"].asInt

        if (dataType == 1) {
            val graffitiData = body["graffitiData"].asJsonArray.toIntList()
            val frames = decodeFramesV2(graffitiData, width, height, 1)
            return LoadedJt(EditorMode.STATIC, width, height, frames, 250)
        }

        if (dataType == 0) {
            val frameNum = body["frameNum"].asInt
            val delays = if (body.has("delays")) body["delays"].asInt else 250
            val aniData = body["aniData"].asJsonArray.toIntList()
            val frames = decodeFramesV2(aniData, width, height, frameNum)
            return LoadedJt(EditorMode.ANIMATION, width, height, frames, delays)
        }

        throw IllegalArgumentException("Unsupported dataType: $dataType")
    }

    private fun toJsonArray(values: List<Int>): JsonArray {
        val array = JsonArray(values.size)
        values.forEach { array.add(it) }
        return array
    }

    private fun JsonArray.toIntList(): List<Int> {
        val values = ArrayList<Int>(size())
        for (i in 0 until size()) {
            values.add(get(i).asInt)
        }
        return values
    }
}
