package br.acerola.comic.common.activity

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import br.acerola.comic.common.ux.component.ErrorKind
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ErrorActivityTest {
    private var original: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setup() {
        original = Thread.getDefaultUncaughtExceptionHandler()
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(original)
    }

    @Test
    fun `the intent opens a fresh task with the error kind and status`() {
        val intent = ErrorActivity.intent(ApplicationProvider.getApplicationContext<Application>(), ErrorKind.Unknown, 500)

        assertThat(intent.component?.className).isEqualTo(ErrorActivity::class.java.name)
        assertThat(intent.getStringExtra("ERROR_KIND")).isEqualTo(ErrorKind.Unknown.name)
        assertThat(intent.getIntExtra("ERROR_STATUS", 0)).isEqualTo(500)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK).isNotEqualTo(0)
    }

    @Test
    fun `a crash goes to the previous handler when the error screen cannot open`() {
        val fallback = mockk<Thread.UncaughtExceptionHandler>(relaxed = true)
        Thread.setDefaultUncaughtExceptionHandler(fallback)
        val application = mockk<Application>(relaxed = true)
        // Must throw: a successful start would kill the test process.
        every { application.startActivity(any()) } throws IllegalStateException("cannot start")
        val crash = RuntimeException("crash")

        ErrorActivity.installCrashHandler(application)
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), crash)

        verify(exactly = 1) { application.startActivity(any()) }
        verify(exactly = 1) { fallback.uncaughtException(Thread.currentThread(), crash) }
    }
}
