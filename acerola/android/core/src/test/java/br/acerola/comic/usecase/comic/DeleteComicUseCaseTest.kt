package br.acerola.comic.usecase.comic

import arrow.core.Either
import br.acerola.comic.adapter.contract.gateway.ComicLibraryWriteGateway
import br.acerola.comic.error.message.LibrarySyncError
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DeleteComicUseCaseTest {
    private val gateway = mockk<ComicLibraryWriteGateway>()
    private val useCase = DeleteComicUseCase(gateway)

    @Test
    fun `deletes only the requested comic and reports the failure`() =
        runTest {
            val failure = Either.Left(LibrarySyncError.DatabaseError())
            coEvery { gateway.deleteManga(42L) } returns failure

            assertThat(useCase(42L)).isEqualTo(failure)
        }
}
