package br.acerola.comic.service.network.event

import app.cash.turbine.test
import br.acerola.comic.error.message.SyncProtocolError
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class P2pEventBusTest {
    private val bus = P2pEventBus()

    private fun assertParses(
        event: String,
        data: String,
        expected: P2pEvent,
    ) {
        runTest {
            bus.events.test {
                bus.emit(event, data)

                assertThat(awaitItem()).isEqualTo(expected)
            }
        }
    }

    @Test
    fun `handshake events carry the raw peer id`() {
        assertParses("rpc:device_info_exchanged", "peer-1", P2pEvent.HandshakeCompleted("peer-1"))
    }

    @Test
    fun `history totals are read from json`() {
        assertParses(
            "sync:history:complete",
            """{"peerId":"p","progressApplied":1,"progressSkipped":2,"chaptersReadApplied":3,"chaptersReadSkipped":4}""",
            P2pEvent.HistorySyncComplete("p", 1, 2, 3, 4),
        )
    }

    @Test
    fun `a known error code becomes a typed error`() {
        assertParses(
            "sync:files:chapter_failed",
            """{"peerId":"p","comicName":"","chapter":"","reason":"late","code":"timeout"}""",
            P2pEvent.FileSyncChapterFailed("p", "", "", "late", SyncProtocolError.Timeout),
        )
    }

    @Test
    fun `a null error code stays untyped`() {
        assertParses(
            "sync:history:error",
            """{"peerId":"p","message":"boom","code":null}""",
            P2pEvent.HistorySyncError("p", "boom", null),
        )
    }

    @Test
    fun `file totals without conflicts default to zero`() {
        assertParses(
            "sync:files:complete",
            """{"peerId":"p","receivedCount":1,"sentCount":2,"failedCount":3}""",
            P2pEvent.FileSyncComplete("p", 1, 2, 3, 0),
        )
    }

    @Test
    fun `browsed comics are listed and an old peer has cover version zero`() {
        assertParses(
            "browse:library:result",
            """{"peerId":"p","comics":[{"comicName":"A","chapterCount":2,"coverVersion":5},{"comicName":"B","chapterCount":1}]}""",
            P2pEvent.LibraryBrowseResult("p", listOf(ComicSummary("A", 2, 5L), ComicSummary("B", 1, 0L))),
        )
    }

    @Test
    fun `an unchanged cover has no path`() {
        assertParses(
            "browse:cover:result",
            """{"peerId":"p","comicName":"A","status":"not_modified","coverVersion":5}""",
            P2pEvent.CoverBrowseResult("p", "A", "not_modified", 5L, null),
        )
    }

    @Test
    fun `a malformed payload is kept as unknown`() {
        assertParses("sync:history:started", "not json", P2pEvent.Unknown("sync:history:started", "not json"))
    }
}
