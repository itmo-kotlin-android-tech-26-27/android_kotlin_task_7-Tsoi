package com.example.task_3.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.task_3.R
import com.example.task_3.ui.SportsViewModel
import com.example.task_3.ui.api.ApiViewModel
import com.example.task_3.ui.components.StateContent
import com.example.task_3.ui.components.StateMessage
import com.example.task_3.ui.components.actionErrorMessage
import com.example.task_3.ui.group.GroupScreen
import com.example.task_3.ui.group.StudentScreen
import com.example.task_3.ui.location.LocationRoute
import com.example.task_3.ui.section.SectionScreen
import com.example.task_3.ui.sections.SectionsScreen
import com.example.task_3.ui.users.CoachProfileScreen
import com.example.task_3.ui.users.CoachesScreen
import com.example.task_3.ui.users.LoginScreen
import com.example.task_3.ui.users.ReminderScreen

@Composable
fun SportsAnalyticsApp(
    requestedSchedule: String?,
    onConsumed: () -> Unit,
    viewModel: SportsViewModel = hiltViewModel(),
) {
    // Activity-scoped session observer owns the local server. It has no navigation destination.
    hiltViewModel<ApiViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val errorMessage = actionErrorMessage(action.error)
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(errorMessage, action.revision) {
        errorMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissError()
        }
    }
    Box(Modifier.fillMaxSize()) {
        StateContent(state.status, R.string.section_not_found, viewModel::reload) {
            val user = state.user
            if (user == null) LoginScreen(action, viewModel::login, viewModel::dismissError)
            else
                key(user.id) {
                    val navController = rememberNavController()
                    val onBack: () -> Unit = { navController.popBackStack() }
                    val onHome: () -> Unit = { navController.popBackStack(Routes.SECTIONS, false) }
                    LaunchedEffect(requestedSchedule) {
                        if (requestedSchedule != null) {
                            val target =
                                state.sections.firstNotNullOfOrNull { section ->
                                    section.groups
                                        .firstOrNull { group ->
                                            group.coachId == user.id &&
                                                group.schedule.any { it.id == requestedSchedule }
                                        }
                                        ?.let { section.id to it.id }
                                }
                            if (target != null) {
                                navController.navigate(Routes.group(target.first, target.second)) {
                                    popUpTo(Routes.SECTIONS)
                                }
                                navController.currentBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("focus", requestedSchedule)
                            }
                            onConsumed()
                        }
                    }
                    NavHost(navController, startDestination = Routes.SECTIONS) {
                        composable(
                            Routes.LOCATION,
                            arguments =
                                listOf(navArgument(Routes.SECTION_ID) { type = NavType.StringType }),
                        ) { entry ->
                            val section =
                                state.sections.firstOrNull {
                                    it.id == entry.arguments?.getString(Routes.SECTION_ID)
                                }
                            if (section == null) MissingRecord(onHome)
                            else LocationRoute(section.name, section.location, onBack)
                        }
                        composable(Routes.REMINDERS) {
                            if (!user.isAdmin)
                                ReminderScreen(
                                    user.reminderHours,
                                    action,
                                    onBack,
                                    viewModel::saveReminderHours,
                                    viewModel::testReminder,
                                )
                        }
                        composable(Routes.PROFILE) {
                            if (!user.isAdmin)
                                CoachProfileScreen(
                                    user,
                                    state.sections,
                                    action,
                                    onBack,
                                    viewModel::changePhoto,
                                    viewModel::saveAchievements,
                                    { navController.navigate(Routes.REMINDERS) },
                                    viewModel::logout,
                                )
                        }
                        composable(Routes.SECTIONS) {
                            SectionsScreen(
                                state,
                                action,
                                viewModel::updateQuery,
                                {
                                    navController.navigate(Routes.section(it)) {
                                        launchSingleTop = true
                                    }
                                },
                                viewModel::addSection,
                                { navController.navigate(Routes.COACHES) },
                                viewModel::logout,
                                {
                                    navController.navigate(Routes.PROFILE) {
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                        composable(Routes.STUDENT) { entry ->
                            val id = entry.arguments?.getString("studentId")
                            val record =
                                state.sections.firstNotNullOfOrNull { section ->
                                    section.groups.firstNotNullOfOrNull { group ->
                                        group.students
                                            .firstOrNull { it.id == id }
                                            ?.let { Triple(it, group, section.name) }
                                    }
                                }
                            if (record == null) MissingRecord(onHome)
                            else StudentScreen(record.first, record.second, record.third, onBack)
                        }
                        composable(Routes.COACHES) {
                            if (user.isAdmin)
                                CoachesScreen(
                                    state.users,
                                    state.sections,
                                    action,
                                    onBack,
                                    viewModel::addCoach,
                                    viewModel::setSectionCoach,
                                )
                        }
                        composable(
                            Routes.SECTION,
                            arguments =
                                listOf(navArgument(Routes.SECTION_ID) { type = NavType.StringType }),
                        ) { entry ->
                            val section =
                                state.sections.firstOrNull {
                                    it.id == entry.arguments?.getString(Routes.SECTION_ID)
                                }
                            if (section == null) MissingRecord(onHome)
                            else
                                SectionScreen(
                                    section,
                                    user,
                                    state.users,
                                    action,
                                    {
                                        navController.navigate(Routes.group(section.id, it)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onBack,
                                    { name, coachId ->
                                        viewModel.addGroup(section.id, name, coachId)
                                    },
                                    { viewModel.deleteSection(section.id) },
                                    { viewModel.setSectionCoach(section.id, it, true) },
                                    {
                                        navController.navigate(Routes.location(section.id)) {
                                            launchSingleTop = true
                                        }
                                    },
                                )
                        }
                        composable(
                            Routes.GROUP,
                            arguments =
                                listOf(
                                    navArgument(Routes.SECTION_ID) { type = NavType.StringType },
                                    navArgument(Routes.GROUP_ID) { type = NavType.StringType },
                                ),
                        ) { entry ->
                            val section =
                                state.sections.firstOrNull {
                                    it.id == entry.arguments?.getString(Routes.SECTION_ID)
                                }
                            val group =
                                section?.groups?.firstOrNull {
                                    it.id == entry.arguments?.getString(Routes.GROUP_ID)
                                }
                            if (section == null || group == null) MissingRecord(onHome)
                            else
                                GroupScreen(
                                    group,
                                    section.name,
                                    user.isAdmin || group.coachId == user.id,
                                    user.isAdmin,
                                    section.coaches,
                                    action,
                                    onBack,
                                    onHome,
                                    { viewModel.addStudent(group.id, it) },
                                    { navController.navigate(Routes.student(it)) },
                                    viewModel::removeStudent,
                                    { viewModel.deleteGroup(group.id) },
                                    { date, present, feedback ->
                                        viewModel.saveAttendance(group.id, date, present, feedback)
                                    },
                                    viewModel::deleteTraining,
                                    { viewModel.changeGroupCoach(group.id, it) },
                                    { date, start, end ->
                                        viewModel.addSchedule(group.id, date, start, end)
                                    },
                                    viewModel::updateSchedule,
                                    viewModel::deleteSchedule,
                                    {
                                        navController.navigate(Routes.location(section.id)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    focusSchedule = entry.savedStateHandle.get<String>("focus"),
                                )
                        }
                    }
                }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun MissingRecord(onHome: () -> Unit) {
    StateMessage(
        stringResource(R.string.not_found_title),
        stringResource(R.string.not_found_message),
        stringResource(R.string.to_sections),
        onHome,
    )
}
