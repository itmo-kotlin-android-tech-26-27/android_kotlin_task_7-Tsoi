package com.example.task_3.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.task_3.R
import com.example.task_3.data.CoachPhotos
import com.example.task_3.data.UserPreferences
import com.example.task_3.domain.Rule
import com.example.task_3.domain.RuleViolation
import com.example.task_3.domain.SportsRepository
import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.SportsUser
import com.example.task_3.domain.UserRole
import com.example.task_3.reminders.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SportsUiState(
    val status: ScreenStatus = ScreenStatus.LOADING,
    val users: List<SportsUser> = emptyList(),
    val user: SportsUser? = null,
    val sections: List<SportsSection> = emptyList(),
    val query: String = "",
)

data class ActionState(val busy: Boolean = false, val error: Int? = null, val revision: Int = 0)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SportsViewModel
@Inject
constructor(
    private val repository: SportsRepository,
    private val preferences: UserPreferences,
    private val reminders: ReminderScheduler,
    private val photos: CoachPhotos,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val reloadVersion = MutableStateFlow(0)
    private val mutableAction = MutableStateFlow(ActionState())
    val action: StateFlow<ActionState> = mutableAction.asStateFlow()

    private val data =
        reloadVersion.flatMapLatest {
            flow {
                    emit(SportsUiState())
                    repository.initialize()
                    emitAll(
                        combine(repository.observeUsers(), preferences.selectedUserId) { users, id
                                ->
                                users to users.firstOrNull { it.id == id }
                            }
                            .flatMapLatest { (users, user) ->
                                if (user == null) flowOf(SportsUiState(ScreenStatus.READY, users))
                                else
                                    repository.observeSections(user.id).map { sections ->
                                        SportsUiState(ScreenStatus.READY, users, user, sections)
                                    }
                            }
                    )
                }
                .catch { error ->
                    Log.e(LOG_TAG, "Cannot read local sports data", error)
                    emit(SportsUiState(status = ScreenStatus.ERROR))
                }
        }

    val uiState: StateFlow<SportsUiState> =
        combine(data, savedStateHandle.getStateFlow(QUERY_KEY, "")) { state, query ->
                state.copy(query = query)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SportsUiState())

    init {
        viewModelScope.launch(Dispatchers.IO) { reminders.observe() }
    }

    fun saveReminderHours(hours: Int?) = asUser { repository.saveReminderHours(it, hours) }

    fun testReminder() = asUser { reminders.preview(it) }

    fun reload() {
        reloadVersion.update { it + 1 }
    }

    fun updateQuery(query: String) {
        savedStateHandle[QUERY_KEY] = query
    }

    fun dismissError() {
        mutableAction.update { it.copy(error = null) }
    }

    fun login(login: String, password: String, role: UserRole) = perform {
        val user = repository.authenticate(login, password, role)
        preferences.selectUser(user.id)
        savedStateHandle[QUERY_KEY] = ""
    }

    fun logout() = perform {
        preferences.selectUser(null)
        savedStateHandle[QUERY_KEY] = ""
    }

    fun saveAchievements(text: String) = asUser { repository.saveAchievements(it, text) }

    fun changePhoto(uri: Uri?) = asUser { id ->
        val name = uri?.let { photos.importPhoto(it) }
        val old =
            try {
                repository.replacePhoto(id, name)
            } catch (error: Exception) {
                photos.remove(name)
                throw error
            }
        photos.remove(old)
    }

    fun addSection(name: String, location: String) = asUser {
        repository.addSection(it, name, location)
    }

    fun deleteSection(id: String) = asUser { repository.deleteSection(it, id) }

    fun addCoach(name: String, login: String, password: String) = asUser {
        repository.addCoach(it, name, login, password)
    }

    fun setSectionCoach(sectionId: String, coachId: Long, assigned: Boolean) = asUser {
        repository.setSectionCoach(it, sectionId, coachId, assigned)
    }

    fun changeGroupCoach(groupId: String, coachId: Long) = asUser {
        repository.changeGroupCoach(it, groupId, coachId)
    }

    fun addGroup(sectionId: String, name: String, coachId: Long? = null) = asUser {
        repository.addGroup(it, sectionId, name, coachId)
    }

    fun deleteGroup(id: String) = asUser { repository.deleteGroup(it, id) }

    fun addStudent(groupId: String, name: String) = asUser {
        repository.addStudent(it, groupId, name)
    }

    fun removeStudent(id: String) = asUser { repository.removeStudent(it, id) }

    fun saveAttendance(
        groupId: String,
        date: LocalDate,
        present: Set<String>,
        feedback: Map<String, String>,
    ) = asUser { repository.saveAttendance(it, groupId, date, present, feedback) }

    fun deleteTraining(id: String) = asUser { repository.deleteTraining(it, id) }

    fun addSchedule(groupId: String, date: LocalDate, startMinutes: Int, endMinutes: Int) = asUser {
        repository.addSchedule(it, groupId, date, startMinutes, endMinutes)
    }

    fun updateSchedule(id: String, date: LocalDate, startMinutes: Int, endMinutes: Int) = asUser {
        repository.updateSchedule(it, id, date, startMinutes, endMinutes)
    }

    fun deleteSchedule(id: String) = asUser { repository.deleteSchedule(it, id) }

    private fun asUser(block: suspend (Long) -> Unit) {
        val actorId = uiState.value.user?.id ?: return
        perform { block(actorId) }
    }

    private fun perform(block: suspend () -> Unit) {
        if (mutableAction.value.busy) return
        mutableAction.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
                mutableAction.update { it.copy(busy = false, revision = it.revision + 1) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(LOG_TAG, "Cannot change local sports data", error)
                mutableAction.update { it.copy(busy = false, error = error.messageResource()) }
            }
        }
    }

    private companion object {
        const val QUERY_KEY = "sectionQuery"
        const val LOG_TAG = "SportsViewModel"
    }
}

private fun Exception.messageResource(): Int =
    when ((this as? RuleViolation)?.rule) {
        Rule.ACCESS_DENIED -> R.string.access_denied
        Rule.INVALID_NAME -> R.string.invalid_name
        Rule.INVALID_DATE -> R.string.invalid_date
        Rule.EMPTY_ROSTER -> R.string.empty_roster
        Rule.STALE_DATA -> R.string.stale_data
        Rule.INVALID_LOGIN -> R.string.invalid_login
        Rule.INVALID_PASSWORD -> R.string.invalid_password
        Rule.LOGIN_TAKEN -> R.string.login_taken
        Rule.BAD_CREDENTIALS -> R.string.bad_credentials
        Rule.COACH_NOT_ASSIGNED -> R.string.coach_not_assigned
        Rule.ASSIGNMENT_IN_USE -> R.string.assignment_in_use
        Rule.INVALID_TIME -> R.string.invalid_time
        Rule.SCHEDULE_EXISTS -> R.string.schedule_exists
        null -> R.string.write_error
    }
