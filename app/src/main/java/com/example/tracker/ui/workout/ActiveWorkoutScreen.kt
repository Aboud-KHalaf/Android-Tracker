package com.example.tracker.ui.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tracker.R
import com.example.tracker.ui.common.NoteDialog
import com.example.tracker.ui.workout.components.ExerciseNote
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import com.example.tracker.domain.model.SetType
import com.example.tracker.domain.workout.RestKind
import com.example.tracker.ui.common.AddExerciseSheet
import com.example.tracker.ui.common.DestructiveConfirmDialog
import com.example.tracker.ui.common.ExerciseOptionUi
import com.example.tracker.ui.common.text
import com.example.tracker.ui.common.ErrorContent
import com.example.tracker.ui.common.LoadingContent
import com.example.tracker.ui.common.MessageContent
import com.example.tracker.ui.common.ObserveAsEvents
import com.example.tracker.ui.common.StateCrossfade
import com.example.tracker.ui.common.sharedAxisX
import com.example.tracker.ui.theme.Dimens
import com.example.tracker.ui.theme.spacing
import com.example.tracker.ui.workout.components.ActiveSetCard
import com.example.tracker.ui.workout.components.AllSetsDoneBanner
import com.example.tracker.ui.workout.components.DiscardWorkoutDialog
import com.example.tracker.ui.workout.components.DoneSetRow
import com.example.tracker.ui.workout.components.DurationEditorActions
import com.example.tracker.ui.workout.components.ExerciseHeader
import com.example.tracker.ui.workout.components.FinishWorkoutDialog
import com.example.tracker.ui.workout.components.KeepScreenOn
import com.example.tracker.ui.workout.components.RestTimerActions
import com.example.tracker.ui.workout.components.RestScreen
import com.example.tracker.ui.workout.components.RestTimerBar
import com.example.tracker.ui.workout.components.RestUpNext
import com.example.tracker.ui.workout.components.UpcomingSetRow
import com.example.tracker.ui.workout.components.WeightRepsEditorActions
import com.example.tracker.ui.workout.components.WorkoutFooter
import com.example.tracker.ui.workout.components.WorkoutTopBar
import kotlinx.coroutines.launch

/**
 * Active workout destination: connects [ActiveWorkoutViewModel] to [ActiveWorkoutScreen]
 * and turns its events into navigation and snackbars.
 */
@Composable
fun ActiveWorkoutRoute(
    onMinimize: () -> Unit,
    onWorkoutEnded: () -> Unit,
    onWorkoutFinished: (workoutId: String) -> Unit,
    onOpenExerciseProgress: (exerciseId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ActiveWorkoutViewModel = viewModel(factory = ActiveWorkoutViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exerciseOptions by viewModel.exerciseOptions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onAppForegrounded() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAppBackgrounded() }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            ActiveWorkoutEvent.WorkoutEnded -> onWorkoutEnded()
            is ActiveWorkoutEvent.WorkoutFinished -> onWorkoutFinished(event.workoutId)
            is ActiveWorkoutEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(context.getString(event.messageRes))
            }

            // Launched so completing the next set replaces this snackbar instead of waiting.
            is ActiveWorkoutEvent.SetCompleted -> scope.launch {
                val saved = context.getString(
                    R.string.workout_set_saved,
                    context.getString(setNameRes(event.setType), event.setNumber),
                )
                if (event.isRecord) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                val result = snackbarHostState.showSnackbar(
                    message = if (event.isRecord) context.getString(R.string.workout_new_record, saved) else saved,
                    actionLabel = context.getString(R.string.action_undo),
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.onUndoCompleteSet(event.setId)
            }
        }
    }

    ActiveWorkoutScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions = ActiveWorkoutActions(
            onMinimize = onMinimize,
            onFinish = viewModel::onFinishWorkout,
            onDiscard = viewModel::onDiscardWorkout,
            onOpenExerciseProgress = onOpenExerciseProgress,
            weightReps = WeightRepsEditorActions(
                onWeightChange = viewModel::onWeightTextChange,
                onRepsChange = viewModel::onRepsTextChange,
                onWeightStep = viewModel::onWeightStep,
                onRepsStep = viewModel::onRepsStep,
                onRpeChange = viewModel::onSetActiveRpe,
                onUseLastTime = viewModel::onUseLastTime,
            ),
            duration = DurationEditorActions(
                onToggle = viewModel::onToggleTimer,
                onAdjust = viewModel::onAdjustHold,
            ),
            onCompleteSet = viewModel::onCompleteSet,
            onRemoveActiveSet = viewModel::onRemoveActiveSet,
            onSelectSet = viewModel::onSelectSet,
            onAddSet = viewModel::onAddSet,
            onAddWarmUpSet = viewModel::onAddWarmUpSet,
            onSetActiveSetType = viewModel::onSetActiveSetType,
            onSetWorkoutNote = viewModel::onSetWorkoutNote,
            onSetExerciseNote = viewModel::onSetExerciseNote,
            rest = RestTimerActions(onAdjust = viewModel::onAdjustRest, onEnd = viewModel::onEndRest),
            onPreviousExercise = viewModel::onPreviousExercise,
            onNextExercise = viewModel::onNextExercise,
            onRetry = viewModel::onRetry,
            exercises = WorkoutExerciseActions(
                onAdd = viewModel::onAddExercise,
                onCreate = viewModel::onCreateExercise,
                onRemove = viewModel::onRemoveExercise,
            ),
        ),
        exerciseOptions = exerciseOptions,
        modifier = modifier,
    )
}

/** Adding exercises to the workout and taking the open one out. */
data class WorkoutExerciseActions(
    val onAdd: (exerciseId: String, muscleGroup: MuscleGroup?) -> Unit = { _, _ -> },
    val onCreate: (name: String, type: ExerciseType, muscleGroup: MuscleGroup) -> Unit = { _, _, _ -> },
    val onRemove: () -> Unit = {},
)

/** User actions on the Active workout screen. */
data class ActiveWorkoutActions(
    val onMinimize: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onOpenExerciseProgress: (exerciseId: String) -> Unit = {},
    val weightReps: WeightRepsEditorActions = WeightRepsEditorActions(),
    val duration: DurationEditorActions = DurationEditorActions(),
    val onCompleteSet: () -> Unit = {},
    val onRemoveActiveSet: () -> Unit = {},
    val onSelectSet: (setId: String) -> Unit = {},
    val onAddSet: () -> Unit = {},
    val onAddWarmUpSet: () -> Unit = {},
    val onSetActiveSetType: (SetType) -> Unit = {},
    val onSetWorkoutNote: (String) -> Unit = {},
    val onSetExerciseNote: (String) -> Unit = {},
    val rest: RestTimerActions = RestTimerActions(),
    val onPreviousExercise: () -> Unit = {},
    val onNextExercise: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val exercises: WorkoutExerciseActions = WorkoutExerciseActions(),
)

/** Stateless Active workout screen. [exerciseOptions] is the library, for adding an exercise. */
@Composable
fun ActiveWorkoutScreen(
    uiState: ActiveWorkoutUiState,
    actions: ActiveWorkoutActions,
    modifier: Modifier = Modifier,
    exerciseOptions: List<ExerciseOptionUi> = emptyList(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    if (uiState is ActiveWorkoutUiState.Empty) {
        EmptyWorkoutScreen(uiState, actions, exerciseOptions, snackbarHostState, modifier)
    } else {
        WorkoutScreen(uiState, actions, exerciseOptions, snackbarHostState, modifier)
    }
}

/** The workout with its exercises, one at a time. */
@Composable
private fun WorkoutScreen(
    uiState: ActiveWorkoutUiState,
    actions: ActiveWorkoutActions,
    exerciseOptions: List<ExerciseOptionUi>,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier,
) {
    var showEndDialog by rememberSaveable { mutableStateOf(false) }
    var showWorkoutNote by rememberSaveable { mutableStateOf(false) }
    var showAddExercise by rememberSaveable { mutableStateOf(false) }
    var confirmRemoveExercise by rememberSaveable { mutableStateOf(false) }
    val success = uiState as? ActiveWorkoutUiState.Success
    // Finishing asks first only when something would be lost or there is nothing to save.
    val requestFinish = {
        if (success != null && (success.openSetCount > 0 || success.completedSetCount == 0)) {
            showEndDialog = true
        } else {
            actions.onFinish()
        }
    }

    KeepScreenOn(success?.isTiming == true)

    // The rest the user shrank to a bar, by when it started; a new rest shows full screen again.
    var minimizedRestStart by rememberSaveable { mutableStateOf<Long?>(null) }
    val rest = success?.rest
    val showRestScreen = rest != null && rest.startedAt.epochSecond != minimizedRestStart

    Scaffold(
        modifier = modifier,
        topBar = {
            if (success != null) {
                WorkoutTopBar(
                    workoutName = success.workoutName,
                    startedAt = success.startedAt,
                    exerciseIndex = success.exerciseIndex,
                    exerciseCount = success.exerciseCount,
                    isFinishing = success.isFinishing,
                    onMinimize = actions.onMinimize,
                    onFinish = requestFinish,
                    hasNote = success.workoutNote != null,
                    onEditNote = { showWorkoutNote = true },
                )
            }
        },
        bottomBar = {
            if (success != null && !showRestScreen) {
                WorkoutBottomBar(success, actions, onFinish = requestFinish, onExpandRest = { minimizedRestStart = null })
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Crossfade(targetState = showRestScreen, label = "rest") { resting ->
            WorkoutBody(
                uiState = uiState,
                showRest = resting,
                actions = actions,
                innerPadding = innerPadding,
                onMinimizeRest = { minimizedRestStart = it.startedAt.epochSecond },
                exerciseRequests = ExerciseRequests(
                    onAdd = { showAddExercise = true },
                    onRemove = { confirmRemoveExercise = true },
                ),
            )
        }
    }

    if (showWorkoutNote && success != null) {
        NoteDialog(
            title = stringResource(R.string.workout_note),
            placeholder = stringResource(R.string.workout_note_hint),
            initialNote = success.workoutNote,
            onSave = { note ->
                showWorkoutNote = false
                actions.onSetWorkoutNote(note)
            },
            onDismiss = { showWorkoutNote = false },
        )
    }

    if (showEndDialog && success != null) EndWorkoutDialog(success, actions, onDismiss = { showEndDialog = false })

    ExerciseEditDialogs(
        showAdd = showAddExercise,
        removeName = success?.exercise?.name?.takeIf { confirmRemoveExercise },
        options = exerciseOptions,
        actions = actions.exercises,
        onDismissAdd = { showAddExercise = false },
        onDismissRemove = { confirmRemoveExercise = false },
    )
}

/** The add-exercise sheet while [showAdd]; asks before removing [removeName] while it is set. */
@Composable
internal fun ExerciseEditDialogs(
    showAdd: Boolean,
    removeName: String?,
    options: List<ExerciseOptionUi>,
    actions: WorkoutExerciseActions,
    onDismissAdd: () -> Unit,
    onDismissRemove: () -> Unit,
) {
    if (showAdd) {
        AddExerciseSheet(
            options = options,
            onAdd = actions.onAdd,
            onCreate = actions.onCreate,
            onDismiss = onDismissAdd,
            title = stringResource(R.string.workout_add_exercise_title),
        )
    }
    if (removeName != null) {
        DestructiveConfirmDialog(
            title = stringResource(R.string.workout_remove_exercise_title, removeName),
            body = stringResource(R.string.workout_remove_exercise_body),
            confirmLabel = stringResource(R.string.workout_remove_exercise_confirm),
            onConfirm = {
                onDismissRemove()
                actions.onRemove()
            },
            onDismiss = onDismissRemove,
        )
    }
}

/** Opening the add-exercise sheet, or asking before removing the open exercise. */
private data class ExerciseRequests(val onAdd: () -> Unit = {}, val onRemove: () -> Unit = {})

/** Discard a workout with nothing logged, or finish one that still has open sets. */
@Composable
private fun EndWorkoutDialog(state: ActiveWorkoutUiState.Success, actions: ActiveWorkoutActions, onDismiss: () -> Unit) {
    if (state.completedSetCount == 0) {
        DiscardWorkoutDialog(
            onDiscard = {
                onDismiss()
                actions.onDiscard()
            },
            onDismiss = onDismiss,
        )
    } else {
        FinishWorkoutDialog(
            openSetCount = state.openSetCount,
            onFinish = {
                onDismiss()
                actions.onFinish()
            },
            onDismiss = onDismiss,
        )
    }
}

/** The rest on its own screen while [showRest] (and there is a rest), otherwise the workout. */
@Composable
private fun WorkoutBody(
    uiState: ActiveWorkoutUiState,
    showRest: Boolean,
    actions: ActiveWorkoutActions,
    innerPadding: PaddingValues,
    onMinimizeRest: (RestUi) -> Unit,
    exerciseRequests: ExerciseRequests,
) {
    val success = uiState as? ActiveWorkoutUiState.Success
    val rest = success?.rest
    if (showRest && rest != null) {
        RestScreen(
            rest = rest,
            upNext = restUpNext(success),
            actions = actions.rest,
            onMinimize = { onMinimizeRest(rest) },
            modifier = Modifier.padding(innerPadding),
        )
    } else {
        WorkoutStateContent(uiState, actions, innerPadding, exerciseRequests)
    }
}

/**
 * What follows the rest: the next exercise after the rest between exercises, otherwise the
 * set waiting on this one, with last time's (or the planned) value.
 */
@Composable
private fun restUpNext(state: ActiveWorkoutUiState.Success): RestUpNext? {
    val nextExercise = state.nextOpenExercise
    if (state.rest?.kind == RestKind.BETWEEN_EXERCISES && state.allSetsDone && nextExercise != null) {
        return RestUpNext(nextExercise.name, detail = null)
    }
    val next = state.sets.filterIsInstance<SetRowUi.Active>().firstOrNull() ?: return null
    val value = next.lastTime?.let { stringResource(R.string.workout_last_time_set, it.text()) }
    return RestUpNext(state.exercise.name, listOfNotNull(setName(next.type, next.number), value).joinToString(" · "))
}

/** The rest countdown, while it is shrunk to a bar, above the exercise navigation. */
@Composable
private fun WorkoutBottomBar(
    state: ActiveWorkoutUiState.Success,
    actions: ActiveWorkoutActions,
    onFinish: () -> Unit,
    onExpandRest: () -> Unit,
) {
    Column {
        // Keeps the last rest while it slides away, since the state drops it at once.
        var shownRest by remember { mutableStateOf(state.rest) }
        if (state.rest != null) shownRest = state.rest
        AnimatedVisibility(
            visible = state.rest != null,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            shownRest?.let { RestTimerBar(it, actions.rest, onExpand = onExpandRest) }
        }
        WorkoutFooter(
            hasPrevious = state.previousExerciseName != null,
            nextExerciseName = state.nextExerciseName,
            isFinishing = state.isFinishing,
            onPrevious = actions.onPreviousExercise,
            onNext = actions.onNextExercise,
            onFinish = onFinish,
        )
    }
}

@Composable
private fun WorkoutStateContent(
    uiState: ActiveWorkoutUiState,
    actions: ActiveWorkoutActions,
    innerPadding: PaddingValues,
    exerciseRequests: ExerciseRequests,
) {
    StateCrossfade(uiState) { state ->
        when (state) {
            ActiveWorkoutUiState.Loading -> LoadingContent(Modifier.padding(innerPadding))
            ActiveWorkoutUiState.Error -> ErrorContent(
                message = stringResource(R.string.workout_error_load),
                onRetry = actions.onRetry,
                modifier = Modifier.padding(innerPadding),
            )

            ActiveWorkoutUiState.NotFound -> MessageContent(stringResource(R.string.workout_not_found), Modifier.padding(innerPadding))
            // Shown by EmptyWorkoutScreen instead; only seen for a moment while it takes over.
            is ActiveWorkoutUiState.Empty -> LoadingContent(Modifier.padding(innerPadding))
            // Moving to the next exercise slides forward; to the previous one, back.
            is ActiveWorkoutUiState.Success -> AnimatedContent(
                targetState = state,
                transitionSpec = { sharedAxisX(forward = targetState.exerciseIndex > initialState.exerciseIndex) },
                contentKey = { it.exerciseIndex },
                label = "exercise",
            ) { WorkoutContent(it, actions, innerPadding, exerciseRequests) }
        }
    }
}

@Composable
private fun WorkoutContent(
    state: ActiveWorkoutUiState.Success,
    actions: ActiveWorkoutActions,
    contentPadding: PaddingValues,
    exerciseRequests: ExerciseRequests,
) {
    val spacing = MaterialTheme.spacing
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Dimens.maxContentWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, bottom = spacing.xl),
        ) {
            item(key = "exercise-${state.exercise.workoutExerciseId}") {
                ExerciseHeader(
                    exercise = state.exercise,
                    onOpenProgress = { actions.onOpenExerciseProgress(state.exercise.exerciseId) },
                    modifier = Modifier.padding(top = spacing.lg, bottom = spacing.sm),
                    onRemove = exerciseRequests.onRemove,
                )
            }
            item(key = "note-${state.exercise.workoutExerciseId}") {
                ExerciseNote(
                    exerciseName = state.exercise.name,
                    note = state.exercise.note,
                    onSave = actions.onSetExerciseNote,
                    modifier = Modifier.padding(bottom = spacing.md),
                )
            }
            items(state.sets, key = { it.id }) { set ->
                val rowModifier = Modifier
                    .padding(bottom = spacing.sm)
                    .animateItem()
                when (set) {
                    is SetRowUi.Done -> DoneSetRow(set, onEdit = { actions.onSelectSet(set.id) }, modifier = rowModifier)
                    is SetRowUi.Upcoming -> UpcomingSetRow(set, onSelect = { actions.onSelectSet(set.id) }, modifier = rowModifier)
                    is SetRowUi.Active -> ActiveSetCard(
                        set = set,
                        weightRepsActions = actions.weightReps,
                        durationActions = actions.duration,
                        onComplete = actions.onCompleteSet,
                        onRemove = actions.onRemoveActiveSet,
                        onSelectType = actions.onSetActiveSetType,
                        modifier = rowModifier,
                    )
                }
            }
            if (state.allSetsDone) {
                item(key = "all-done") { AllSetsDoneBanner(Modifier.padding(bottom = spacing.sm)) }
            }
            item(key = "add-set") {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    TextButton(onClick = actions.onAddSet) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.workout_add_set))
                    }
                    TextButton(onClick = actions.onAddWarmUpSet) {
                        Icon(Icons.Outlined.Whatshot, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.workout_add_warm_up))
                    }
                }
            }
            item(key = "add-exercise") {
                OutlinedButton(
                    onClick = exerciseRequests.onAdd,
                    modifier = Modifier
                        .padding(top = spacing.md)
                        .fillMaxWidth()
                        .heightIn(min = Dimens.minTouchTarget),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.PlaylistAdd,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.workout_add_exercise))
                }
            }
        }
    }
}
