package com.example.tracker.ui.program.aiimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.tracker.R
import com.example.tracker.TrackerApplication
import com.example.tracker.domain.program.ProgramImportPrompt
import com.example.tracker.domain.program.ProgramJson
import com.example.tracker.domain.program.ProgramJsonResult
import com.example.tracker.domain.repository.ProgramRepository
import com.example.tracker.ui.common.launchCatching
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/**
 * "Import with AI": hands out the prompt for an AI chat, checks the JSON the user pastes back
 * and saves it as a new program. State is exposed as [uiState]; results are sent once through
 * [events].
 */
class ProgramImportViewModel(
    private val programRepository: ProgramRepository,
    locale: () -> Locale = Locale::getDefault,
) : ViewModel() {

    /** For the user to copy into an AI chat; the chat talks to them in the app's language. */
    val prompt: String = ProgramImportPrompt.build(languageName = locale().getDisplayLanguage(Locale.ENGLISH))

    private val _uiState = MutableStateFlow(ProgramImportUiState())
    val uiState: StateFlow<ProgramImportUiState> = _uiState.asStateFlow()

    private val _events = Channel<ProgramImportEvent>(Channel.BUFFERED)
    val events: Flow<ProgramImportEvent> = _events.receiveAsFlow()

    fun onInputChange(text: String) {
        _uiState.update { it.copy(input = text, check = check(text)) }
    }

    fun onImport() {
        val state = _uiState.value
        val draft = (state.check as? ImportCheck.Valid)?.draft ?: return
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launchCatching(
            onError = { _events.send(ProgramImportEvent.ShowMessage(R.string.program_import_error_save)) },
        ) {
            val programId = programRepository.importProgram(draft)
            _events.send(ProgramImportEvent.Imported(programId))
        }.invokeOnCompletion { _uiState.update { it.copy(isSaving = false) } }
    }

    private fun check(text: String): ImportCheck {
        if (text.isBlank()) return ImportCheck.Empty
        return when (val result = ProgramJson.parse(text)) {
            is ProgramJsonResult.Valid -> ImportCheck.Valid(result.draft)
            is ProgramJsonResult.Invalid -> ImportCheck.Invalid(result.errors)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TrackerApplication).container
                ProgramImportViewModel(programRepository = container.programRepository)
            }
        }
    }
}
