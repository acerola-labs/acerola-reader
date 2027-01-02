package br.acerola.comic.usecase.metadata

import br.acerola.comic.service.metadata.MetadataCleaner
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ClearMetadataUseCaseTest {
    private val metadataCleaner = mockk<MetadataCleaner>(relaxed = true)
    private val useCase = ClearMetadataUseCase(metadataCleaner)

    @Test
    fun `clears only the requested comic`() =
        runTest {
            useCase(42L)

            coVerify(exactly = 1) { metadataCleaner.clearMetadata(42L) }
            coVerify(exactly = 1) { metadataCleaner.clearMetadata(any()) }
        }
}
