package com.example.task_3

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.task_3.data.PasswordHasher
import com.example.task_3.data.RoomSportsRepository
import com.example.task_3.data.UserPreferences
import com.example.task_3.data.api.LocalApiServerFactory
import com.example.task_3.data.local.SectionEntity
import com.example.task_3.data.local.SportsDatabase
import com.example.task_3.data.local.UserEntity
import com.example.task_3.domain.UserRole
import com.example.task_3.ui.api.ApiStatus
import com.example.task_3.ui.api.ApiViewModel
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApiLifecycleTest {
    private lateinit var context: Context
    private lateinit var database: SportsDatabase
    private lateinit var databaseName: String
    private lateinit var preferencesFile: File
    private lateinit var preferences: UserPreferences
    private lateinit var preferencesJob: Job
    private lateinit var repository: RoomSportsRepository
    private val models = ViewModelStore()
    private var administratorId = 0L
    private var coachId = 0L
    private var port = 0

    @Before
    fun setUp() = runBlocking {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        val suffix = UUID.randomUUID().toString()
        databaseName = "api-lifecycle-$suffix.db"
        database = Room.databaseBuilder(context, SportsDatabase::class.java, databaseName).build()
        val dao = database.sportsDao()
        administratorId = dao.insertUser(testUser("admin", UserRole.ADMIN))
        coachId = dao.insertUser(testUser("coach", UserRole.COACH))
        dao.insertSection(SectionEntity("section", "Секция", "Зал", 0))
        repository = RoomSportsRepository(database, dao, PasswordHasher())
        preferencesFile = File(context.filesDir, "api-lifecycle-$suffix.preferences_pb")
        preferencesJob = Job()
        preferences =
            UserPreferences(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(Dispatchers.IO + preferencesJob),
                    produceFile = { preferencesFile },
                )
            )
        // Each test owns a temporary database and preference file; the real app session is
        // untouched.
        port = ServerSocket(0).use { it.localPort }
    }

    @After
    fun tearDown() =
        runBlocking<Unit> {
            onMain { models.clear() }
            // A cleared ViewModel completes its non-cancellable socket cleanup before releasing
            // this
            // port.
            withTimeout(TIMEOUT_MILLIS) {
                while (acceptsConnections()) kotlinx.coroutines.delay(20)
            }
            preferencesJob.cancelAndJoin()
            database.close()
            context.deleteDatabase(databaseName)
            preferencesFile.delete()
        }

    @Test
    fun logoutClosesServerAndNextAdminSessionCanRestartIt() = runBlocking {
        preferences.selectUser(administratorId)
        val model = createViewModel()
        model.awaitStatus(ApiStatus.RUNNING)
        assertEquals(200, healthStatus())
        repository.addSection(administratorId, "Новая секция", "Новый зал")
        withTimeout(TIMEOUT_MILLIS) { model.uiState.first { it.sectionCount == 2 } }

        preferences.selectUser(null)

        model.awaitStatus(ApiStatus.STOPPED)
        assertPortClosed()
        preferences.selectUser(administratorId)
        model.awaitStatus(ApiStatus.RUNNING)
        assertEquals(200, healthStatus())
        preferences.selectUser(null)
        model.awaitStatus(ApiStatus.STOPPED)
        assertPortClosed()
    }

    @Test
    fun coachCannotStartServer() = runBlocking {
        preferences.selectUser(coachId)
        val model = createViewModel()


        model.awaitStatus(ApiStatus.ACCESS_DENIED)
        assertPortClosed()
    }

    @Test
    fun clearingViewModelClosesRunningServer() = runBlocking {
        preferences.selectUser(administratorId)
        val model = createViewModel()
        model.awaitStatus(ApiStatus.RUNNING)
        assertEquals(200, healthStatus())

        onMain { models.clear() }

        model.awaitStatus(ApiStatus.STOPPED)
        assertPortClosed()
    }

    private fun createViewModel(): ApiViewModel {
        lateinit var model: ApiViewModel
        onMain {
            model = ApiViewModel(repository, preferences, LocalApiServerFactory(port))
            models.put("api", model)
        }
        return model
    }

    private suspend fun ApiViewModel.awaitStatus(status: ApiStatus) =
        withTimeout(TIMEOUT_MILLIS) { uiState.first { it.status == status } }

    private fun onMain(block: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    }

    private fun healthStatus(): Int =
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = SOCKET_TIMEOUT_MILLIS
            socket
                .getOutputStream()
                .write(
                    "GET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                        .toByteArray(Charsets.UTF_8)
                )
            socket.getInputStream().bufferedReader(Charsets.UTF_8).readLine().split(' ')[1].toInt()
        }

    private fun acceptsConnections(): Boolean =
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", port), SOCKET_TIMEOUT_MILLIS)
            }
            true
        } catch (_: IOException) {
            false
        }

    private fun assertPortClosed() {
        if (acceptsConnections())
            fail("Local API kept its old snapshot reachable after session ended")
    }

    private fun testUser(login: String, role: UserRole) =
        UserEntity(name = login, role = role, login = login, passwordHash = "", passwordSalt = "")

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
        const val SOCKET_TIMEOUT_MILLIS = 500
    }
}
