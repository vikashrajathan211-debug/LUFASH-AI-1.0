package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.R
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.JobStatus
import com.example.data.model.VideoCreation
import com.example.data.model.VideoGenerationJob
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

class CreationsRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required before accessing cloud creations.")

    fun observeCreations(userId: String): Flow<List<VideoCreation>> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        val path = "users/$uid/creations"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("creations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoCreation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeJobs(userId: String): Flow<List<VideoGenerationJob>> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        val path = "users/$uid/jobs"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("jobs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoGenerationJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createJob(job: VideoGenerationJob): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/jobs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("jobs").document()
            docPath = docRef.path
            val safeStatus = when (JobStatus.safeValueOf(job.status)) {
                JobStatus.WAITING, JobStatus.QUEUED, JobStatus.PROCESSING -> job.status
                else -> JobStatus.WAITING.name
            }
            val payload = job.copy(
                userId = uid,
                status = safeStatus,
                progress = job.progress.coerceIn(0L, 100L)
            ).toCreateMap()
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateJobStatus(
        jobId: String,
        status: JobStatus,
        progress: Int,
        operationName: String? = null,
        videoUrl: String? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/jobs/$jobId"
        return try {
            val uid = requireUserId()
            require(jobId.isNotBlank()) { "Job ID required" }
            val docRef = db.collection("users").document(uid).collection("jobs").document(jobId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "progress" to progress.coerceIn(0, 100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (operationName != null) updates["operationName"] = operationName.take(300)
            if (videoUrl != null) updates["videoUrl"] = videoUrl.take(1500)
            if (errorMessage != null) updates["errorMessage"] = errorMessage.take(1000)
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCreation(creation: VideoCreation): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/creations"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("creations").document()
            docPath = docRef.path
            val safeCreation = creation.copy(
                userId = uid,
                title = creation.title.ifBlank { "Untitled Cinematic Clip" }.take(120)
            )
            docRef.set(safeCreation.toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCreation(context: Context, creation: VideoCreation): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/creations/${creation.id}"
        return try {
            val uid = requireUserId()
            require(creation.id.isNotBlank()) { "Creation ID required" }
            val docRef = db.collection("users").document(uid).collection("creations").document(creation.id)
            docPath = docRef.path
            docRef.delete().await()
            if (creation.localFileName.isNotBlank()) {
                val localFile = File(File(context.filesDir, "videos"), creation.localFileName)
                if (localFile.exists()) localFile.delete()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun resolveLocalVideoFile(context: Context, localFileName: String): File? {
        if (localFileName.isBlank()) return null
        val root = File(context.filesDir, "videos").canonicalFile
        val file = File(root, localFileName).canonicalFile
        if (!file.path.startsWith(root.path + File.separator) && file != root) return null
        return if (file.exists() && file.length() > 0L) file else null
    }

    suspend fun exportVideoToGallery(
        context: Context,
        localFile: File,
        displayTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            if (!localFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Video file not found on device."))
            }
            if (!DeviceCompatibilityScanner.hasSufficientStorageForExport(context, localFile.length())) {
                return@withContext Result.failure(
                    IllegalStateException("Not enough free storage to export this video safely. Free up space and try again.")
                )
            }
            val safeName = displayTitle
                .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                .trim()
                .ifBlank { "MyAIStudio_${System.currentTimeMillis()}" }
                .take(40) + ".mp4"

            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MyAIStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Unable to create MediaStore entry."))

            resolver.openOutputStream(uri)?.use { out ->
                localFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to write video bytes."))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
