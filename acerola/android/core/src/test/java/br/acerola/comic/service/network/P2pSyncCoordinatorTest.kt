package br.acerola.comic.service.network

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import br.acerola.comic.core.R
import br.acerola.comic.service.P2pSyncForegroundService
import br.acerola.comic.service.network.event.P2pEvent
import br.acerola.comic.service.network.event.P2pEventBus
import br.acerola.comic.usecase.network.history.SyncHistoryLogUseCase
import br.acerola.comic.util.notification.NotificationHelper
import io.mockk.Runs
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val TIMEOUT = 5_000L

@RunWith(RobolectricTestRunner::class)
class P2pSyncCoordinatorTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    // Replay, so nothing is lost while the coordinator is still subscribing on Dispatchers.Default.
    private val events = MutableSharedFlow<P2pEvent>(replay = 16)
    private val bus = mockk<P2pEventBus>()
    private val log = mockk<SyncHistoryLogUseCase>(relaxed = true)
    private val notifications = mockk<NotificationHelper>(relaxed = true)

    @Before
    fun setup() {
        mockkObject(P2pSyncForegroundService.Companion)
        every { P2pSyncForegroundService.start(any()) } just Runs
        every { P2pSyncForegroundService.stop(any()) } just Runs
        every { bus.events } returns events
        P2pSyncCoordinator(context, bus, log, notifications)
    }

    @After
    fun tearDown() {
        unmockkObject(P2pSyncForegroundService.Companion)
    }

    private fun emit(event: P2pEvent) {
        events.tryEmit(event)
    }

    @Test
    fun `keeps the foreground service only while a session is running`() {
        verify(timeout = TIMEOUT) { P2pSyncForegroundService.stop(context) }
        emit(P2pEvent.HistorySyncStarted("p"))
        verify(timeout = TIMEOUT) { P2pSyncForegroundService.start(context) }

        emit(P2pEvent.HistorySyncComplete("p", 1, 0, 2, 0))

        // Once when created, once when the session ends.
        verify(timeout = TIMEOUT, exactly = 2) { P2pSyncForegroundService.stop(context) }
    }

    @Test
    fun `records and notifies a finished history sync`() {
        emit(P2pEvent.HistorySyncComplete("p", 1, 0, 2, 0))

        coVerify(timeout = TIMEOUT) { log.record("p", "history", "complete", null) }
        verify(timeout = TIMEOUT) {
            notifications.showFinishedNotification(
                context.getString(R.string.notification_sync_history_complete_title),
                context.getString(R.string.notification_sync_history_complete_content, 1, 2),
                NotificationHelper.P2P_FILE_SYNC_RESULT_NOTIFICATION_ID,
            )
        }
    }

    @Test
    fun `mentions failures and conflicts of a file sync`() {
        emit(P2pEvent.FileSyncComplete("p", receivedCount = 3, sentCount = 2, failedCount = 1, conflictsCount = 4))

        val content =
            context.getString(R.string.notification_sync_files_complete_content_with_failures, 3, 2, 1) +
                context.getString(R.string.notification_sync_files_complete_conflicts_suffix, 4)
        coVerify(timeout = TIMEOUT) { log.record("p", "files", "complete", null) }
        verify(timeout = TIMEOUT) { notifications.showFinishedNotification(any(), content, any()) }
    }

    @Test
    fun `only a whole session failure is recorded, not a single chapter`() {
        emit(P2pEvent.FileSyncChapterFailed("p", "Berserk", "1", "chapter broke"))
        emit(P2pEvent.FileSyncChapterFailed("p", "", "", "session broke"))

        coVerify(timeout = TIMEOUT) { log.record("p", "files", "error", "session broke") }
        coVerify(exactly = 0) { log.record(any(), any(), any(), "chapter broke") }
        verify(timeout = TIMEOUT) { notifications.showFinishedNotification(any(), "session broke", any()) }
        verify(exactly = 1) { notifications.showFinishedNotification(any(), any(), any()) }
    }
}
