package br.acerola.comic.usecase.comic

import arrow.core.Either
import br.acerola.comic.adapter.contract.gateway.ComicLibraryWriteGateway
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class HideComicUseCaseTest {
    private val gateway = mockk<ComicLibraryWriteGateway>()
    private val useCase = HideComicUseCase(gateway)

    @Before
    fun setup() {
        coEvery { gateway.hideManga(any()) } returns Either.Right(Unit)
        coEvery { gateway.setMangaHidden(any(), any()) } returns Either.Right(Unit)
    }

    @Test
    fun `hides when no value is given`() =
        runTest {
            useCase(42L)

            coVerify(exactly = 1) { gateway.hideManga(42L) }
            coVerify(exactly = 0) { gateway.setMangaHidden(any(), any()) }
        }

    @Test
    fun `sets the given value, including showing the comic again`() =
        runTest {
            useCase(42L, hidden = false)

            coVerify(exactly = 1) { gateway.setMangaHidden(42L, false) }
            coVerify(exactly = 0) { gateway.hideManga(any()) }
        }
}
