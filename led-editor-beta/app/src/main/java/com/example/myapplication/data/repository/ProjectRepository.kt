package com.example.myapplication.data.repository

import com.example.myapplication.data.codec.JtCodec
import com.example.myapplication.data.codec.LoadedJt
import com.example.myapplication.data.model.Frame
import java.io.IOException
import java.nio.file.Path

class ProjectRepository {
    @Throws(IOException::class)
    fun saveStatic(path: Path, frame: Frame, width: Int, height: Int) {
        val payload = JtCodec.buildStaticPayload(frame, width, height)
        JtCodec.saveJt(path, payload)
    }

    @Throws(IOException::class)
    fun saveAnimation(path: Path, frames: List<Frame>, width: Int, height: Int, delays: Int) {
        val payload = JtCodec.buildAnimationPayload(frames, width, height, delays)
        JtCodec.saveJt(path, payload)
    }

    @Throws(IOException::class)
    fun load(path: Path): LoadedJt {
        return JtCodec.loadJt(path)
    }
}
