package com.example.data.repository

import android.content.Context
import com.example.data.model.GenerationMode
import com.example.data.model.JobStatus
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoCreation
import com.example.data.model.VideoGenerationJob
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * Isolated local-only project & job store for Anonymous Guest Mode.
 * Data is partitioned strictly by `guestId` and never mixed with
 * authenticated Firebase Firestore user collections.
 */
class GuestProjectStore(
    private val context: Context,
    private val guestId: String
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val creationsKey = "creations_$guestId"
    private val jobsKey = "jobs_$guestId"

    private val _creations = MutableStateFlow(readCreations())
    val creations: StateFlow<List<VideoCreation>> = _creations.asStateFlow()

    private val _jobs = MutableStateFlow(readJobs())
    val jobs: StateFlow<List<VideoGenerationJob>> = _jobs.asStateFlow()

    fun saveCreation(creation: VideoCreation): VideoCreation {
        val saved = creation.copy(
            id = creation.id.ifBlank { "gcr_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
            userId = guestId,
            createdAt = creation.createdAt ?: Timestamp(Date()),
            updatedAt = Timestamp(Date())
        )
        val updated = (listOf(saved) + _creations.value.filterNot { it.id == saved.id })
            .take(MAX_STORED_ITEMS)
        writeCreations(updated)
        _creations.value = updated
        return saved
    }

    fun deleteCreation(creation: VideoCreation) {
        val updated = _creations.value.filterNot { it.id == creation.id }
        writeCreations(updated)
        _creations.value = updated
        if (creation.localFileName.isNotBlank()) {
            val root = File(context.filesDir, "videos").canonicalFile
            val localFile = File(root, creation.localFileName).canonicalFile
            if (localFile.path.startsWith(root.path + File.separator) && localFile.exists()) {
                localFile.delete()
            }
        }
    }

    fun upsertJob(job: VideoGenerationJob): VideoGenerationJob {
        val saved = job.copy(
            id = job.id.ifBlank { "gjob_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
            userId = guestId,
            createdAt = job.createdAt ?: Timestamp(Date()),
            updatedAt = Timestamp(Date())
        )
        val updated = (listOf(saved) + _jobs.value.filterNot { it.id == saved.id })
            .take(MAX_STORED_ITEMS)
        writeJobs(updated)
        _jobs.value = updated
        return saved
    }

    fun clearAfterMigration() {
        prefs.edit()
            .remove(creationsKey)
            .remove(jobsKey)
            .apply()
        _creations.value = emptyList()
        _jobs.value = emptyList()
    }

    fun snapshotCreations(): List<VideoCreation> = _creations.value

    fun snapshotJobs(): List<VideoGenerationJob> = _jobs.value

    private fun readCreations(): List<VideoCreation> {
        val raw = prefs.getString(creationsKey, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val createdMs = o.optLong("createdAtMs", 0L)
                    add(
                        VideoCreation(
                            id = o.optString("id", ""),
                            userId = guestId,
                            title = o.optString("title", ""),
                            prompt = o.optString("prompt", ""),
                            negativePrompt = o.optString("negativePrompt", ""),
                            mode = o.optString("mode", GenerationMode.TEXT_TO_VIDEO.name),
                            durationSeconds = o.optLong("durationSeconds", 8L),
                            aspectRatio = o.optString("aspectRatio", VideoAspectRatio.RATIO_16_9.label),
                            resolution = o.optString("resolution", VideoResolution.RES_720P.label),
                            quality = o.optString("quality", VideoQuality.CINEMATIC.name),
                            engineName = o.optString("engineName", "Lufash 1.0"),
                            videoUrl = o.optString("videoUrl", ""),
                            localFileName = o.optString("localFileName", ""),
                            thumbnailUrl = o.optString("thumbnailUrl", ""),
                            cameraMovement = o.optString("cameraMovement", ""),
                            lightingStyle = o.optString("lightingStyle", ""),
                            createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeCreations(items: List<VideoCreation>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("prompt", item.prompt)
                put("negativePrompt", item.negativePrompt)
                put("mode", item.mode)
                put("durationSeconds", item.durationSeconds)
                put("aspectRatio", item.aspectRatio)
                put("resolution", item.resolution)
                put("quality", item.quality)
                put("engineName", item.engineName)
                put("videoUrl", item.videoUrl)
                put("localFileName", item.localFileName)
                put("thumbnailUrl", item.thumbnailUrl)
                put("cameraMovement", item.cameraMovement)
                put("lightingStyle", item.lightingStyle)
                put("createdAtMs", item.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString(creationsKey, arr.toString()).apply()
    }

    private fun readJobs(): List<VideoGenerationJob> {
        val raw = prefs.getString(jobsKey, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val createdMs = o.optLong("createdAtMs", 0L)
                    add(
                        VideoGenerationJob(
                            id = o.optString("id", ""),
                            userId = guestId,
                            mode = o.optString("mode", GenerationMode.TEXT_TO_VIDEO.name),
                            prompt = o.optString("prompt", ""),
                            durationSeconds = o.optLong("durationSeconds", 8L),
                            aspectRatio = o.optString("aspectRatio", VideoAspectRatio.RATIO_16_9.label),
                            resolution = o.optString("resolution", VideoResolution.RES_720P.label),
                            quality = o.optString("quality", VideoQuality.CINEMATIC.name),
                            engineName = o.optString("engineName", "Lufash 1.0"),
                            status = o.optString("status", JobStatus.WAITING.name),
                            progress = o.optLong("progress", 0L),
                            operationName = o.optString("operationName", ""),
                            videoUrl = o.optString("videoUrl", ""),
                            errorMessage = o.optString("errorMessage", ""),
                            createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeJobs(items: List<VideoGenerationJob>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("mode", item.mode)
                put("prompt", item.prompt)
                put("durationSeconds", item.durationSeconds)
                put("aspectRatio", item.aspectRatio)
                put("resolution", item.resolution)
                put("quality", item.quality)
                put("engineName", item.engineName)
                put("status", item.status)
                put("progress", item.progress)
                put("operationName", item.operationName)
                put("videoUrl", item.videoUrl)
                put("errorMessage", item.errorMessage)
                put("createdAtMs", item.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString(jobsKey, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "lufash_guest_projects"
        private const val MAX_STORED_ITEMS = 50
    }
}
