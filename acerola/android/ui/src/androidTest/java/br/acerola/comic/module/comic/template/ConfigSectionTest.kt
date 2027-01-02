package br.acerola.comic.module.comic.template

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import br.acerola.comic.fixtures.ComicFixtures
import br.acerola.comic.module.comic.Comic
import br.acerola.comic.setAcerolaContent
import org.junit.Rule
import org.junit.Test

class ConfigSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun should_display_all_comic_config_sections() {
        val uiState = ComicFixtures.createMangaUiState()

        composeTestRule.setAcerolaContent {
            LazyColumn {
                Comic.Template.configSection(
                    scope = this,
                    uiState = uiState,
                    expandedCategories = emptySet(),
                    onToggleCategory = {},
                    onAction = {},
                    onSyncAction = {},
                )
            }
        }

        // The list is lazy: each section only exists after scrolling to it.
        listOf("Leitura", "Metadados", "Sincronização com MangaDex", "Sincronização de arquivos", "Zona de risco").forEach { title ->
            composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
            composeTestRule.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        }
    }
}
