package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.Surface
import com.example.data.model.GenerationMode
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class LocalEncodeProgress(
    val stage: String,
    val renderedFrames: Int,
    val totalFrames: Int,
    val progressPercent: Int,
    val estimatedRemainingSeconds: Int?,
    val message: String
)

data class LocalMotionPlan(
    val zoomStart: Float,
    val zoomEnd: Float,
    val panXStart: Float,
    val panXEnd: Float,
    val panYStart: Float,
    val panYEnd: Float,
    val brightnessBias: Float,
    val saturation: Float,
    val tintColor: Int?,
    val tintAlpha: Float,
    val vignetteStrength: Float,
    val label: String
)

/**
 * Genuine on-device H.264/AVC MP4 encoder powered by Android MediaCodec + MediaMuxer.
 *
 * Renders ONLY from real user-provided images (Image-to-Video, First/Last Frame,
 * Reference/Character Storyboard). Zero cloud calls, zero fake neural outputs.
 */
object LocalVideoEncoder {
    private const val TAG = "LocalVideoEncoder"
    private const val MIME_AVC = "video/avc"
    private const val TIMEOUT_USEC = 10_000L
    private const val I_FRAME_INTERVAL_SEC = 1

    fun resolveDimensions(
        resolution: VideoResolution,
        aspectRatio: VideoAspectRatio
    ): Pair<Int, Int> {
        val baseLong = when (resolution) {
            VideoResolution.RES_480P -> 854
            VideoResolution.RES_720P -> 1280
            VideoResolution.RES_1080P -> 1920
            VideoResolution.RES_4K -> 3840
        }
        val baseShort = when (resolution) {
            VideoResolution.RES_480P -> 480
            VideoResolution.RES_720P -> 720
            VideoResolution.RES_1080P -> 1080
            VideoResolution.RES_4K -> 2160
        }
        val (w, h) = when (aspectRatio) {
            VideoAspectRatio.RATIO_16_9 -> baseLong to baseShort
            VideoAspectRatio.RATIO_9_16 -> baseShort to baseLong
            VideoAspectRatio.RATIO_1_1 -> baseShort to baseShort
        }
        // H.264 encoders require even dimensions (multiple of 2; 16 is safest across chipsets).
        val alignedW = ((w + 15) / 16) * 16
        val alignedH = ((h + 15) / 16) * 16
        return alignedW to alignedH
    }

    fun resolveFps(quality: VideoQuality): Int = when (quality) {
        VideoQuality.STANDARD -> 24
        VideoQuality.CINEMATIC -> 24
        VideoQuality.ULTRA -> 30
    }

    fun resolveBitrate(width: Int, height: Int, quality: VideoQuality): Int {
        val pixels = width.toLong() * height.toLong()
        val factor = when (quality) {
            VideoQuality.STANDARD -> 3.0f
            VideoQuality.CINEMATIC -> 4.5f
            VideoQuality.ULTRA -> 6.0f
        }
        return (pixels * factor).roundToInt().coerceIn(1_200_000, 12_000_000)
    }

    fun estimateOutputBytes(
        resolution: VideoResolution,
        aspectRatio: VideoAspectRatio,
        quality: VideoQuality,
        durationSeconds: Int
    ): Long {
        val (w, h) = resolveDimensions(resolution, aspectRatio)
        val bps = resolveBitrate(w, h, quality).toLong()
        return ((bps / 8L) * durationSeconds.coerceAtLeast(1)) + (2L * 1024L * 1024L)
    }

    /**
     * Derives deterministic camera motion & atmospheric color grade from the user's
     * prompt, camera movement field, lighting style, and Cinema Mode lens focal length.
     */
    fun buildMotionPlan(request: VideoGenerationRequest): LocalMotionPlan {
        val combined = listOf(
            request.prompt,
            request.cameraMovement,
            request.lightingStyle,
            request.characterMovement
        ).joinToString(" ").lowercase(Locale.US)

        var zoomStart = 1.04f
        var zoomEnd = 1.14f
        var panXStart = 0f
        var panXEnd = 0f
        var panYStart = 0f
        var panYEnd = 0f
        var motionLabel = "Slow Dolly In"

        when {
            combined.contains("zoom out") || combined.contains("pull back") || combined.contains("dolly out") -> {
                zoomStart = 1.16f; zoomEnd = 1.02f; motionLabel = "Dolly Pull Back"
            }
            combined.contains("pan left") || combined.contains("move left") -> {
                zoomStart = 1.14f; zoomEnd = 1.14f; panXStart = 0.05f; panXEnd = -0.05f; motionLabel = "Cinematic Pan Left"
            }
            combined.contains("pan right") || combined.contains("move right") -> {
                zoomStart = 1.14f; zoomEnd = 1.14f; panXStart = -0.05f; panXEnd = 0.05f; motionLabel = "Cinematic Pan Right"
            }
            combined.contains("tilt up") || combined.contains("crane up") || combined.contains("rise") -> {
                zoomStart = 1.14f; zoomEnd = 1.16f; panYStart = 0.04f; panYEnd = -0.04f; motionLabel = "Crane Rise"
            }
            combined.contains("tilt down") || combined.contains("crane down") -> {
                zoomStart = 1.14f; zoomEnd = 1.16f; panYStart = -0.04f; panYEnd = 0.04f; motionLabel = "Crane Descent"
            }
            combined.contains("static") || combined.contains("locked") || combined.contains("tripod") -> {
                zoomStart = 1.00f; zoomEnd = 1.03f; motionLabel = "Locked Tripod Subtle"
            }
            combined.contains("orbit") || combined.contains("tracking") || combined.contains("drift") -> {
                zoomStart = 1.10f; zoomEnd = 1.17f; panXStart = -0.035f; panXEnd = 0.035f; motionLabel = "Tracking Drift"
            }
        }

        // Cinema Mode focal length influences subtle compression zoom & vignette.
        val lensMm = request.lensMm?.toIntOrNull()
        val lensVignette = when {
            !request.cinemaMode -> 0.16f
            lensMm != null && lensMm >= 85 -> 0.34f
            lensMm != null && lensMm <= 24 -> 0.28f
            else -> 0.26f
        }

        var brightness = 0f
        var saturation = if (request.cinemaMode) 1.08f else 1.0f
        var tintColor: Int? = null
        var tintAlpha = 0f

        when {
            combined.contains("sunset") || combined.contains("golden hour") || combined.contains("warm") -> {
                tintColor = Color.rgb(255, 168, 88); tintAlpha = 0.11f; saturation = 1.12f
            }
            combined.contains("neon") || combined.contains("cyberpunk") || combined.contains("violet") -> {
                tintColor = Color.rgb(122, 82, 255); tintAlpha = 0.12f; saturation = 1.18f
            }
            combined.contains("night") || combined.contains("dark") || combined.contains("moon") -> {
                tintColor = Color.rgb(24, 52, 118); tintAlpha = 0.16f; brightness = -14f
            }
            combined.contains("rain") || combined.contains("storm") || combined.contains("cold") || combined.contains("blue") -> {
                tintColor = Color.rgb(70, 145, 225); tintAlpha = 0.10f; saturation = 0.90f
            }
            combined.contains("black and white") || combined.contains("monochrome") || combined.contains("noir") -> {
                saturation = 0.0f
            }
        }

        return LocalMotionPlan(
            zoomStart = zoomStart,
            zoomEnd = zoomEnd,
            panXStart = panXStart,
            panXEnd = panXEnd,
            panYStart = panYStart,
            panYEnd = panYEnd,
            brightnessBias = brightness,
            saturation = saturation,
            tintColor = tintColor,
            tintAlpha = tintAlpha,
            vignetteStrength = lensVignette,
            label = motionLabel
        )
    }

    /**
     * Decodes a user-selected content/file URI into a bounded RGB Bitmap safely.
     */
    fun decodeScaledBitmap(
        context: Context,
        uriString: String,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
        }
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val maxSide = max(targetWidth, targetHeight) * 2
        var sample = 1
        while ((srcW / sample) > maxSide || (srcH / sample) > maxSide) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        // Scale down oversized bitmaps further so we stay well inside mobile RAM budgets.
        val longEdge = max(decoded.width, decoded.height)
        if (longEdge > maxSide) {
            val scale = maxSide.toFloat() / longEdge.toFloat()
            val nw = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val nh = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(decoded, nw, nh, true)
            if (resized !== decoded) decoded.recycle()
            return resized
        }
        return decoded
    }

    /**
     * Encodes the user's real frames into a genuine H.264/AVC MP4 file on device.
     */
    suspend fun encodeFromSourceImages(
        context: Context,
        request: VideoGenerationRequest,
        sourceUris: List<String>,
        outputFile: File,
        shouldThrottleInitially: Boolean,
        jobId: String = outputFile.nameWithoutExtension,
        onProgress: suspend (LocalEncodeProgress) -> Unit
    ): File {
        require(sourceUris.isNotEmpty()) { "At least one source image is required for local MP4 rendering." }
        require(request.mode != GenerationMode.TEXT_TO_VIDEO) {
            "Pure Text-to-Video neural diffusion cannot run on MediaCodec alone."
        }

        val resources = DeviceResourceMonitor.captureSnapshot(context)
        val safeBudget = MediaTekHardwareProfiler.computeSafeAppMemoryBudget(
            resources.totalRamBytes,
            resources.availableRamBytes
        )
        val renderPlan = CinematicRenderPlanner.createPlan(
            resolution = request.resolution,
            aspectRatio = request.aspectRatio,
            quality = request.quality,
            durationSeconds = request.durationSeconds,
            safeAppMemoryBudgetBytes = safeBudget,
            referenceCount = sourceUris.size
        )
        val width = renderPlan.width
        val height = renderPlan.height
        val fps = renderPlan.fps
        val totalFrames = renderPlan.totalFrames
        val bitrate = resolveBitrate(width, height, request.quality)
        val motionPlan = buildMotionPlan(request)
        val chunkDir = File(File(context.filesDir, "render_chunks"), jobId.replace(Regex("[^a-zA-Z0-9_-]"), "_"))
            .apply { mkdirs() }
        val manifestFile = File(chunkDir, "manifest.json")

        onProgress(
            LocalEncodeProgress(
                stage = "LOADING_FRAMES",
                renderedFrames = 0,
                totalFrames = totalFrames,
                progressPercent = 4,
                estimatedRemainingSeconds = null,
                message = "Loading ${sourceUris.size} frame(s) · ${renderPlan.tileCountY} tiles × ${renderPlan.totalChunks} chunks..."
            )
        )

        val bitmaps = mutableListOf<Bitmap>()
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: Surface? = null
        var muxerStarted = false
        var trackIndex = -1
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")

        try {
            sourceUris.forEach { uriStr ->
                currentCoroutineContext().ensureActive()
                val bmp = decodeScaledBitmap(context, uriStr, width, height)
                    ?: throw IllegalStateException("Could not decode one of the selected images. Pick a valid JPG, PNG, or WEBP image.")
                bitmaps.add(bmp)
            }

            // Extract identity/outfit/lighting tone profile from first reference frame to harmonize shots.
            val consistencyProfile = if (bitmaps.size >= 2 || request.characterLock) {
                CinematicRenderPlanner.extractConsistencyProfile(listOf(bitmaps.first()))
            } else {
                null
            }
            val harmonyPaint = consistencyProfile?.let { profile ->
                Paint().apply {
                    style = Paint.Style.FILL
                    color = CinematicRenderPlanner.computeShotHarmonyColor(profile)
                    alpha = 20 // gentle ~8% palette unification without altering subject likeness
                }
            }

            outputFile.parentFile?.mkdirs()
            if (tempFile.exists()) tempFile.delete()
            writeChunkCheckpoint(manifestFile, jobId, 0, totalFrames, 0, renderPlan.totalChunks, width, height, "STARTED")

            val format = MediaFormat.createVideoFormat(MIME_AVC, width, height).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL_SEC)
            }

            codec = MediaCodec.createEncoderByType(MIME_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            applyColorGrade(paint, motionPlan)
            val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val tintPaint = Paint().apply {
                style = Paint.Style.FILL
                color = motionPlan.tintColor ?: Color.TRANSPARENT
                alpha = (motionPlan.tintAlpha * 255).roundToInt().coerceIn(0, 255)
            }
            val vignettePaint = Paint().apply {
                shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    max(width, height) * 0.72f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((motionPlan.vignetteStrength * 255).roundToInt().coerceIn(0, 180), 0, 0, 0)
                    ),
                    floatArrayOf(0.50f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            val matrix = Matrix()
            val startTimeNs = System.nanoTime()
            var lastEmitMs = 0L
            var throttle = shouldThrottleInitially

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()

                // Periodic thermal & memory protection guard inside the encoding loop.
                if (frameIdx > 0 && frameIdx % 18 == 0) {
                    val live = DeviceResourceMonitor.captureSnapshot(context)
                    if (live.thermalState.mustAbort) {
                        throw IllegalStateException(
                            "Rendering paused to protect your device from overheating (${live.thermalState.label})."
                        )
                    }
                    throttle = live.thermalState.shouldThrottle || live.isPowerSaveMode
                    if (live.totalRamBytes > 0L &&
                        live.availableRamBytes in 1L..DeviceResourceMonitor.MIN_RENDER_AVAILABLE_RAM_BYTES
                    ) {
                        throw IllegalStateException("Rendering stopped because available RAM became critically low.")
                    }
                }

                val t = if (totalFrames > 1) frameIdx.toFloat() / (totalFrames - 1).toFloat() else 0f
                val canvas = lockCanvasSafe(inputSurface)
                try {
                    // Tiled horizontal strip rendering bounds peak GPU/software tile memory per frame.
                    for (tileIdx in 0 until renderPlan.tileCountY) {
                        val top = tileIdx * renderPlan.tileHeightPx
                        val bottom = min(height, top + renderPlan.tileHeightPx)
                        canvas.save()
                        canvas.clipRect(0, top, width, bottom)
                        canvas.drawColor(Color.BLACK)
                        renderFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            bitmaps = bitmaps,
                            mode = request.mode,
                            progress = t,
                            plan = motionPlan,
                            paint = paint,
                            blendPaint = blendPaint,
                            matrix = matrix
                        )
                        if (harmonyPaint != null) {
                            canvas.drawRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat(), harmonyPaint)
                        }
                        if (motionPlan.tintColor != null && motionPlan.tintAlpha > 0f) {
                            canvas.drawRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat(), tintPaint)
                        }
                        if (motionPlan.vignetteStrength > 0f) {
                            canvas.drawRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat(), vignettePaint)
                        }
                        canvas.restore()
                    }
                    // Subtle cinema fade-in and fade-out at ends.
                    val fadeAlpha = when {
                        frameIdx < fps / 4 -> 1f - (frameIdx.toFloat() / (fps / 4f).coerceAtLeast(1f))
                        frameIdx > totalFrames - (fps / 3) -> (frameIdx - (totalFrames - fps / 3)).toFloat() / (fps / 3f).coerceAtLeast(1f)
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    if (fadeAlpha > 0.01f) {
                        canvas.drawColor(Color.argb((fadeAlpha * 210f).roundToInt(), 0, 0, 0))
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                // Drain encoded H.264 buffers into the MP4 muxer.
                val drained = drainEncoder(
                    codec = codec,
                    muxer = muxer,
                    bufferInfo = bufferInfo,
                    endOfStream = false,
                    currentTrackIndex = trackIndex,
                    muxerStarted = muxerStarted
                )
                trackIndex = drained.first
                muxerStarted = drained.second

                // Progressive chunk checkpointing every chunkFrames (1 second of video).
                val doneFrames = frameIdx + 1
                if (doneFrames % renderPlan.chunkFrames == 0 || doneFrames == totalFrames) {
                    val completedChunk = ((doneFrames + renderPlan.chunkFrames - 1) / renderPlan.chunkFrames)
                        .coerceAtMost(renderPlan.totalChunks)
                    writeChunkCheckpoint(
                        manifestFile,
                        jobId,
                        doneFrames,
                        totalFrames,
                        completedChunk,
                        renderPlan.totalChunks,
                        width,
                        height,
                        "IN_PROGRESS"
                    )
                }

                if (throttle) {
                    delay(18L)
                }

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastEmitMs >= 160L || frameIdx == totalFrames - 1) {
                    val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.01)
                    val avgPerFrame = elapsedSec / doneFrames
                    val remainingSec = ((totalFrames - doneFrames) * avgPerFrame).roundToInt().coerceAtLeast(0)
                    val pct = (8 + ((doneFrames * 82) / totalFrames)).coerceIn(8, 92)
                    val stage = if (pct < 76) "RENDERING" else "ENCODING_MP4"
                    val currentChunk = ((doneFrames + renderPlan.chunkFrames - 1) / renderPlan.chunkFrames)
                        .coerceAtMost(renderPlan.totalChunks)
                    val toneNote = consistencyProfile?.suggestedToneLabel?.let { " · $it" }.orEmpty()
                    onProgress(
                        LocalEncodeProgress(
                            stage = stage,
                            renderedFrames = doneFrames,
                            totalFrames = totalFrames,
                            progressPercent = pct,
                            estimatedRemainingSeconds = remainingSec,
                            message = "${motionPlan.label} · Chunk $currentChunk/${renderPlan.totalChunks} · Frame $doneFrames/$totalFrames$toneNote"
                        )
                    )
                    lastEmitMs = nowMs
                }
            }

            onProgress(
                LocalEncodeProgress(
                    stage = "FINALIZING",
                    renderedFrames = totalFrames,
                    totalFrames = totalFrames,
                    progressPercent = 94,
                    estimatedRemainingSeconds = 1,
                    message = "Finalizing H.264 MP4 container..."
                )
            )

            codec.signalEndOfInputStream()
            val finalDrained = drainEncoder(
                codec = codec,
                muxer = muxer,
                bufferInfo = bufferInfo,
                endOfStream = true,
                currentTrackIndex = trackIndex,
                muxerStarted = muxerStarted
            )
            trackIndex = finalDrained.first
            muxerStarted = finalDrained.second

            if (!muxerStarted) {
                throw IllegalStateException("MediaMuxer did not receive an H.264 video track from the encoder.")
            }

            try {
                muxer.stop()
            } finally {
                muxer.release()
                muxer = null
                muxerStarted = false
            }

            if (!tempFile.exists() || tempFile.length() < 1024L) {
                throw IllegalStateException("Encoded MP4 file is empty or corrupted.")
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tempFile.renameTo(outputFile)) {
                tempFile.copyTo(outputFile, overwrite = true)
                tempFile.delete()
            }

            writeChunkCheckpoint(manifestFile, jobId, totalFrames, totalFrames, renderPlan.totalChunks, renderPlan.totalChunks, width, height, "COMPLETED")
            chunkDir.deleteRecursively()

            onProgress(
                LocalEncodeProgress(
                    stage = "COMPLETED",
                    renderedFrames = totalFrames,
                    totalFrames = totalFrames,
                    progressPercent = 100,
                    estimatedRemainingSeconds = 0,
                    message = "MP4 saved locally on device."
                )
            )
            return outputFile
        } catch (ce: CancellationException) {
            tempFile.delete()
            chunkDir.deleteRecursively()
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Local MP4 encode failed", e)
            tempFile.delete()
            writeChunkCheckpoint(manifestFile, jobId, 0, totalFrames, 0, renderPlan.totalChunks, width, height, "FAILED")
            throw e
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                inputSurface?.release()
            } catch (_: Exception) {
            }
            if (muxer != null) {
                try {
                    if (muxerStarted) muxer.stop()
                } catch (_: Exception) {
                }
                try {
                    muxer.release()
                } catch (_: Exception) {
                }
            }
            bitmaps.forEach {
                if (!it.isRecycled) it.recycle()
            }
        }
    }

    private fun writeChunkCheckpoint(
        manifestFile: File,
        jobId: String,
        completedFrames: Int,
        totalFrames: Int,
        completedChunks: Int,
        totalChunks: Int,
        width: Int,
        height: Int,
        status: String
    ) {
        runCatching {
            val json = org.json.JSONObject().apply {
                put("jobId", jobId)
                put("status", status)
                put("completedFrames", completedFrames)
                put("totalFrames", totalFrames)
                put("completedChunks", completedChunks)
                put("totalChunks", totalChunks)
                put("width", width)
                put("height", height)
                put("updatedAtMs", System.currentTimeMillis())
            }
            manifestFile.writeText(json.toString())
        }
    }

    private fun lockCanvasSafe(surface: Surface): Canvas {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { surface.lockHardwareCanvas() }.getOrElse { surface.lockCanvas(null) }
        } else {
            surface.lockCanvas(null)
        }
    }

    private fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmaps: List<Bitmap>,
        mode: GenerationMode,
        progress: Float,
        plan: LocalMotionPlan,
        paint: Paint,
        blendPaint: Paint,
        matrix: Matrix
    ) {
        val eased = smoothStep(progress)
        when {
            mode == GenerationMode.FIRST_LAST_FRAME && bitmaps.size >= 2 -> {
                val first = bitmaps[0]
                val last = bitmaps[1]
                val zoomA = lerp(plan.zoomStart, plan.zoomEnd, eased)
                val zoomB = lerp(plan.zoomEnd, plan.zoomStart, eased)
                val panXA = lerp(plan.panXStart, plan.panXEnd, eased)
                val panXB = -panXA

                paint.alpha = 255
                drawTransformedBitmap(canvas, first, width, height, zoomA, panXA, 0f, paint, matrix)

                val blendAlpha = (eased * 255f).roundToInt().coerceIn(0, 255)
                if (blendAlpha > 0) {
                    blendPaint.colorFilter = paint.colorFilter
                    blendPaint.alpha = blendAlpha
                    drawTransformedBitmap(canvas, last, width, height, zoomB, panXB, 0f, blendPaint, matrix)
                }
            }

            bitmaps.size >= 2 -> {
                // Multi-reference storyboard sequence with smooth cross-dissolve transitions.
                val count = bitmaps.size
                val segment = 1f / count.toFloat()
                val rawIndex = (progress / segment).toInt().coerceIn(0, count - 1)
                val localT = ((progress - rawIndex * segment) / segment).coerceIn(0f, 1f)
                val current = bitmaps[rawIndex]
                val direction = if (rawIndex % 2 == 0) 1f else -1f
                val zoom = lerp(1.04f, 1.13f, smoothStep(localT))
                val panX = direction * lerp(-0.03f, 0.03f, smoothStep(localT))

                paint.alpha = 255
                drawTransformedBitmap(canvas, current, width, height, zoom, panX, 0f, paint, matrix)

                // Cross-dissolve final 28% of each segment into the next reference image.
                if (rawIndex < count - 1 && localT > 0.72f) {
                    val next = bitmaps[rawIndex + 1]
                    val fadeT = smoothStep(((localT - 0.72f) / 0.28f).coerceIn(0f, 1f))
                    blendPaint.colorFilter = paint.colorFilter
                    blendPaint.alpha = (fadeT * 255f).roundToInt().coerceIn(0, 255)
                    drawTransformedBitmap(canvas, next, width, height, 1.04f, -panX * 0.5f, 0f, blendPaint, matrix)
                }
            }

            else -> {
                // Single Image-to-Video cinematic motion with subtle organic breathing drift.
                val source = bitmaps.first()
                val breath = sin(progress * PI.toFloat() * 2f) * 0.006f
                val zoom = lerp(plan.zoomStart, plan.zoomEnd, eased) + breath
                val panX = lerp(plan.panXStart, plan.panXEnd, eased)
                val panY = lerp(plan.panYStart, plan.panYEnd, eased)
                paint.alpha = 255
                drawTransformedBitmap(canvas, source, width, height, zoom, panX, panY, paint, matrix)
            }
        }
    }

    private fun drawTransformedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        canvasW: Int,
        canvasH: Int,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        paint: Paint,
        matrix: Matrix
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val cw = canvasW.toFloat()
        val ch = canvasH.toFloat()

        // Center-crop cover scale multiplied by camera zoom.
        val baseScale = max(cw / bw, ch / bh)
        val finalScale = baseScale * zoom.coerceAtLeast(1.0f)
        val drawW = bw * finalScale
        val drawH = bh * finalScale
        val tx = (cw - drawW) * 0.5f + (panXFraction * cw)
        val ty = (ch - drawH) * 0.5f + (panYFraction * ch)

        matrix.reset()
        matrix.postScale(finalScale, finalScale)
        matrix.postTranslate(tx, ty)
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private fun applyColorGrade(paint: Paint, plan: LocalMotionPlan) {
        val sat = ColorMatrix().apply { setSaturation(plan.saturation) }
        if (plan.brightnessBias != 0f) {
            val b = plan.brightnessBias
            val bright = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, b,
                    0f, 1f, 0f, 0f, b,
                    0f, 0f, 1f, 0f, b,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            sat.postConcat(bright)
        }
        paint.colorFilter = ColorMatrixColorFilter(sat)
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        currentTrackIndex: Int,
        muxerStarted: Boolean
    ): Pair<Int, Boolean> {
        var trackIndex = currentTrackIndex
        var started = muxerStarted
        var spinCount = 0

        while (true) {
            val status = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_USEC)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    spinCount++
                    if (spinCount > 200) break
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (started) {
                        throw IllegalStateException("MediaCodec output format changed twice.")
                    }
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    started = true
                }
                status >= 0 -> {
                    val encodedData = codec.getOutputBuffer(status)
                        ?: throw IllegalStateException("MediaCodec output buffer $status was null.")
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size != 0 && started) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                    }
                    codec.releaseOutputBuffer(status, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
        return trackIndex to started
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun smoothStep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}
