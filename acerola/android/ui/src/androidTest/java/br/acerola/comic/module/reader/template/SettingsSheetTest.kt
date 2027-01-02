package br.acerola.comic.module.reader.template

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import br.acerola.comic.config.preference.types.ReadingMode
import br.acerola.comic.module.reader.Reader
import br.acerola.comic.setAcerolaContent
import org.junit.Rule
import org.junit.Test

class SettingsSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun should_display_reading_mode_options() {
        composeTestRule.setAcerolaContent {
            Reader.Template.SettingsSheet(
                onDismissRequest = {},
                currentMode = ReadingMode.HORIZONTAL,
                onModeSelected = {},
            )
        }

        // The texts must match strings.xml (Paginated for Horizontal)
        composeTestRule.onNodeWithText("Layout de leitura", substring = true, useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Paginado", substring = true, useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Vertical", substring = true, useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Webtoon", substring = true, useUnmergedTree = true).assertExists()
    }
}
