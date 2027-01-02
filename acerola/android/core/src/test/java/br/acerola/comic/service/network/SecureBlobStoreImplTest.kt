package br.acerola.comic.service.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.KeyStoreException
import javax.crypto.AEADBadTagException

class SecureBlobStoreImplTest {
    private var resets = 0

    @Test
    fun `opens without reset when the key is fine`() {
        assertEquals("store", openOrResetLostKey(open = { "store" }, reset = { resets++ }))
        assertEquals(0, resets)
    }

    @Test
    fun `starts over when the store came from a backup and its key is gone`() {
        val result =
            openOrResetLostKey(
                open = { if (resets == 0) throw AEADBadTagException() else "new store" },
                reset = { resets++ },
            )

        assertEquals("new store", result)
        assertEquals(1, resets)
    }

    @Test
    fun `finds the lost key behind a wrapper exception`() {
        val result =
            openOrResetLostKey(
                open = { if (resets == 0) throw SecurityException(AEADBadTagException()) else "new store" },
                reset = { resets++ },
            )

        assertEquals("new store", result)
        assertEquals(1, resets)
    }

    @Test
    fun `keeps the identity when the failure may be temporary`() {
        val failure = KeyStoreException("keystore busy")

        val thrown =
            assertThrows(KeyStoreException::class.java) {
                openOrResetLostKey<String>(open = { throw failure }, reset = { resets++ })
            }

        assertSame(failure, thrown)
        assertEquals(0, resets)
    }
}
