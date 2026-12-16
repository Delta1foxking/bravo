package com.jarvisapp

import java.io.File

class WhisperBridge {
    private var loadedModel: File? = null
    fun loadWhisperModel(file: File): Boolean { loadedModel = file; return file.exists() && file.length() > 0 }
    fun isReady(): Boolean = loadedModel?.exists() == true
    fun transcribe(audioFile: File): String = ""
    fun release() { loadedModel = null }
}