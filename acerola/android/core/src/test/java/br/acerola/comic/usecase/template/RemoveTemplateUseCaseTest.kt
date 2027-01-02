package br.acerola.comic.usecase.template

import arrow.core.Either
import br.acerola.comic.error.message.TemplateError
import br.acerola.comic.service.template.ChapterNameProcessor
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RemoveTemplateUseCaseTest {
    private val service = mockk<ChapterNameProcessor>()
    private val useCase = RemoveTemplateUseCase(service)

    @Test
    fun `removes the requested template and reports a protected one`() =
        runTest {
            coEvery { service.removeTemplate(3L) } returns Either.Left(TemplateError.SystemProtected)

            assertThat(useCase(3L)).isEqualTo(Either.Left(TemplateError.SystemProtected))
        }
}
