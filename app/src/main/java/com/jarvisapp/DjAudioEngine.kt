package com.jarvisapp

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class DjAudioEngine(private val context: Context, private val onAmplitude: (Float) -> Unit = {}) {
    var isRunning: Boolean = false; private set
    var sampleRate: Int = 44100; private set
    @Volatile var crossfade: Float = 0.5f
    @Volatile var deckAVolume: Float = 1f
    @Volatile var deckBVolume: Float = 1f
    @Volatile var deckAPlaying: Boolean = false
    @Volatile var deckBPlaying: Boolean = false
    @Volatile var deckABpm: Float = 0f
    @Volatile var deckBBpm: Float = 0f
    private var deckA: FloatArray? = null
    private var deckB: FloatArray? = null
    private var posA: Int = 0
    private var posB: Int = 0
    private var track: AudioTrack? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var mixerJob: Job? = null

    suspend fun loadDeckA(file: File) = withContext(Dispatchers.IO) {
        deckA = decodeToPcm(file); posA = 0; deckABpm = estimateBpm(deckA!!, sampleRate)
    }
    suspend fun loadDeckB(file: File) = withContext(Dispatchers.IO) {
        deckB = decodeToPcm(file); posB = 0; deckBBpm = estimateBpm(deckB!!, sampleRate)
    }

    fun start() {
        if (isRunning) return
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufferSize = maxOf(minBuf, 4096) * 2
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val fmt = AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        track = AudioTrack(attrs, fmt, bufferSize, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE)
        track?.play()
        isRunning = true
        mixerJob?.cancel()
        mixerJob = scope.launch {
            val buf = ShortArray(1024)
            while (isActive) {
                val a = deckA; val b = deckB
                val c = crossfade
                val gainA = cos(c * (Math.PI / 2)).toFloat() * deckAVolume
                val gainB = sin(c * (Math.PI / 2)).toFloat() * deckBVolume
                var peak = 0f
                for (i in buf.indices) {
                    var s = 0f
                    if (deckAPlaying && a != null && posA + i < a.size) {
                        val v = a[posA + i] * gainA
                        s += v; if (abs(v) > peak) peak = abs(v)
                    }
                    if (deckBPlaying && b != null && posB + i < b.size) {
                        val v = b[posB + i] * gainB
                        s += v; if (abs(v) > peak) peak = abs(v)
                    }
                    buf[i] = (s.coerceIn(-1f, 1f) * 32767).toInt().toShort()
                }
                if (deckAPlaying) posA += buf.size
                if (deckBPlaying) posB += buf.size
                try { track?.write(buf, 0, buf.size) } catch (_: Exception) {}
                onAmplitude(peak)
                if ((!deckAPlaying || a == null || posA >= a.size) && (!deckBPlaying || b == null || posB >= b.size)) delay(50)
            }
        }
    }

    fun stop() {
        mixerJob?.cancel(); mixerJob = null
        try { track?.stop() } catch (_: Exception) {}
        try { track?.release() } catch (_: Exception) {}
        track = null
        isRunning = false
    }
    fun release() { stop(); scope.cancel(); deckA = null; deckB = null }

    private fun decodeToPcm(file: File): FloatArray {
        try {
            val extractor = MediaExtractor()
            extractor.setDataSource(file.absolutePath)
            var trackIdx = -1; var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) { trackIdx = i; format = f; break }
            }
            if (trackIdx < 0 || format == null) { extractor.release(); return FloatArray(0) }
            extractor.selectTrack(trackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sr = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val ch = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            this.sampleRate = sr
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            val pcm = java.io.ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var eos = false
            while (!eos) {
                val inIdx = codec.dequeueInputBuffer(10000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)
                    if (buf != null) {
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10000)
                if (outIdx >= 0) {
                    val buf = codec.getOutputBuffer(outIdx)
                    if (buf != null && info.size > 0) {
                        val chunk = ByteArray(info.size)
                        buf.position(info.offset); buf.get(chunk)
                        pcm.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) eos = true
                }
            }
            codec.stop(); codec.release(); extractor.release()
            val bytes = pcm.toByteArray()
            val shorts = ShortArray(bytes.size / 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
            val mono = FloatArray(shorts.size / ch)
            for (i in mono.indices) {
                var sum = 0f
                for (c in 0 until ch) sum += shorts[i * ch + c] / 32768f
                mono[i] = sum / ch
            }
            return mono
        } catch (e: Exception) { return FloatArray(0) }
    }

    private fun estimateBpm(pcm: FloatArray, sr: Int): Float {
        if (pcm.isEmpty() || sr == 0) return 0f
        val window = sr / 100
        val energies = ArrayList<Float>()
        var i = 0
        while (i + window < minOf(pcm.size, sr * 30)) {
            var sum = 0f
            for (j in 0 until window) sum += pcm[i + j] * pcm[i + j]
            energies.add(sum / window); i += window
        }
        if (energies.isEmpty()) return 0f
        val avg = energies.average().toFloat()
        var peaks = 0
        for (k in 1 until energies.size) { if (energies[k] > avg * 1.4f && energies[k] > energies[k - 1]) peaks++ }
        val duration = (minOf(pcm.size, sr * 30).toFloat() / sr)
        if (duration <= 0f) return 0f
        return (peaks / duration * 60f).coerceIn(60f, 200f)
    }
}