package br.acerola.comic.adapter.metadata.anilist.engine

import android.content.Context
import android.net.Uri
import arrow.core.left
import arrow.core.right
import br.acerola.comic.adapter.metadata.anilist.source.AnilistFetchBannerSource
import br.acerola.comic.adapter.metadata.anilist.source.AnilistFetchCoverSource
import br.acerola.comic.adapter.metadata.anilist.source.AnilistSearchByTitleSource
import br.acerola.comic.dto.metadata.comic.ComicMetadataDto
import br.acerola.comic.dto.metadata.comic.source.AnilistSourceDto
import br.acerola.comic.dto.metadata.comic.source.ComicSourcesDto
import br.acerola.comic.error.message.LibrarySyncError
import br.acerola.comic.error.message.NetworkError
import br.acerola.comic.fixtures.MangaDirectoryFixtures
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.dao.metadata.ComicMetadataDao
import br.acerola.comic.local.dao.metadata.relationship.AuthorDao
import br.acerola.comic.local.dao.metadata.relationship.GenreDao
import br.acerola.comic.local.dao.metadata.source.AnilistSourceDao
import br.acerola.comic.local.entity.metadata.ComicMetadata
import br.acerola.comic.service.artwork.BannerSaver
import br.acerola.comic.service.artwork.CoverSaver
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnilistComicEngineTest {
    private val genreDao = mockk<GenreDao>()
    private val authorDao = mockk<AuthorDao>()
    private val directoryDao = mockk<ComicDirectoryDao>()
    private val comicMetadataDao = mockk<ComicMetadataDao>()
    private val anilistSourceDao = mockk<AnilistSourceDao>()
    private val coverSaver = mockk<CoverSaver>()
    private val coverFetcher = mockk<AnilistFetchCoverSource>()
    private val bannerSaver = mockk<BannerSaver>()
    private val bannerFetcher = mockk<AnilistFetchBannerSource>()
    private val search = mockk<AnilistSearchByTitleSource>()
    private val context = mockk<Context>()
    private val baseUri = mockk<Uri>()
    private val comic = MangaDirectoryFixtures.createMangaDirectory(id = 1L, name = "One Piece")
    private val engine =
        AnilistComicEngine(
            genreDao,
            authorDao,
            directoryDao,
            comicMetadataDao,
            anilistSourceDao,
            coverSaver,
            coverFetcher,
            bannerSaver,
            bannerFetcher,
            search,
            context,
        )

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns baseUri
        coEvery { directoryDao.getDirectoryById(1L) } returns comic
    }

    @After
    fun tearDown() = unmockkStatic(Uri::class)

    private fun candidate(
        title: String,
        anilistId: Int,
    ) = ComicMetadataDto(
        title = title,
        description = "",
        status = "FINISHED",
        sources = ComicSourcesDto(anilist = AnilistSourceDto(anilistId = anilistId)),
    )

    private fun searchReturns(vararg results: ComicMetadataDto) {
        coEvery { search.searchInfo("One Piece", 10, 0, null) } returns results.toList().right()
    }

    @Test
    fun `refreshManga does not search when external sync is disabled`() =
        runTest {
            coEvery { directoryDao.getDirectoryById(1L) } returns comic.copy(externalSyncEnabled = false)

            val result = engine.refreshManga(1L, baseUri)

            assertEquals(LibrarySyncError.ExternalSyncDisabled, result.leftOrNull())
            coVerify { search wasNot Called }
        }

    @Test
    fun `refreshManga saves the candidate whose title matches the folder`() =
        runTest {
            val saved = slot<ComicMetadata>()
            searchReturns(candidate("One Piece Party", 1), candidate("ONE-PIECE", 2))
            coEvery {
                comicMetadataDao.upsertComicWithRelationsTransaction(
                    capture(saved),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                )
            } returns 5L

            val result = engine.refreshManga(1L, baseUri)

            assertTrue(result.isRight())
            assertEquals("ONE-PIECE", saved.captured.title)
            assertEquals(1L, saved.captured.comicDirectoryFk)
        }

    @Test
    fun `refreshManga reports metadata not found when the search is empty`() =
        runTest {
            searchReturns()

            val result = engine.refreshManga(1L, baseUri)

            val error = result.leftOrNull() as LibrarySyncError.MetadataNotFound
            assertEquals("One Piece", error.identifier)
        }

    @Test
    fun `refreshManga wraps network failures`() =
        runTest {
            val failure = NetworkError.NotFound()
            coEvery { search.searchInfo("One Piece", 10, 0, null) } returns failure.left()

            val result = engine.refreshManga(1L, baseUri)

            assertEquals(LibrarySyncError.RemoteNetworkError(failure), result.leftOrNull())
        }

    @Test
    fun `refreshLibrary skips comics with external sync disabled`() =
        runTest {
            val disabled = comic.copy(id = 2L, externalSyncEnabled = false)
            every { directoryDao.getVisibleDirectories() } returns flowOf(listOf(disabled))

            val result = engine.refreshLibrary(baseUri)

            assertTrue(result.isRight())
            coVerify(exactly = 0) { directoryDao.getDirectoryById(any()) }
        }

    @Test
    fun `incrementalScan only syncs comics without AniList data`() =
        runTest {
            val pending = comic.copy(id = 2L, name = "Akira")
            every { directoryDao.getVisibleDirectories() } returns flowOf(listOf(comic, pending))
            every { comicMetadataDao.observeComicByDirectoryId(1L) } returns
                flowOf(ComicMetadata(id = 10L, title = "One Piece", description = "", status = "", publication = null))
            every { comicMetadataDao.observeComicByDirectoryId(2L) } returns flowOf(null)
            coEvery { anilistSourceDao.getByMetadataId(10L) } returns mockk()
            coEvery { directoryDao.getDirectoryById(2L) } returns null

            val result = engine.incrementalScan(baseUri)

            assertTrue(result.isRight())
            coVerify(exactly = 1) { directoryDao.getDirectoryById(2L) }
            coVerify(exactly = 0) { directoryDao.getDirectoryById(1L) }
        }
}
