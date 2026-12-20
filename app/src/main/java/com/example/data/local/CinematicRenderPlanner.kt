package com.example.data.local

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Color/tone signature extracted from a reference image so multi-reference
 * OmniFrame / Character Consistency reels keep consistent exposure & palette.
 */
data class ReferenceConsistencyProfile(
    val averageLuminance: Float,
    val averageRed: Float,
    val averageGreen: Float,
    val averageBlue: Float,
    val warmBias: Float
) {
    val suggestedToneLabel: String
        get() = when {
            warmBias > 0.08f -> "Warm Identity Match"
            warmBias < -0.08f -> "Cool Identity Match"
            averageLuminance < 0.35f -> "Low-Key Noir Match"
            else -> "Balanced Identity Match"
        }
}

/**
 * Memory-efficient tiled decoding/encoding & progressive frame chunking plan
 * tailored for 8 GB unified-RAM mobile devices (e.g., OPPO F27 Pro+ 5G / Mali-G68 MC4).
 */
data class CinematicRenderPlan(
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationSeconds: Int,
    val totalFrames: Int,
    val tileHeightPx: Int,
    val tileCountY: Int,
    val chunkFrames: Int,
    val totalChunks: Int,
    val estimatedPeakWorkingRamBytes: Long,
    val safeAppMemoryBudgetBytes: Long,
    val fitsInMemoryBudget: Boolean,
    val requiresPhysicalDeviceVerification: Boolean,
    val neuralLatentTarget: String,
    val explanation: String
)

object CinematicRenderPlanner {
    private const val BYTES_PER_PIXEL_ARGB = 4L

    fun createPlan(
        resolution: VideoResolution,
        aspectRatio: VideoAspectRatio,
        quality: VideoQuality,
        durationSeconds: Int,
        safeAppMemoryBudgetBytes: Long,
        referenceCount: Int
    ): CinematicRenderPlan {
        val (w, h) = LocalVideoEncoder.resolveDimensions(resolution, aspectRatio)
        val fps = LocalVideoEncoder.resolveFps(quality)
        val safeDuration = durationSeconds.coerceIn(5, 10)
        val totalFrames = fps * safeDuration

        // Choose tile strip height to bound transient per-frame pixel buffers.
        val targetTileHeight = when {
            safeAppMemoryBudgetBytes < 1_024L * 1024L * 1024L -> 120
            resolution == VideoResolution.RES_1080P -> 180
            resolution == VideoResolution.RES_720P -> 240
            else -> 240
        }
        val tileHeight = targetTileHeight.coerceIn(64, h)
        val tileCountY = ceil(h.toDouble() / tileHeight.toDouble()).toInt().coerceAtLeast(1)

        // Save progressive frame checkpoints every 1 second of video.
        val chunkFrames = fps.coerceAtLeast(12)
        val totalChunks = ceil(totalFrames.toDouble() / chunkFrames.toDouble()).toInt().coerceAtLeast(1)

        // Estimate peak heap working set: bounded source bitmaps + 1 reusable tile strip + MediaCodec overhead.
        val maxSourceBitmaps = referenceCount.coerceIn(1, 5)
        val sourceBitmapBytes = (w.toLong() * h.toLong() * BYTES_PER_PIXEL_ARGB) * maxSourceBitmaps
        val tileBufferBytes = w.toLong() * tileHeight.toLong() * BYTES_PER_PIXEL_ARGB * 2L
        val encoderOverheadBytes = 96L * 1024L * 1024L
        val peakWorkingBytes = sourceBitmapBytes + tileBufferBytes + encoderOverheadBytes
        val fits = peakWorkingBytes <= safeAppMemoryBudgetBytes

        val needsPhysicalCheck = resolution == VideoResolution.RES_720P ||
            resolution == VideoResolution.RES_1080P ||
            safeDuration >= 8

        val explanation = buildString {
            append("Tiled strip processing (${w}×${tileHeight}px × $tileCountY strips) ")
            append("with progressive ${chunkFrames}-frame checkpoints ($totalChunks chunks). ")
            if (needsPhysicalCheck) {
                append("Physical OPPO F27 Pro+ 5G testing is required before claiming ${resolution.label}/${safeDuration}s stability.")
            }
        }

        return CinematicRenderPlan(
            width = w,
            height = h,
            fps = fps,
            durationSeconds = safeDuration,
            totalFrames = totalFrames,
            tileHeightPx = tileHeight,
            tileCountY = tileCountY,
            chunkFrames = chunkFrames,
            totalChunks = totalChunks,
            estimatedPeakWorkingRamBytes = peakWorkingBytes,
            safeAppMemoryBudgetBytes = safeAppMemoryBudgetBytes,
            fitsInMemoryBudget = fits,
            requiresPhysicalDeviceVerification = needsPhysicalCheck,
            neuralLatentTarget = "384×256–512×320 tiled latent (native 720p diffusion exceeds 8 GB unified RAM)",
            explanation = explanation
        )
    }

    /**
     * Extracts a lightweight color/exposure profile from reference images (sampled grid, zero OOM risk)
     * to softly harmonize multi-reference frames and preserve outfit/lighting consistency.
     */
    fun extractConsistencyProfile(bitmaps: List<Bitmap>): ReferenceConsistencyProfile? {
        if (bitmaps.isEmpty()) return null
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var samples = 0L

        for (bmp in bitmaps) {
            if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) continue
            val stepX = max(1, bmp.width / 16)
            val stepY = max(1, bmp.height / 16)
            var y = 0
            while (y < bmp.height) {
                var x = 0
                while (x < bmp.width) {
                    val px = bmp.getPixel(x, y)
                    rSum += Color.red(px) / 255.0
                    gSum += Color.green(px) / 255.0
                    bSum += Color.blue(px) / 255.0
                    samples++
                    x += stepX
                }
                y += stepY
            }
        }
        if (samples == 0L) return null
        val avgR = (rSum / samples).toFloat()
        val avgG = (gSum / samples).toFloat()
        val avgB = (bSum / samples).toFloat()
        val lum = (0.299f * avgR) + (0.587f * avgG) + (0.114f * avgB)
        return ReferenceConsistencyProfile(
            averageLuminance = lum,
            averageRed = avgR,
            averageGreen = avgG,
            averageBlue = avgB,
            warmBias = (avgR - avgB).coerceIn(-1f, 1f)
        )
    }

    /**
     * Computes a gentle per-frame tint matching multiplier so separate reference images
     * share a cohesive cinematic color temperature across an OmniFrame sequence.
     */
    fun computeShotHarmonyColor(target: ReferenceConsistencyProfile): Int {
        val r = (target.averageRed * 255f).roundToInt().coerceIn(0, 255)
        val g = (target.averageGreen * 255f).roundToInt().coerceIn(0, 255)
        val b = (target.averageBlue * 255f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
