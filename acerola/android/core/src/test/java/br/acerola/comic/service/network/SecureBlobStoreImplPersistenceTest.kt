package br.acerola.comic.service.network

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkConstructor
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import p2p.SecureBlobStoreException

/** The Keystore does not exist on the JVM, so plain preferences stand in for the encrypted ones. */
@RunWith(RobolectricTestRunner::class)
class SecureBlobStoreImplPersistenceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setup() {
        mockkConstructor(MasterKey.Builder::class)
        mockkStatic(EncryptedSharedPreferences::class)
        every { anyConstructed<MasterKey.Builder>().setKeyScheme(any()) } answers { self as MasterKey.Builder }
        every { anyConstructed<MasterKey.Builder>().build() } returns mockk()
        use(context.getSharedPreferences("blob_test", Context.MODE_PRIVATE))
    }

    @After
    fun tearDown() {
        unmockkConstructor(MasterKey.Builder::class)
        unmockkStatic(EncryptedSharedPreferences::class)
    }

    private fun use(prefs: SharedPreferences) {
        every { EncryptedSharedPreferences.create(any<Context>(), any<String>(), any<MasterKey>(), any(), any()) } returns prefs
    }

    @Test
    fun `a saved blob is loaded back byte for byte until cleared`() {
        val store = SecureBlobStoreImpl(context)
        val value = byteArrayOf(0, -1, 10, 127, -128)

        store.saveBlob("identity", value)

        assertThat(store.loadBlob("identity")).isEqualTo(value)
        store.clearBlob("identity")
        assertThat(store.loadBlob("identity")).isNull()
    }

    @Test
    fun `a commit that does not persist is reported`() {
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>()
        every { prefs.edit() } returns editor
        every { editor.putString(any(), any()) } returns editor
        every { editor.commit() } returns false
        use(prefs)

        assertThrows(SecureBlobStoreException.AccessFailed::class.java) {
            SecureBlobStoreImpl(context).saveBlob("identity", byteArrayOf(1))
        }
    }

    @Test
    fun `a failing backend is not mistaken for a missing key`() {
        val prefs = mockk<SharedPreferences>()
        every { prefs.getString(any(), any()) } throws SecurityException("corrupted")
        use(prefs)

        assertThrows(SecureBlobStoreException.AccessFailed::class.java) { SecureBlobStoreImpl(context).loadBlob("identity") }
    }
}
