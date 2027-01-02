package br.acerola.comic.common.viewmodel.network

import android.content.Context
import br.acerola.comic.MainDispatcherRule
import br.acerola.comic.config.preference.MobileDataSyncPreference
import br.acerola.comic.service.network.MobileDataSyncGate
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MobileDataSyncViewModelTest {
    @get:Rule
    val coroutineRule = MainDispatcherRule()

    private val context = mockk<Context>(relaxed = true)
    private val gate = mockk<MobileDataSyncGate>(relaxed = true)
    private val alwaysAllow = MutableStateFlow(true)
    private val awaiting = MutableStateFlow(false)
    private lateinit var viewModel: MobileDataSyncViewModel

    @Before
    fun setup() {
        mockkObject(MobileDataSyncPreference)
        every { MobileDataSyncPreference.alwaysAllowFlow(any()) } returns alwaysAllow
        coEvery { MobileDataSyncPreference.setAlwaysAllow(any(), any()) } returns Unit
        every { gate.awaitingConfirmation } returns awaiting
        viewModel = MobileDataSyncViewModel(gate, context)
    }

    @After
    fun tearDown() {
        unmockkObject(MobileDataSyncPreference)
    }

    @Test
    fun `the switch follows the saved preference`() {
        assertThat(viewModel.allowMobileDataSync.value).isTrue()

        alwaysAllow.value = false

        assertThat(viewModel.allowMobileDataSync.value).isFalse()
    }

    @Test
    fun `turning the switch off saves the preference`() {
        viewModel.setAllowMobileDataSync(false)

        coVerify { MobileDataSyncPreference.setAlwaysAllow(context, false) }
    }

    @Test
    fun `the dialog state and answers go through the gate`() {
        awaiting.value = true
        assertThat(viewModel.awaitingConfirmation.value).isTrue()

        viewModel.confirm(remember = true)
        verify(exactly = 1) { gate.confirm(true) }
        verify(exactly = 0) { gate.cancel() }

        viewModel.cancel()
        verify(exactly = 1) { gate.cancel() }
    }
}
