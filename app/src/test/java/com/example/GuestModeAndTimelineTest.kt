package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.GuestSessionManager
import com.example.data.model.JobStatus
import com.example.data.model.VideoCreation
import com.example.data.model.VideoGenerationJob
import com.example.data.notifications.RenderNotificationHelper
import com.example.data.repository.GuestProjectStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuestModeAndTimelineTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("lufash_guest_identity", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("lufash_guest_projects", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun guestIdPersistsAcrossCallsAndRotatesOnReset() {
        val first = GuestSessionManager.getOrCreateGuestId(context)
        val second = GuestSessionManager.getOrCreateGuestId(context)

        assertTrue("Guest ID must start with guest_", first.startsWith("guest_"))
        assertEquals("Guest ID must persist across restarts", first, second)

        val rotated = GuestSessionManager.resetGuestIdentity(context)
        assertNotEquals("Reset must generate a fresh guest ID", first, rotated)
        assertEquals(rotated, GuestSessionManager.getOrCreateGuestId(context))
    }

    @Test
    fun guestProjectStoreIsolatesCreationsAndJobsPerGuestId() {
        val storeA = GuestProjectStore(context, "guest_alpha_11112222")
        val storeB = GuestProjectStore(context, "guest_beta_33334444")

        val savedA = storeA.saveCreation(
            VideoCreation(
                title = "Alpha Sunset",
                prompt = "Warm golden sunset over mountains",
                durationSeconds = 8L
            )
        )
        storeA.upsertJob(
            VideoGenerationJob(
                id = "job_a1",
                prompt = "Warm golden sunset",
                status = JobStatus.PROCESSING.name,
                operationName = "op_a1"
            )
        )

        // Store A sees its own items; Store B stays completely isolated
        assertEquals(1, storeA.snapshotCreations().size)
        assertEquals("Alpha Sunset", storeA.snapshotCreations().first().title)
        assertEquals("guest_alpha_11112222", savedA.userId)
        assertEquals(1, storeA.snapshotJobs().size)

        assertTrue("Store B must not see Guest A creations", storeB.snapshotCreations().isEmpty())
        assertTrue("Store B must not see Guest A jobs", storeB.snapshotJobs().isEmpty())

        // Re-opening Store A reads persisted items from SharedPreferences
        val reloadedA = GuestProjectStore(context, "guest_alpha_11112222")
        assertEquals(1, reloadedA.snapshotCreations().size)
        assertEquals("op_a1", reloadedA.snapshotJobs().first().operationName)

        // Clearing after account migration wipes Guest A cleanly
        reloadedA.clearAfterMigration()
        assertTrue(reloadedA.snapshotCreations().isEmpty())
        assertTrue(reloadedA.snapshotJobs().isEmpty())
    }

    @Test
    fun formatShortGuestIdTruncatesLongIdsCleanly() {
        val longId = "guest_0123456789abcdef0123456789abcdef"
        val short = GuestSessionManager.formatShortGuestId(longId)
        assertTrue(short.startsWith("guest_01234"))
        assertTrue(short.endsWith("cdef"))
        assertTrue(short.contains("…"))
    }

    @Test
    fun renderNotificationHelperProgressAndCompleteDoNotThrow() {
        RenderNotificationHelper.notifyRenderProgress(
            context = context,
            jobId = "job_test_123",
            title = "Neon Alley",
            stageLabel = "Rendering",
            progressPercent = 42
        )
        RenderNotificationHelper.notifyRenderProgress(
            context = context,
            jobId = "job_test_456",
            title = "Calm Ocean",
            stageLabel = "Processing",
            progressPercent = null
        )
        RenderNotificationHelper.notifyRenderCompleted(
            context = context,
            title = "Neon Alley",
            jobId = "job_test_123"
        )
        RenderNotificationHelper.cancelProgressNotification(context, "job_test_456")
    }
}
