package br.acerola.comic.usecase.template

import arrow.core.Either
import br.acerola.comic.error.message.TemplateError
import br.acerola.comic.service.template.ChapterNameProcessor
import br.acerola.comic.util.sort.SortType
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AddTemplateUseCaseTest {
    private val service = mockk<ChapterNameProcessor>()
    private val useCase = AddTemplateUseCase(service)

    @Test
    fun `adds the template as typed and reports a duplicate`() =
        runTest {
            coEvery { service.addTemplate("Label", "{chapter}", SortType.CHAPTER) } returns Either.Left(TemplateError.Duplicate)

            assertThat(useCase("Label", "{chapter}", SortType.CHAPTER)).isEqualTo(Either.Left(TemplateError.Duplicate))
        }
}
