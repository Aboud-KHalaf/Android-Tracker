package com.example.tracker.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tracker.R
import com.example.tracker.ui.common.ErrorContent
import com.example.tracker.ui.common.GroupedListGap
import com.example.tracker.ui.common.LoadingContent
import com.example.tracker.ui.common.ObserveAsEvents
import com.example.tracker.ui.common.SectionHeader
import com.example.tracker.ui.common.StateCrossfade
import com.example.tracker.ui.common.WorkoutSummaryRow
import com.example.tracker.ui.common.WorkoutSummaryUi
import com.example.tracker.ui.common.groupedListItemShape
import com.example.tracker.ui.common.rememberAfterNotificationPermission
import com.example.tracker.ui.home.components.HomeHeader
import com.example.tracker.ui.home.components.ProgramRow
import com.example.tracker.ui.home.components.UpNextCard
import com.example.tracker.ui.home.components.WeekCard
import com.example.tracker.ui.home.components.WhatsNewDialog
import com.example.tracker.ui.program.ProgramSetup
import com.example.tracker.ui.program.components.CreateProgramSheet
import com.example.tracker.ui.theme.Dimens
import com.example.tracker.ui.theme.spacing

/**
 * Home destination: connects [HomeViewModel] to [HomeScreen] and turns its events into
 * navigation and snackbars.
 */
@Composable
fun HomeRoute(
    onOpenWorkout: (workoutId: String) -> Unit,
    onOpenProgram: (programId: String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenExerciseProgress: (exerciseId: String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenWorkoutSummary: (workoutId: String) -> Unit = {},
    onImportProgram: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val startWorkout = rememberAfterNotificationPermission(onResult = viewModel::onStartWorkout)
    val startEmptyWorkout = rememberAfterNotificationPermission(onResult = viewModel::onStartEmptyWorkout)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is HomeEvent.OpenWorkout -> onOpenWorkout(event.workoutId)
            is HomeEvent.OpenProgram -> onOpenProgram(event.programId)
            is HomeEvent.ShowMessage -> snackbarHostState.showSnackbar(context.getString(event.messageRes))
        }
    }

    HomeScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions = HomeActions(
            onStartWorkout = startWorkout,
            onStartEmptyWorkout = startEmptyWorkout,
            onResumeWorkout = onOpenWorkout,
            onCreateProgram = viewModel::onCreateProgram,
            onImportProgram = onImportProgram,
            onWhatsNewSeen = viewModel::onWhatsNewSeen,
            onOpenProgram = onOpenProgram,
            onOpenHistory = onOpenHistory,
            onOpenExerciseProgress = onOpenExerciseProgress,
            onOpenSettings = onOpenSettings,
            onOpenWorkoutSummary = onOpenWorkoutSummary,
            onRetry = viewModel::onRetry,
        ),
        modifier = modifier,
    )
}

/** User actions on Home, grouped so the screen's signature stays readable. */
data class HomeActions(
    val onStartWorkout: (planId: String) -> Unit = {},
    /** Starts a workout with this name and no exercises yet. */
    val onStartEmptyWorkout: (name: String) -> Unit = {},
    val onResumeWorkout: (workoutId: String) -> Unit = {},
    val onCreateProgram: (ProgramSetup) -> Unit = {},
    /** Opens "Import with AI", where an AI chat writes the program. */
    val onImportProgram: () -> Unit = {},
    /** The "What's new" dialog was closed; it won't show again. */
    val onWhatsNewSeen: () -> Unit = {},
    val onOpenProgram: (programId: String) -> Unit = {},
    val onOpenHistory: () -> Unit = {},
    val onOpenExerciseProgress: (exerciseId: String) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenWorkoutSummary: (workoutId: String) -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** Stateless Home screen. */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var showCreateProgram by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        StateCrossfade(uiState) { state ->
            when (state) {
                HomeUiState.Loading -> LoadingContent(Modifier.padding(innerPadding))
                HomeUiState.Error -> ErrorContent(
                    message = stringResource(R.string.home_error_load),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(innerPadding),
                )

                is HomeUiState.Success -> HomeContent(
                    state = state,
                    actions = actions,
                    onCreateProgramClick = { showCreateProgram = true },
                    contentPadding = innerPadding,
                )
            }
        }
    }

    if ((uiState as? HomeUiState.Success)?.showWhatsNew == true) {
        WhatsNewDialog(
            onTryIt = {
                actions.onWhatsNewSeen()
                actions.onImportProgram()
            },
            onDismiss = actions.onWhatsNewSeen,
        )
    }

    if (showCreateProgram) {
        CreateProgramSheet(
            onCreate = { setup ->
                showCreateProgram = false
                actions.onCreateProgram(setup)
            },
            onDismiss = { showCreateProgram = false },
            onImportWithAi = {
                showCreateProgram = false
                actions.onImportProgram()
            },
        )
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState.Success,
    actions: HomeActions,
    onCreateProgramClick: () -> Unit,
    contentPadding: PaddingValues,
) {
    val spacing = MaterialTheme.spacing
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Dimens.maxContentWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = contentPadding.calculateTopPadding() + spacing.xl,
                bottom = contentPadding.calculateBottomPadding() + spacing.xl,
            ),
        ) {
            item(key = "header") {
                HomeHeader(
                    today = state.today,
                    onOpenHistory = actions.onOpenHistory,
                    onOpenSettings = actions.onOpenSettings,
                    modifier = Modifier.padding(bottom = spacing.lg),
                )
            }
            item(key = "up-next") {
                UpNextCard(
                    upNext = state.upNext,
                    today = state.today,
                    isStartingWorkout = state.isStartingWorkout,
                    onStartWorkout = actions.onStartWorkout,
                    onResumeWorkout = actions.onResumeWorkout,
                    onOpenProgram = actions.onOpenProgram,
                    onCreateProgram = onCreateProgramClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.upNext !is UpNextUi.Resume) {
                item(key = "empty-workout") {
                    val name = stringResource(R.string.home_empty_workout_name)
                    TextButton(
                        onClick = { actions.onStartEmptyWorkout(name) },
                        enabled = !state.isStartingWorkout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = spacing.sm),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.home_start_empty_workout))
                    }
                }
            }
            item(key = "week") {
                WeekCard(
                    week = state.week,
                    onOpenExerciseProgress = actions.onOpenExerciseProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xl),
                )
            }
            programsSection(state.programs, onOpenProgram = actions.onOpenProgram, onCreateProgram = onCreateProgramClick)
            recentWorkoutsSection(state.recentWorkouts, onSeeAll = actions.onOpenHistory, onOpen = actions.onOpenWorkoutSummary)
        }
    }
}

private fun LazyListScope.programsSection(
    programs: List<ProgramItemUi>,
    onOpenProgram: (String) -> Unit,
    onCreateProgram: () -> Unit,
) {
    item(key = "programs-header") {
        SectionHeader(
            title = stringResource(R.string.home_programs),
            actionLabel = stringResource(R.string.home_new_program),
            actionIcon = Icons.Outlined.Add,
            onAction = onCreateProgram,
            modifier = Modifier.padding(top = MaterialTheme.spacing.xl, bottom = MaterialTheme.spacing.sm),
        )
    }
    if (programs.isEmpty()) {
        item(key = "programs-empty") { EmptySectionText(stringResource(R.string.home_no_programs), Modifier.animateItem()) }
    }
    itemsIndexed(programs, key = { _, program -> "program-${program.id}" }) { index, program ->
        ProgramRow(
            program = program,
            shape = groupedListItemShape(index, programs.size),
            onClick = { onOpenProgram(program.id) },
            modifier = Modifier
                .animateItem()
                .padding(top = if (index == 0) 0.dp else GroupedListGap),
        )
    }
}

private fun LazyListScope.recentWorkoutsSection(
    workouts: List<WorkoutSummaryUi>,
    onSeeAll: () -> Unit,
    onOpen: (workoutId: String) -> Unit,
) {
    item(key = "recent-header") {
        SectionHeader(
            title = stringResource(R.string.home_recent_workouts),
            actionLabel = stringResource(R.string.home_see_all).takeIf { workouts.isNotEmpty() },
            onAction = onSeeAll,
            modifier = Modifier.padding(top = MaterialTheme.spacing.xl, bottom = MaterialTheme.spacing.sm),
        )
    }
    if (workouts.isEmpty()) {
        item(key = "recent-empty") { EmptySectionText(stringResource(R.string.home_no_recent), Modifier.animateItem()) }
    }
    itemsIndexed(workouts, key = { _, workout -> "workout-${workout.id}" }) { index, workout ->
        Surface(
            shape = groupedListItemShape(index, workouts.size),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .animateItem()
                .padding(top = if (index == 0) 0.dp else GroupedListGap),
        ) {
            WorkoutSummaryRow(workout, onClick = { onOpen(workout.id) })
        }
    }
}

@Composable
private fun EmptySectionText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
