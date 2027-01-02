package br.acerola.comic.module.main.config.component

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import br.acerola.comic.module.main.Main
import br.acerola.comic.setAcerolaContent
import org.junit.Rule
import org.junit.Test

class SelectComicDirectoryTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun should_display_comic_directory_selection_configuration() {
        composeTestRule.setAcerolaContent {
            Main.Config.Component.SelectComicDirectory(
                folderName = "Downloads/Manga",
                onFolderSelected = {},
            )
        }

        composeTestRule.onNodeWithText("Pasta dos quadrinhos", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Downloads/Manga").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Escolher pasta").assertIsDisplayed()
    }
}
