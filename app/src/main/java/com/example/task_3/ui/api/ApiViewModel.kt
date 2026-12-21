package com.example.task_3.ui.api

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.task_3.data.UserPreferences
import com.example.task_3.data.api.LocalApiServerFactory
import com.example.task_3.domain.SportsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import fi.iki.elonen.NanoHTTPD
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ApiStatus {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR,
    ACCESS_DENIED,
}

data class ApiUiState(
    val status: ApiStatus = ApiStatus.STOPPED,
    val sectionCount: Int = 0,
    val scheduleCount: Int = 0,
)

@HiltViewModel
class ApiViewModel
@Inject
constructor(
    private val repository: SportsRepository,
    private val preferences: UserPreferences,
    private val serverFactory: LocalApiServerFactory,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ApiUiState())
    val uiState = mutableUiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            combine(preferences.selectedUserId, repository.observeUsers()) { id, users ->
                    users.firstOrNull { it.id == id }
                }
                .distinctUntilChanged()
                .collectLatest { actor ->
                    when {
                        actor == null -> mutableUiState.value = ApiUiState()
                        !actor.isAdmin -> mutableUiState.value = ApiUiState(ApiStatus.ACCESS_DENIED)
                        else -> runServer(actor.id)
                    }
                }
        }
    }

    private suspend fun runServer(adminId: Long) {
        val server = serverFactory.create()
        mutableUiState.value = ApiUiState(ApiStatus.STARTING)
        try {
            server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            combine(repository.observeSections(adminId), repository.observeUsers()) {
                    sections,
                    users ->
                    server.updateSnapshot(sections, users)
                }
                .collect { summary ->
                    mutableUiState.value =
                        ApiUiState(ApiStatus.RUNNING, summary.sectionCount, summary.scheduleCount)
                }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("LocalSportsApi", "Unable to run local server", failure)
            mutableUiState.value = ApiUiState(ApiStatus.ERROR)
        } finally {
            withContext(NonCancellable) {
                server.stop()
                if (mutableUiState.value.status != ApiStatus.ERROR)
                    mutableUiState.value = ApiUiState()
            }
        }
    }
}
