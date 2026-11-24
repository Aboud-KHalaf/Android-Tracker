package com.example.tracker.ui.program.aiimport

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tracker.R
import com.example.tracker.domain.program.DayDraft
import com.example.tracker.domain.program.ProgramDraft
import com.example.tracker.domain.program.ProgramImportError
import com.example.tracker.ui.common.ObserveAsEvents
import com.example.tracker.ui.common.currentLocale
import com.example.tracker.ui.common.fullName
import com.example.tracker.ui.plan.components.summary
import com.example.tracker.ui.theme.Dimens
import com.example.tracker.ui.theme.spacing
import kotlinx.coroutines.launch

/** "Import with AI" destination: connects [ProgramImportViewModel] to [ProgramImportScreen]. */
@Composable
fun ProgramImportRoute(
    onBack: () -> Unit,
    onImported: (programId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProgramImportViewModel = viewModel(factory = ProgramImportViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ProgramImportEvent.Imported -> onImported(event.programId)
            is ProgramImportEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(context.getString(event.messageRes))
            }
        }
    }

    ProgramImportScreen(
        uiState = uiState,
        actions = ProgramImportActions(
            onBack = onBack,
            onCopyPrompt = {
                clipboard.setText(AnnotatedString(viewModel.prompt))
                // Android 13+ confirms copies itself.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.program_import_prompt_copied)) }
                }
            },
            onPaste = { clipboard.getText()?.text?.let(viewModel::onInputChange) },
            onInputChange = viewModel::onInputChange,
            onImport = viewModel::onImport,
        ),
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** What the user can do on the "Import with AI" screen. */
data class ProgramImportActions(
    val onBack: () -> Unit = {},
    val onCopyPrompt: () -> Unit = {},
    val onPaste: () -> Unit = {},
    val onInputChange: (String) -> Unit = {},
    val onImport: () -> Unit = {},
)

/** Stateless "Import with AI" screen: copy the prompt, paste the result, check it and import. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramImportScreen(
    uiState: ProgramImportUiState,
    actions: ProgramImportActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.program_import_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            ImportContent(
                uiState = uiState,
                actions = actions,
                modifier = Modifier
                    .widthIn(max = Dimens.maxContentWidth)
                    .verticalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
private fun ImportContent(uiState: ProgramImportUiState, actions: ProgramImportActions, modifier: Modifier = Modifier) {
    val spacing = MaterialTheme.spacing
    Column(
        modifier = modifier.padding(PaddingValues(horizontal = spacing.lg, vertical = spacing.lg)),
        verticalArrangement = Arrangement.spacedBy(spacing.xl),
    ) {
        Step(
            title = stringResource(R.string.program_import_step_prompt_title),
            body = stringResource(R.string.program_import_step_prompt_body),
        ) {
            FilledTonalButton(
                onClick = actions.onCopyPrompt,
                modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Text(stringResource(R.string.program_import_copy_prompt), modifier = Modifier.padding(start = spacing.sm))
            }
        }
        Step(
            title = stringResource(R.string.program_import_step_paste_title),
            body = stringResource(R.string.program_import_step_paste_body),
        ) {
            JsonInput(input = uiState.input, actions = actions)
        }
        when (val check = uiState.check) {
            ImportCheck.Empty -> Unit
            is ImportCheck.Invalid -> ErrorsCard(check.errors)
            is ImportCheck.Valid -> PreviewCard(check.draft)
        }
        Button(
            onClick = actions.onImport,
            enabled = uiState.canImport,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget),
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(ButtonDefaults.IconSize), strokeWidth = spacing.xs / 2)
            } else {
                Text(stringResource(R.string.program_import_confirm))
            }
        }
    }
}

@Composable
private fun Step(title: String, body: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun JsonInput(input: String, actions: ProgramImportActions) {
    Column {
        OutlinedTextField(
            value = input,
            onValueChange = actions.onInputChange,
            label = { Text(stringResource(R.string.program_import_input_label)) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            minLines = INPUT_MIN_LINES,
            maxLines = INPUT_MAX_LINES,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
            TextButton(onClick = actions.onPaste, modifier = Modifier.heightIn(min = Dimens.minTouchTarget)) {
                Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Text(stringResource(R.string.program_import_paste), modifier = Modifier.padding(start = MaterialTheme.spacing.sm))
            }
            if (input.isNotEmpty()) {
                TextButton(
                    onClick = { actions.onInputChange("") },
                    modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
                ) { Text(stringResource(R.string.program_import_clear)) }
            }
        }
    }
}

@Composable
private fun ErrorsCard(errors: List<ProgramImportError>) {
    val spacing = MaterialTheme.spacing
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
                Text(stringResource(R.string.program_import_errors_title), style = MaterialTheme.typography.titleSmall)
            }
            Text(stringResource(R.string.program_import_errors_body), style = MaterialTheme.typography.bodyMedium)
            errors.take(MAX_SHOWN_ERRORS).forEach { error ->
                Text("• ${error.message()}", style = MaterialTheme.typography.bodyMedium)
            }
            if (errors.size > MAX_SHOWN_ERRORS) Text("…", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PreviewCard(draft: ProgramDraft) {
    val spacing = MaterialTheme.spacing
    val separator = stringResource(R.string.separator_dot)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    stringResource(R.string.program_import_preview_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(draft.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(
                    text = pluralStringResource(R.plurals.program_import_day_count, draft.days.size, draft.days.size) +
                        separator + pluralStringResource(R.plurals.exercise_count, draft.exerciseCount, draft.exerciseCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            draft.days.forEach { day -> DayPreview(day) }
            Text(
                stringResource(R.string.program_import_library_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayPreview(day: DayDraft) {
    val weekday = day.dayOfWeek?.fullName(currentLocale()) ?: stringResource(R.string.program_any_day)
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
        Text(
            text = stringResource(R.string.program_day_on_weekday, day.name, weekday),
            style = MaterialTheme.typography.titleSmall,
        )
        day.exercises.forEach { exercise ->
            Text(
                text = exercise.name + stringResource(R.string.separator_dot) + exercise.config.summary(exercise.type),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val INPUT_MIN_LINES = 6
private const val INPUT_MAX_LINES = 12
private const val MAX_SHOWN_ERRORS = 8
