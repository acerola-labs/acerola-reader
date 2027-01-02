package br.acerola.comic.module.main.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import br.acerola.comic.common.state.LocalSnackbarHostState
import br.acerola.comic.common.ux.theme.AcerolaTheme
import br.acerola.comic.common.viewmodel.archive.FileSystemAccessViewModel
import br.acerola.comic.common.viewmodel.library.archive.ComicDirectoryViewModel
import br.acerola.comic.config.preference.types.HomeLayoutType
import br.acerola.comic.config.preference.types.sort.ComicSortType
import br.acerola.comic.config.preference.types.sort.HomeSortPreference
import br.acerola.comic.config.preference.types.sort.SortDirection
import br.acerola.comic.error.UserMessage
import br.acerola.comic.fixtures.ComicFixtures
import br.acerola.comic.module.main.Main
import br.acerola.comic.module.main.home.state.FilterSettings
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val viewModel = mockk<HomeViewModel>(relaxed = true)
    private val fileSystemAccessViewModel = mockk<FileSystemAccessViewModel>(relaxed = true)
    private val comicDirectoryViewModel = mockk<ComicDirectoryViewModel>(relaxed = true)

    @Before
    fun setUp() {
        every { viewModel.selectedHomeLayout } returns MutableStateFlow(HomeLayoutType.LIST)
        every { viewModel.isIndexing } returns MutableStateFlow(false)
        every { viewModel.progress } returns MutableStateFlow(-1)
        every { viewModel.comics } returns MutableStateFlow(listOf(Triple(ComicFixtures.createMangaUiState().comic, null, 1)))
        every { viewModel.uiEvents } returns MutableSharedFlow<UserMessage>().asSharedFlow()
        every { viewModel.allCategories } returns MutableStateFlow(emptyList())

        // Mock with real objects, not proxies
        every { viewModel.sortSettings } returns MutableStateFlow(HomeSortPreference(ComicSortType.TITLE, SortDirection.ASCENDING))
        every { viewModel.filterSettings } returns MutableStateFlow(FilterSettings())
        every { viewModel.searchQuery } returns MutableStateFlow("")
        every { viewModel.isSearchExpanded } returns MutableStateFlow(false)
        every { viewModel.selectedComicIds } returns MutableStateFlow(emptySet())
        every { viewModel.pairedPeers } returns MutableStateFlow(emptyList())

        every { fileSystemAccessViewModel.folderName } returns MutableStateFlow("Mock Folder")
        every { fileSystemAccessViewModel.uiEvents } returns MutableSharedFlow<UserMessage>().asSharedFlow()
        every { comicDirectoryViewModel.uiEvents } returns MutableSharedFlow<UserMessage>().asSharedFlow()
    }

    @Test
    fun `HomeScreen_should_display_SearchBar_when_loaded`() {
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

        // Checks that the search placeholder shows up
        composeTestRule.onNodeWithText("Buscar quadrinhos...", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Mudar visualização").performScrollTo().assertIsDisplayed()
    }
}
