package br.acerola.comic.module.main.transferlog

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Calendar

class TransferLogFormattingTest {
    @Test
    fun `timestamp shows day, month and 24 hour time`() {
        val moment =
            Calendar
                .getInstance()
                .apply {
                    clear()
                    set(2026, Calendar.MARCH, 5, 21, 7)
                }.timeInMillis

        assertThat(formatLogTimestamp(moment)).isEqualTo("05/03 21:07")
    }
}
