package br.acerola.comic.util.p2p

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class PairingCodeTest {
    private fun code(envelope: String) = "acerola1:" + Base64.getEncoder().encodeToString(envelope.toByteArray())

    @Test
    fun `decode reads a code in the desktop format`() {
        val decoded = PairingCode.decode("  " + code("""{"i":"peer","d":"device","a":"AQID"}""") + "\n")

        assertEquals("peer", decoded?.id)
        assertEquals("device", decoded?.deviceId)
        assertArrayEquals(byteArrayOf(1, 2, 3), decoded?.addrs)
    }

    @Test
    fun `encode and decode round trip without a device id`() {
        val decoded = PairingCode.decode(PairingCode.encode(id = "peer", deviceId = null, addrs = byteArrayOf(9, 0, -1)))

        assertEquals("peer", decoded?.id)
        assertNull(decoded?.deviceId)
        assertArrayEquals(byteArrayOf(9, 0, -1), decoded?.addrs)
    }

    @Test
    fun `decode rejects anything that is not a complete pairing code`() {
        assertNull(PairingCode.decode(""))
        assertNull(PairingCode.decode(code("""{"i":"peer","d":null,"a":"AQID"}""").replace("acerola1:", "acerola2:")))
        assertNull(PairingCode.decode("acerola1:not a code"))
        assertNull(PairingCode.decode(code("""{"d":null,"a":"AQID"}""")))
        assertNull(PairingCode.decode(code("""{"i":"peer","d":null}""")))
    }

    @Test
    fun `shortId truncates only long ids`() {
        assertEquals("909b713a…6511a8", PairingCode.shortId("909b713a0000000000006511a8"))
        assertEquals("123456789012345", PairingCode.shortId("123456789012345"))
    }
}
