package com.example.tracker.ui.program.aiimport

import com.example.tracker.domain.program.ProgramDraft
import com.example.tracker.domain.program.ProgramImportError

/** Everything the "Import with AI" screen renders. */
data class ProgramImportUiState(
    /** The JSON the user pasted, as typed. */
    val input: String = "",
    val check: ImportCheck = ImportCheck.Empty,
    val isSaving: Boolean = false,
) {
    val canImport: Boolean get() = check is ImportCheck.Valid && !isSaving
}

/** What the pasted text amounts to, checked as the user pastes or edits it. */
sealed interface ImportCheck {
    /** Nothing pasted yet. */
    data object Empty : ImportCheck

    /** Never empty. */
    data class Invalid(val errors: List<ProgramImportError>) : ImportCheck

    /** A program ready to save, shown as a preview first. */
    data class Valid(val draft: ProgramDraft) : ImportCheck
}
