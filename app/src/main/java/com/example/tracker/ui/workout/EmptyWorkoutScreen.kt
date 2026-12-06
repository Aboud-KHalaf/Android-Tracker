package com.example.tracker.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.tracker.R
import com.example.tracker.ui.common.EmptyState
import com.example.tracker.ui.common.ExerciseOptionUi
import com.example.tracker.ui.common.formatElapsed
import com.example.tracker.ui.theme.Dimens
import com.example.tracker.ui.theme.spacing
import com.example.tracker.ui.theme.tabularNumbers
import com.example.tracker.ui.workout.components.DiscardWorkoutDialog
import com.example.tracker.ui.workout.components.rememberElapsedSeconds

/**
 * A workout in progress with no exercises yet: the clock runs, and the first exercise is one
 * tap away. With nothing logged, ending it discards it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EmptyWorkoutScreen(
    state: ActiveWorkoutUiState.Empty,
    actions: ActiveWorkoutActions,
    exerciseOptions: List<ExerciseOptionUi>,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    var showAddExercise by rememberSaveable { mutableStateOf(false) }
    var showDiscard by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.workoutName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatElapsed(rememberElapsedSeconds(state.startedAt)),
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = actions.onMinimize) {
                        Icon(Icons.Outlined.ExpandMore, contentDescription = stringResource(R.string.workout_minimize))
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showDiscard = true },
                        enabled = !state.isFinishing,
                        modifier = Modifier.padding(end = MaterialTheme.spacing.sm),
                    ) { Text(stringResource(R.string.workout_finish)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                EmptyState(
                    icon = Icons.Outlined.FitnessCenter,
                    title = stringResource(R.string.workout_empty_title),
                    body = stringResource(R.string.workout_empty_body),
                )
                Button(
                    onClick = { showAddExercise = true },
                    modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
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

    ExerciseEditDialogs(
        showAdd = showAddExercise,
        removeName = null,
        options = exerciseOptions,
        actions = actions.exercises,
        onDismissAdd = { showAddExercise = false },
        onDismissRemove = {},
    )

    if (showDiscard) {
        DiscardWorkoutDialog(
            onDiscard = {
                showDiscard = false
                actions.onDiscard()
            },
            onDismiss = { showDiscard = false },
        )
    }
}
