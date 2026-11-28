package app.kurumi.core.ui

import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.auth.TokenProvider
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.drive.RetryPolicy
import app.kurumi.core.repository.FakeLibraryLocalDataSource
import app.kurumi.core.repository.LibraryRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private var tokenFailure: Exception? = null
    private var networkDown = false

    private fun vm(): LibraryViewModel {
        val tokens = object : TokenProvider {
            override suspend fun accessToken(forceRefresh: Boolean): String = tokenFailure?.let { throw it } ?: "t"
        }
        val engine = MockEngine {
            if (networkDown) throw IOException("offline")
            respond("""{"files":[]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val drive = DriveApi(HttpClient(engine), DriveCallExecutor(tokens, RetryPolicy(jitterMs = 0), sleep = {}))
        return LibraryViewModel(LibraryRepository(drive, FakeLibraryLocalDataSource()))
    }

    private suspend fun LibraryViewModel.errorState() = state.first { it.initialLoadComplete }

    @Test
    fun `auth failure becomes AuthRequired state`() = runTest {
        tokenFailure = AuthRequiredException()
        val s = vm().errorState()
        assertEquals(LibraryError.AuthRequired, s.error)
    }

    @Test
    fun `network failure becomes Other and retry clears it`() = runTest {
        networkDown = true
        val v = vm()
        assertIs<LibraryError.Other>(v.errorState().error)
        networkDown = false
        v.refresh()
        assertNull(v.state.first { it.initialLoadComplete && it.error == null }.error)
    }
}
