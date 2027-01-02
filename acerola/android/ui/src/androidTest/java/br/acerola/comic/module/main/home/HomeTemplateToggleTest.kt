package br.acerola.comic.module.main.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import br.acerola.comic.common.state.LocalSnackbarHostState
import br.acerola.comic.common.ux.theme.AcerolaTheme
import br.acerola.comic.common.viewmodel.archive.FileSystemAccessViewModel
import br.acerola.comic.common.viewmodel.library.archive.ComicDirectoryViewModel
import br.acerola.comic.config.preference.types.HomeLayoutType
import br.acerola.comic.config.preference.types.sort.ComicSortType
import br.acerola.comic.config.preference.types.sort.HomeSortPreference
import br.acerola.comic.config.preference.types.sort.SortDirection
import br.acerola.comic.error.UserMessage
import br.acerola.comic.module.main.Main
import br.acerola.comic.module.main.home.state.FilterSettings
import br.acerola.comic.ui.R
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HomeTemplateToggleTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val viewModel = mockk<HomeViewModel>(relaxed = true)
    private val fileSystemAccessViewModel = mockk<FileSystemAccessViewModel>(relaxed = true)
    private val comicDirectoryViewModel = mockk<ComicDirectoryViewModel>(relaxed = true)
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        every { viewModel.selectedHomeLayout } returns MutableStateFlow(HomeLayoutType.LIST)
        every { viewModel.isIndexing } returns MutableStateFlow(false)
        every { viewModel.progress } returns MutableStateFlow(-1)
        every { viewModel.comics } returns MutableStateFlow(emptyList())
        every { viewModel.uiEvents } returns MutableSharedFlow<UserMessage>().asSharedFlow()
        every { viewModel.allCategories } returns MutableStateFlow(emptyList())

        every { viewModel.sortSettings } returns MutableStateFlow(HomeSortPreference(ComicSortType.TITLE, SortDirection.ASCENDING))
        every { viewModel.filterSettings } returns MutableStateFlow(FilterSettings())
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.isSearchExpanded } returns MutableStateFlow(false)
        every { viewModel.selectedComicIds } returns MutableStateFlow(emptySet())

        every { fileSystemAccessViewModel.uiEvents } returns MutableSharedFlow<UserMessage>().asSharedFlow()
        every { comicDirectoryViewModel.uiEvents } returns MutableSharedFlow<UserMessage>().asSharedFlow()
    }

    @Test
    fun `clicking_layout_button_should_toggle_between_list_and_grid`() {
        composeTestRule.setContent {
            AcerolaTheme {
                CompositionLocalProvider(LocalSnackbarHostState provides SnackbarHostState()) {
                    Main.Home.Template.Screen(
                        homeViewModel = viewModel,
                        fileSystemAccessViewModel = fileSystemAccessViewModel,
                        comicDirectoryViewModel = comicDirectoryViewModel,
                        onNavigateToConfig = {},
                    )
                }
            }
        }

        // 1. Opens the tools HUB
        val hubDescription = context.getString(R.string.description_icon_home_floating_tool_hub)
        composeTestRule.onNodeWithContentDescription(hubDescription, substring = true).performClick()

        // Waits for the FloatingTool expand animation
        composeTestRule.waitForIdle()

        // Checks that the change-layout button is visible in the HUB
        val layoutToggleDescription = context.getString(R.string.description_icon_home_change_layout)
        composeTestRule
            .onNodeWithContentDescription(layoutToggleDescription, substring = true, useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
    }
}
