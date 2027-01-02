package br.acerola.comic.error.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncProtocolErrorTest {
    @Test
    fun `fromCode maps every wire code`() {
        assertEquals(SyncProtocolError.SessionBusy, SyncProtocolError.fromCode("busy"))
        assertEquals(SyncProtocolError.Timeout, SyncProtocolError.fromCode("timeout"))
        assertEquals(SyncProtocolError.ConnectionLost, SyncProtocolError.fromCode("connection_lost"))
        assertEquals(SyncProtocolError.ChecksumMismatch, SyncProtocolError.fromCode("checksum_mismatch"))
        assertEquals(SyncProtocolError.ComicNotFound, SyncProtocolError.fromCode("comic_not_found"))
    }

    @Test
    fun `fromCode returns null for unknown or missing codes`() {
        assertNull(SyncProtocolError.fromCode("BUSY"))
        assertNull(SyncProtocolError.fromCode("something_else"))
        assertNull(SyncProtocolError.fromCode(null))
    }
}
