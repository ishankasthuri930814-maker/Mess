package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

data class LiveMonitorCapability(
    val canStreamVideo: Boolean,
    val canStreamAudio: Boolean
) {
    val canStreamAny: Boolean get() = canStreamVideo || canStreamAudio

    fun describeModeSinhala(): String = when {
        canStreamVideo && canStreamAudio -> "සජීවී වීඩියෝ + ශ්‍රව්‍ය (Video & Audio)"
        canStreamVideo -> "සජීවී වීඩියෝ පමණි (Mic අවසර නැත)"
        canStreamAudio -> "සජීවී ශ්‍රව්‍ය පමණි (Camera අවසර නැත)"
        else -> "කැමරා / මයික්‍රොෆෝන අවසර ලබාදී නැත"
    }
}

data class StandbyForegroundPlan(
    val shouldRunStandby: Boolean,
    val useCameraType: Boolean,
    val useMicrophoneType: Boolean
) {
    val canEnterForeground: Boolean get() = shouldRunStandby && (useCameraType || useMicrophoneType)
}

data class AdaptiveVideoConfig(
    val maxDimensionPx: Int,
    val jpegQuality: Int,
    val frameIntervalMs: Long
)

object LiveMediaCodecUtils {

    const val AUDIO_SAMPLE_RATE = 16_000
    const val HIGH_VOICE_SAMPLE_RATE = 24_000
    private const val MAX_VIDEO_DIMENSION = 480

    fun clampAudioSampleRate(hz: Int): Int = hz.coerceIn(8_000, 48_000)

    fun computeAdaptiveVideoProfile(lowDataMode: Boolean, rttMs: Long): AdaptiveVideoConfig {
        return if (lowDataMode) {
            when {
                rttMs > 1_800L -> AdaptiveVideoConfig(maxDimensionPx = 320, jpegQuality = 38, frameIntervalMs = 620L)
                rttMs > 900L -> AdaptiveVideoConfig(maxDimensionPx = 360, jpegQuality = 40, frameIntervalMs = 500L)
                else -> AdaptiveVideoConfig(maxDimensionPx = 384, jpegQuality = 44, frameIntervalMs = 380L)
            }
        } else {
            when {
                rttMs > 1_800L -> AdaptiveVideoConfig(maxDimensionPx = 384, jpegQuality = 42, frameIntervalMs = 380L)
                rttMs > 900L -> AdaptiveVideoConfig(maxDimensionPx = 440, jpegQuality = 46, frameIntervalMs = 280L)
                else -> AdaptiveVideoConfig(maxDimensionPx = 480, jpegQuality = 52, frameIntervalMs = 220L)
            }
        }
    }

    fun resolveMonitorCapability(
        isOnDuty: Boolean,
        hasCameraPermission: Boolean,
        hasMicPermission: Boolean,
        requireOnDuty: Boolean = false
    ): LiveMonitorCapability {
        if (requireOnDuty && !isOnDuty) {
            return LiveMonitorCapability(canStreamVideo = false, canStreamAudio = false)
        }
        return LiveMonitorCapability(
            canStreamVideo = hasCameraPermission,
            canStreamAudio = hasMicPermission
        )
    }

    fun resolveStandbyForegroundPlan(
        role: String,
        status: String,
        isOnDuty: Boolean,
        hasCameraPermission: Boolean,
        hasMicPermission: Boolean
    ): StandbyForegroundPlan {
        val eligibleMember = (role == "OFFICER" || role == "ADMIN_BRANCH") && status == "APPROVED"
        if (!eligibleMember) {
            return StandbyForegroundPlan(
                shouldRunStandby = false,
                useCameraType = false,
                useMicrophoneType = false
            )
        }
        val canStandby = hasCameraPermission || hasMicPermission
        return StandbyForegroundPlan(
            shouldRunStandby = canStandby,
            useCameraType = hasCameraPermission,
            useMicrophoneType = hasMicPermission
        )
    }

    /**
     * Converts a CameraX YUV_420_888 ImageProxy to a compact rotated JPEG ByteArray.
     * Supports adaptive scaling while keeping edges clear even on low mobile data.
     */
    fun imageProxyToCompactJpeg(
        image: ImageProxy,
        quality: Int = 48,
        maxDimension: Int = MAX_VIDEO_DIMENSION
    ): Triple<ByteArray, Int, Int>? {
        val nv21 = yuv420888ToNv21(image) ?: return null
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val rawJpegOut = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 76, rawJpegOut)
        val rawBytes = rawJpegOut.toByteArray()

        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
        return try {
            val rotation = image.imageInfo.rotationDegrees.toFloat()
            val targetMax = maxDimension.coerceIn(240, 640)
            val maxSide = max(decoded.width, decoded.height).coerceAtLeast(1)
            val scale = if (maxSide > targetMax) {
                targetMax.toFloat() / maxSide.toFloat()
            } else {
                1f
            }
            val finalBitmap = if (rotation != 0f || scale != 1f) {
                val matrix = Matrix().apply {
                    if (scale != 1f) postScale(scale, scale)
                    if (rotation != 0f) postRotate(rotation)
                }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }
            val out = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(28, 85), out)
            val w = finalBitmap.width
            val h = finalBitmap.height
            if (finalBitmap !== decoded) {
                finalBitmap.recycle()
            }
            Triple(out.toByteArray(), w, h)
        } finally {
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    private fun yuv420888ToNv21(image: ImageProxy): ByteArray? {
        if (image.planes.size < 3) return null
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 4
        val nv21 = ByteArray(ySize + uvSize * 2)

        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val yRowStride = image.planes[0].rowStride
        var pos = 0
        if (image.planes[0].pixelStride == 1) {
            if (yRowStride == width) {
                yBuffer.position(0)
                yBuffer.get(nv21, 0, ySize)
                pos += ySize
            } else {
                var yRowOffset = 0
                for (row in 0 until height) {
                    yBuffer.position(yRowOffset)
                    yBuffer.get(nv21, pos, width)
                    pos += width
                    yRowOffset += yRowStride
                }
            }
        } else {
            return null
        }

        val uRowStride = image.planes[1].rowStride
        val uPixelStride = image.planes[1].pixelStride
        val vRowStride = image.planes[2].rowStride
        val vPixelStride = image.planes[2].pixelStride
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        for (row in 0 until chromaHeight) {
            for (col in 0 until chromaWidth) {
                val vIdx = row * vRowStride + col * vPixelStride
                val uIdx = row * uRowStride + col * uPixelStride
                nv21[pos++] = vBuffer.get(vIdx)
                nv21[pos++] = uBuffer.get(uIdx)
            }
        }
        return nv21
    }

    /**
     * Cleans raw microphone PCM before compression:
     * 1. Removes DC bias offset
     * 2. Applies a gentle ~80 Hz high-pass filter to reduce wind / handling rumble
     * 3. Applies a soft noise gate & peak soft-limiter to prevent harsh clipping
     * 4. Applies a cosine taper on chunk boundaries to avoid inter-chunk clicks/pops
     */
    fun preprocessVoicePcm(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        fadeSamples: Int = 48
    ): ShortArray {
        val count = sampleCount.coerceIn(0, samples.size)
        if (count == 0) return ShortArray(0)

        var sum = 0L
        for (i in 0 until count) {
            sum += samples[i].toLong()
        }
        val dcMean = (sum / count).toFloat()

        val cleaned = ShortArray(count)
        var prevX = 0f
        var prevY = 0f
        val hpAlpha = 0.968f
        val noiseFloor = 135f
        val taper = fadeSamples.coerceAtMost(count / 4).coerceAtLeast(0)

        for (i in 0 until count) {
            val centered = samples[i].toFloat() - dcMean
            val hp = hpAlpha * (prevY + centered - prevX)
            prevX = centered
            prevY = hp

            // Smooth noise gate to soften background hiss
            val absV = abs(hp)
            var gated = if (absV < noiseFloor) {
                hp * (absV / noiseFloor) * 0.25f
            } else {
                hp
            }

            // Soft knee compression near full scale to avoid harsh crackle
            if (gated > 26_000f) {
                gated = 26_000f + (gated - 26_000f) * 0.35f
            } else if (gated < -26_000f) {
                gated = -26_000f + (gated + 26_000f) * 0.35f
            }

            val env = when {
                taper > 0 && i < taper -> {
                    (0.5 * (1.0 - cos(PI * i.toDouble() / taper.toDouble()))).toFloat()
                }
                taper > 0 && i >= count - taper -> {
                    val rem = (count - 1 - i).coerceAtLeast(0)
                    (0.5 * (1.0 - cos(PI * rem.toDouble() / taper.toDouble()))).toFloat()
                }
                else -> 1f
            }

            cleaned[i] = (gated * env).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return cleaned
    }

    /**
     * Smooths decoded ADPCM audio chunk transitions to eliminate boundary ticks and quantization harshness.
     */
    fun smoothPcmChunkBoundaries(
        samples: ShortArray,
        fadeSamples: Int = 36
    ): ShortArray {
        val count = samples.size
        if (count < 4) return samples.copyOf()
        val out = ShortArray(count)
        out[0] = samples[0]
        for (i in 1 until count - 1) {
            // Light 3-tap voice smoothing (0.12 - 0.76 - 0.12) preserves speech clarity while softening ADPCM hiss
            val v = (samples[i - 1] * 0.12f) + (samples[i] * 0.76f) + (samples[i + 1] * 0.12f)
            out[i] = v.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        out[count - 1] = samples[count - 1]

        val taper = fadeSamples.coerceAtMost(count / 4).coerceAtLeast(0)
        if (taper > 0) {
            for (i in 0 until taper) {
                val envIn = (0.5 * (1.0 - cos(PI * (i + 1).toDouble() / taper.toDouble()))).toFloat()
                out[i] = (out[i] * envIn).roundToInt().coerceIn(-32767, 32767).toShort()
                val tailIdx = count - 1 - i
                out[tailIdx] = (out[tailIdx] * envIn).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return out
    }

    // --- Pure-Kotlin 4-bit IMA-ADPCM Audio Codec (4:1 ratio, 16-bit mono PCM) ---

    private val INDEX_TABLE = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8,
        -1, -1, -1, -1, 2, 4, 6, 8
    )

    private val STEP_TABLE = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17,
        19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
        50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
        130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
        337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
        876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358,
        5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    )

    fun encodeImaAdpcm(pcmSamples: ShortArray, sampleCount: Int = pcmSamples.size): ByteArray {
        val count = sampleCount.coerceIn(0, pcmSamples.size)
        if (count == 0) return ByteArray(4)
        var predictor = pcmSamples[0].toInt()
        var stepIndex = 0
        val payloadBytes = (count + 1) / 2
        val out = ByteArray(4 + payloadBytes)
        out[0] = (predictor and 0xFF).toByte()
        out[1] = ((predictor shr 8) and 0xFF).toByte()
        out[2] = stepIndex.toByte()
        out[3] = 0

        var outPos = 4
        var lowNibble = true
        var currentByte = 0

        for (i in 0 until count) {
            val sample = pcmSamples[i].toInt()
            var diff = sample - predictor
            var code = 0
            if (diff < 0) {
                code = 8
                diff = -diff
            }
            val step = STEP_TABLE[stepIndex]
            var delta = step shr 3
            if (diff >= step) {
                code = code or 4
                diff -= step
                delta += step
            }
            val step2 = step shr 1
            if (diff >= step2) {
                code = code or 2
                diff -= step2
                delta += step2
            }
            val step4 = step shr 2
            if (diff >= step4) {
                code = code or 1
                delta += step4
            }
            predictor = if ((code and 8) != 0) predictor - delta else predictor + delta
            predictor = predictor.coerceIn(-32768, 32767)
            stepIndex = (stepIndex + INDEX_TABLE[code]).coerceIn(0, 88)

            if (lowNibble) {
                currentByte = code and 0x0F
                lowNibble = false
            } else {
                out[outPos++] = (currentByte or ((code and 0x0F) shl 4)).toByte()
                lowNibble = true
            }
        }
        if (!lowNibble && outPos < out.size) {
            out[outPos] = currentByte.toByte()
        }
        return out
    }

    fun decodeImaAdpcm(adpcmBytes: ByteArray, sampleCount: Int): ShortArray {
        if (adpcmBytes.size < 4 || sampleCount <= 0) return ShortArray(0)
        val maxPossible = (adpcmBytes.size - 4) * 2
        val count = sampleCount.coerceAtMost(maxPossible)
        var predictor = ((adpcmBytes[0].toInt() and 0xFF) or (adpcmBytes[1].toInt() shl 8)).toShort().toInt()
        var stepIndex = (adpcmBytes[2].toInt() and 0xFF).coerceIn(0, 88)
        val out = ShortArray(count)

        for (i in 0 until count) {
            val byteVal = adpcmBytes[4 + (i / 2)].toInt() and 0xFF
            val code = if ((i and 1) == 0) (byteVal and 0x0F) else ((byteVal shr 4) and 0x0F)
            val step = STEP_TABLE[stepIndex]
            var delta = step shr 3
            if ((code and 4) != 0) delta += step
            if ((code and 2) != 0) delta += step shr 1
            if ((code and 1) != 0) delta += step shr 2
            predictor = if ((code and 8) != 0) predictor - delta else predictor + delta
            predictor = predictor.coerceIn(-32768, 32767)
            stepIndex = (stepIndex + INDEX_TABLE[code]).coerceIn(0, 88)
            out[i] = predictor.toShort()
        }
        return out
    }
}
