package br.acerola.comic.usecase.metadata.cover

import arrow.core.Either
import br.acerola.comic.error.message.IoError
import br.acerola.comic.service.metadata.CoverExtractor
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ExtractVolumeCoverUseCaseTest {
    private val coverExtractor = mockk<CoverExtractor>()
    private val useCase = ExtractVolumeCoverUseCase(coverExtractor)

    @Test
    fun `extracts the requested volume and reports the failure`() =
        runTest {
            val failure = Either.Left(IoError.FileNotFound("missing"))
            coEvery { coverExtractor.extractVolumeCover(7, 3) } returns failure

            assertThat(useCase(comicId = 7, volumeId = 3)).isEqualTo(failure)
        }
}
