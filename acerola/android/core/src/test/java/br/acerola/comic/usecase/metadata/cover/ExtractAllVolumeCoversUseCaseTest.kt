package br.acerola.comic.usecase.metadata.cover

import arrow.core.Either
import br.acerola.comic.error.message.IoError
import br.acerola.comic.local.dao.archive.VolumeArchiveDao
import br.acerola.comic.local.entity.archive.VolumeArchive
import br.acerola.comic.service.metadata.CoverExtractor
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class ExtractAllVolumeCoversUseCaseTest {
    private val volumeArchiveDao = mockk<VolumeArchiveDao>()
    private val coverExtractor = mockk<CoverExtractor>()
    private val useCase = ExtractAllVolumeCoversUseCase(volumeArchiveDao, coverExtractor)

    private fun volume(id: Long) = VolumeArchive(id = id, name = "Vol $id", path = "path$id", volumeSort = "$id", comicDirectoryFk = 7)

    @Before
    fun setup() {
        coEvery { volumeArchiveDao.getVolumesListByDirectoryId(7) } returns listOf(volume(1), volume(2), volume(3))
        coEvery { coverExtractor.extractVolumeCover(any(), any()) } returns Either.Right(Unit)
    }

    @Test
    fun `extracts the cover of every volume`() =
        runTest {
            assertThat(useCase(7)).isEqualTo(Either.Right(Unit))

            coVerify(exactly = 1) { coverExtractor.extractVolumeCover(7, 1) }
            coVerify(exactly = 1) { coverExtractor.extractVolumeCover(7, 2) }
            coVerify(exactly = 1) { coverExtractor.extractVolumeCover(7, 3) }
        }

    @Test
    fun `one failing volume does not stop the others and the error is returned`() =
        runTest {
            val error = IoError.FileNotFound("no chapters")
            coEvery { coverExtractor.extractVolumeCover(7, 1) } returns Either.Left(error)

            assertThat(useCase(7)).isEqualTo(Either.Left(error))

            coVerify(exactly = 1) { coverExtractor.extractVolumeCover(7, 3) }
        }
}
