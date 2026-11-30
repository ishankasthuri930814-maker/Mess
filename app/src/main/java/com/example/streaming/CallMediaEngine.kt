package com.example.streaming

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.data.CallAudioChunk
import com.example.util.LiveMediaCodecUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * Handles real-time Group & Private Station Call media:
 * - Clean HD Voice AudioRecord capture (`VOICE_COMMUNICATION` + HW NoiseSuppressor/AEC/AGC + 24kHz ADPCM)
 * - Per-speaker sample-rate-matched AudioTrack playback with boundary smoothing (accurate Hz, zero screech)
 * - Adaptive CameraX ImageAnalysis capture (`lowDataMode` & RTT-aware scaling)
 */
class CallMediaEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val engineGeneration = AtomicLong(0L)
    private var activeCallId: String = ""

    private var audioCaptureJob: Job? = null
    private var remoteAudioJob: Job? = null
    private var audioSeq: Long = 0L

    private var analysisExecutor: ExecutorService? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val isVideoUploading = AtomicBoolean(false)
    private var videoSeq: Long = 0L
    private var lastFrameSentMs: Long = 0L
    @Volatile
    private var lastVideoRttMs: Long = 220L

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _activeSampleRateHz = MutableStateFlow(LiveMediaCodecUtils.HIGH_VOICE_SAMPLE_RATE)
    val activeSampleRateHz: StateFlow<Int> = _activeSampleRateHz.asStateFlow()

    private val _speakingUids = MutableStateFlow<Set<String>>(emptySet())
    val speakingUids: StateFlow<Set<String>> = _speakingUids.asStateFlow()

    private val speakerTracks = ConcurrentHashMap<String, SpeakerTrackHolder>()
    private val trackLock = Any()

    private class SpeakerTrackHolder(
        var track: AudioTrack? = null,
        var sampleRate: Int = 0,
        var lastSeq: Long = 0L
    )

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    fun applySpeakerphone(enabled: Boolean) {
        val am = audioManager ?: return
        try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speakerDevice = am.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speakerDevice != null) {
                        am.setCommunicationDevice(speakerDevice)
                    } else {
                        am.isSpeakerphoneOn = true
                    }
                } else {
                    val earpiece = am.availableCommunicationDevices
                        .firstOrNull {
                            it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ||
                                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                        }
                    if (earpiece != null) {
                        am.setCommunicationDevice(earpiece)
                    } else {
                        am.clearCommunicationDevice()
                    }
                }
            } else {
                am.isSpeakerphoneOn = enabled
            }
        } catch (e: Exception) {
            Log.w(TAG, "Speakerphone routing warning", e)
        }
    }

    @SuppressLint("MissingPermission")
    fun startAudioEngine(
        callId: String,
        myUid: String,
        speakerOn: Boolean,
        isMutedProvider: () -> Boolean,
        onUploadChunk: suspend (slotIndex: Int, seq: Long, adpcmBase64: String, sampleRate: Int, sampleCount: Int) -> Unit,
        remoteChunksFlow: kotlinx.coroutines.flow.Flow<List<CallAudioChunk>>
    ) {
        if (callId.isBlank() || myUid.isBlank()) return
        if (activeCallId == callId && audioCaptureJob?.isActive == true) {
            applySpeakerphone(speakerOn)
            return
        }

        val gen = engineGeneration.incrementAndGet()
        activeCallId = callId
        audioSeq = 0L
        clearSpeakerTracks()
        applySpeakerphone(speakerOn)

        if (hasMicPermission()) {
            audioCaptureJob?.cancel()
            audioCaptureJob = scope.launch(Dispatchers.IO) {
                val sampleRate = LiveMediaCodecUtils.HIGH_VOICE_SAMPLE_RATE
                val chunkSamples = (sampleRate * AUDIO_CHUNK_MS) / 1000
                val minBufBytes = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(chunkSamples * 2)

                var recorder: AudioRecord? = null
                var noiseSuppressor: NoiseSuppressor? = null
                var echoCanceler: AcousticEchoCanceler? = null
                var gainControl: AutomaticGainControl? = null

                try {
                    recorder = AudioRecord(
                        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBufBytes * 3
                    )
                    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                        recorder.release()
                        recorder = AudioRecord(
                            MediaRecorder.AudioSource.MIC,
                            LiveMediaCodecUtils.AUDIO_SAMPLE_RATE,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            minBufBytes * 2
                        )
                    }
                    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                        Log.w(TAG, "Call AudioRecord initialization failed")
                        return@launch
                    }

                    val audioSessionId = recorder.audioSessionId
                    try {
                        if (NoiseSuppressor.isAvailable()) {
                            noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply { enabled = true }
                        }
                    } catch (_: Exception) {}
                    try {
                        if (AcousticEchoCanceler.isAvailable()) {
                            echoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply { enabled = true }
                        }
                    } catch (_: Exception) {}
                    try {
                        if (AutomaticGainControl.isAvailable()) {
                            gainControl = AutomaticGainControl.create(audioSessionId)?.apply { enabled = true }
                        }
                    } catch (_: Exception) {}

                    val activeRate = recorder.sampleRate
                    _activeSampleRateHz.value = activeRate
                    val activeChunkSamples = (activeRate * AUDIO_CHUNK_MS) / 1000
                    recorder.startRecording()
                    val readBuffer = ShortArray(activeChunkSamples)

                    while (isActive && engineGeneration.get() == gen && activeCallId == callId) {
                        var filled = 0
                        while (filled < activeChunkSamples && isActive && engineGeneration.get() == gen) {
                            val r = recorder.read(readBuffer, filled, activeChunkSamples - filled)
                            if (r <= 0) break
                            filled += r
                        }
                        if (filled <= 0) continue

                        if (isMutedProvider()) {
                            _audioLevel.value = 0f
                            delay(40L)
                            continue
                        }

                        val cleanedPcm = LiveMediaCodecUtils.preprocessVoicePcm(readBuffer, filled)
                        val compressed = LiveMediaCodecUtils.encodeImaAdpcm(cleanedPcm, cleanedPcm.size)
                        val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
                        val seq = ++audioSeq
                        val slotIndex = (seq % AUDIO_SLOTS_PER_USER).toInt()
                        try {
                            onUploadChunk(slotIndex, seq, b64, activeRate, cleanedPcm.size)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Call audio capture loop ended", e)
                } finally {
                    try { noiseSuppressor?.release() } catch (_: Exception) {}
                    try { echoCanceler?.release() } catch (_: Exception) {}
                    try { gainControl?.release() } catch (_: Exception) {}
                    try { recorder?.stop() } catch (_: Exception) {}
                    try { recorder?.release() } catch (_: Exception) {}
                }
            }
        }

        remoteAudioJob?.cancel()
        remoteAudioJob = scope.launch(Dispatchers.IO) {
            try {
                remoteChunksFlow.collect { allChunks ->
                    if (!isActive || engineGeneration.get() != gen || activeCallId != callId) return@collect
                    val grouped = allChunks
                        .filter { it.uid.isNotBlank() && it.uid != myUid && it.adpcmBase64.isNotBlank() && it.sampleCount > 0 }
                        .groupBy { it.uid }

                    var maxRemoteLevel = 0f
                    val activeSpeakers = mutableSetOf<String>()

                    for ((speakerUid, speakerChunks) in grouped) {
                        val holder = speakerTracks.getOrPut(speakerUid) { SpeakerTrackHolder() }
                        val newChunks = speakerChunks
                            .filter { it.seq > holder.lastSeq }
                            .sortedBy { it.seq }
                        for (chunk in newChunks) {
                            holder.lastSeq = chunk.seq
                            val rate = LiveMediaCodecUtils.clampAudioSampleRate(chunk.sampleRate)
                            _activeSampleRateHz.value = rate
                            val track = ensureTrackForSpeaker(holder, rate) ?: continue
                            try {
                                val bytes = Base64.decode(chunk.adpcmBase64, Base64.DEFAULT)
                                val decoded = LiveMediaCodecUtils.decodeImaAdpcm(bytes, chunk.sampleCount)
                                if (decoded.isNotEmpty()) {
                                    val smoothed = LiveMediaCodecUtils.smoothPcmChunkBoundaries(decoded)
                                    var peak = 0
                                    val step = (smoothed.size / 48).coerceAtLeast(1)
                                    var i = 0
                                    while (i < smoothed.size) {
                                        val v = abs(smoothed[i].toInt())
                                        if (v > peak) peak = v
                                        i += step
                                    }
                                    val level = (peak / 11_000f).coerceIn(0f, 1f)
                                    if (peak > 420) activeSpeakers.add(speakerUid)
                                    if (level > maxRemoteLevel) maxRemoteLevel = level
                                    track.write(smoothed, 0, smoothed.size)
                                }
                            } catch (_: Exception) {
                            }
                        }
                    }

                    _speakingUids.value = activeSpeakers
                    if (maxRemoteLevel > 0.03f) {
                        _audioLevel.value = maxRemoteLevel
                    } else if (isMutedProvider()) {
                        _audioLevel.value = 0f
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Remote call audio playback stopped", e)
            } finally {
                clearSpeakerTracks()
            }
        }
    }

    private fun ensureTrackForSpeaker(holder: SpeakerTrackHolder, sampleRate: Int): AudioTrack? {
        synchronized(trackLock) {
            val existing = holder.track
            if (existing != null && holder.sampleRate == sampleRate && existing.state == AudioTrack.STATE_INITIALIZED) {
                return existing
            }
            try {
                existing?.pause()
                existing?.flush()
                existing?.release()
            } catch (_: Exception) {
            }

            return try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(sampleRate / 2)
                val newTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf * 4)
                    .build()
                newTrack.play()
                holder.track = newTrack
                holder.sampleRate = sampleRate
                newTrack
            } catch (e: Exception) {
                Log.w(TAG, "Failed creating speaker AudioTrack at ${sampleRate}Hz", e)
                holder.track = null
                holder.sampleRate = 0
                null
            }
        }
    }

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        useFrontCamera: Boolean,
        callId: String,
        isLowDataProvider: () -> Boolean,
        isCameraOnProvider: () -> Boolean,
        onUploadFrame: suspend (jpegBase64: String, width: Int, height: Int, seq: Long) -> Unit
    ) {
        if (!hasCameraPermission() || callId.isBlank()) return
        val expectedGen = engineGeneration.get()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (engineGeneration.get() != expectedGen || activeCallId != callId || !isCameraOnProvider()) {
                return@addListener
            }
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                provider.unbindAll()

                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                val exec = analysisExecutor ?: Executors.newSingleThreadExecutor().also { analysisExecutor = it }
                analysis.setAnalyzer(exec) { image ->
                    try {
                        val now = System.currentTimeMillis()
                        val cfg = LiveMediaCodecUtils.computeAdaptiveVideoProfile(
                            lowDataMode = isLowDataProvider(),
                            rttMs = lastVideoRttMs
                        )
                        if (engineGeneration.get() == expectedGen &&
                            activeCallId == callId &&
                            isCameraOnProvider() &&
                            (now - lastFrameSentMs) >= cfg.frameIntervalMs &&
                            isVideoUploading.compareAndSet(false, true)
                        ) {
                            lastFrameSentMs = now
                            val jpegTriple = LiveMediaCodecUtils.imageProxyToCompactJpeg(
                                image = image,
                                quality = cfg.jpegQuality,
                                maxDimension = cfg.maxDimensionPx
                            )
                            if (jpegTriple != null) {
                                val (bytes, w, h) = jpegTriple
                                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                val seq = ++videoSeq
                                val startedAt = System.currentTimeMillis()
                                scope.launch(Dispatchers.IO) {
                                    try {
                                        onUploadFrame(b64, w, h, seq)
                                    } finally {
                                        lastVideoRttMs = (System.currentTimeMillis() - startedAt).coerceIn(80L, 4000L)
                                        isVideoUploading.set(false)
                                    }
                                }
                            } else {
                                isVideoUploading.set(false)
                            }
                        }
                    } catch (e: Exception) {
                        isVideoUploading.set(false)
                        Log.w(TAG, "Call video analyzer error", e)
                    } finally {
                        image.close()
                    }
                }

                provider.bindToLifecycle(lifecycleOwner, selector, analysis)
            } catch (e: Exception) {
                Log.w(TAG, "Failed binding call CameraX", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun unbindCamera() {
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        isVideoUploading.set(false)
    }

    @Suppress("DEPRECATION")
    fun stopAll() {
        engineGeneration.incrementAndGet()
        activeCallId = ""
        audioCaptureJob?.cancel()
        audioCaptureJob = null
        remoteAudioJob?.cancel()
        remoteAudioJob = null
        unbindCamera()
        clearSpeakerTracks()
        _audioLevel.value = 0f
        _speakingUids.value = emptySet()
        try {
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    am.isSpeakerphoneOn = false
                }
                am.mode = AudioManager.MODE_NORMAL
            }
        } catch (_: Exception) {
        }
    }

    private fun clearSpeakerTracks() {
        synchronized(trackLock) {
            speakerTracks.values.forEach { holder ->
                try {
                    holder.track?.pause()
                    holder.track?.flush()
                    holder.track?.release()
                } catch (_: Exception) {
                }
                holder.track = null
                holder.sampleRate = 0
            }
            speakerTracks.clear()
        }
    }

    companion object {
        private const val TAG = "CallMediaEngine"
        private const val AUDIO_CHUNK_MS = 140
        private const val AUDIO_SLOTS_PER_USER = 6
    }
}
