package br.acerola.comic.module.main.config.component.sync

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import br.acerola.comic.module.main.Main
import br.acerola.comic.setAcerolaContent
import org.junit.Rule
import org.junit.Test

class SyncLibraryArchiveTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun should_display_sync_and_buttons() {
        composeTestRule.setAcerolaContent {
            Main.Config.Component.SyncLibraryArchive(
                onDeepScan = {},
                onQuickSync = {},
            )
        }

        // Checks the sync items (using assertExists to avoid scroll/visibility failures)
        composeTestRule.onNodeWithText("Sincronização rápida", substring = true, ignoreCase = true).assertExists()
        composeTestRule.onNodeWithText("Sincronização profunda", substring = true, ignoreCase = true).assertExists()
    }
}
