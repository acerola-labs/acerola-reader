package br.acerola.comic.common.ux.component

import androidx.compose.ui.test.junit4.createComposeRule
import br.acerola.comic.common.ux.Acerola
import br.acerola.comic.setAcerolaContent
import org.junit.Rule
import org.junit.Test

class DividerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun should_render_divider() {
        composeTestRule.setAcerolaContent {
            Acerola.Component.Divider()
        }
    }
}
