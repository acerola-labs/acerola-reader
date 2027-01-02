package br.acerola.comic.config.network

import br.acerola.comic.error.message.NetworkError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SafeApiCallTest {
    private fun httpError(
        code: Int,
        retryAfter: String? = null,
    ): HttpException {
        val raw =
            okhttp3.Response
                .Builder()
                .request(Request.Builder().url("http://localhost/").build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("error")
        if (retryAfter != null) raw.header("Retry-After", retryAfter)
        return HttpException(Response.error<Any>("".toResponseBody(null), raw.build()))
    }

    private suspend fun errorFor(exception: Exception): NetworkError? =
        safeApiCall<Unit>(timeoutMs = 0) { throw exception }.leftOrNull()

    @Test
    fun `returns the value after waiting the rate limit delay`() =
        runTest {
            val result = safeApiCall { "ok" }

            assertEquals("ok", result.getOrNull())
            assertEquals(1000L, currentTime)
        }

    @Test
    fun `maps 429 keeping the retry after header`() =
        runTest {
            val error = errorFor(httpError(429, retryAfter = "30")) as NetworkError.RateLimitExceeded

            assertEquals(30L, error.retryAfter)
        }

    @Test
    fun `maps HTTP status codes to their errors`() =
        runTest {
            assertEquals(503, (errorFor(httpError(503)) as NetworkError.ServerError).code)
            assertTrue(errorFor(httpError(401)) is NetworkError.Unauthorized)
            assertTrue(errorFor(httpError(403)) is NetworkError.Unauthorized)
            assertTrue(errorFor(httpError(404)) is NetworkError.NotFound)
            assertEquals(418, (errorFor(httpError(418)) as NetworkError.HttpError).code)
        }

    @Test
    fun `maps connection and unknown failures`() =
        runTest {
            assertTrue(errorFor(IOException("offline")) is NetworkError.ConnectionFailed)
            assertTrue(errorFor(IllegalStateException("bug")) is NetworkError.UnexpectedError)
        }
}
