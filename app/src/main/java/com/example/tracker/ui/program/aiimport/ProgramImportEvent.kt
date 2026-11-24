package com.example.tracker.ui.program.aiimport

import androidx.annotation.StringRes

/** One-off effects the "Import with AI" screen handles once. */
sealed interface ProgramImportEvent {
    /** The program was saved; open it. */
    data class Imported(val programId: String) : ProgramImportEvent

    data class ShowMessage(@StringRes val messageRes: Int) : ProgramImportEvent
}
