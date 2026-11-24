package com.example.tracker.ui.program.aiimport

import com.example.tracker.R
import com.example.tracker.domain.program.ProgramImportError
import com.example.tracker.domain.program.ProgramImportPrompt
import com.example.tracker.testing.FakeProgramRepository
import com.example.tracker.testing.MainDispatcherRule
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProgramImportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val programs = FakeProgramRepository()

    private fun createViewModel(locale: Locale = Locale.US) = ProgramImportViewModel(programs, locale = { locale })

    @Test
    fun prompt_asksTheChatToTalkInTheAppsLanguage() {
        assertTrue(createViewModel(Locale.forLanguageTag("ar")).prompt.contains("Talk to me in Arabic"))
    }

    @Test
    fun startsEmptyAndCantImport() {
        val state = createViewModel().uiState.value

        assertEquals(ImportCheck.Empty, state.check)
        assertFalse(state.canImport)
    }

    @Test
    fun onInputChange_validJson_showsThePreview() {
        val viewModel = createViewModel()

        viewModel.onInputChange(ProgramImportPrompt.EXAMPLE_JSON)

        val state = viewModel.uiState.value
        assertEquals(ProgramImportPrompt.EXAMPLE_JSON, state.input)
        assertEquals("Upper / Lower", (state.check as ImportCheck.Valid).draft.name)
        assertTrue(state.canImport)
    }

    @Test
    fun onInputChange_invalidJson_listsTheProblems() {
        val viewModel = createViewModel()

        viewModel.onInputChange("""{ "name": "Empty", "days": [] }""")

        assertEquals(ImportCheck.Invalid(listOf(ProgramImportError.NoDays)), viewModel.uiState.value.check)
        assertFalse(viewModel.uiState.value.canImport)
    }

    @Test
    fun onInputChange_blank_isEmptyRatherThanAnError() {
        val viewModel = createViewModel()
        viewModel.onInputChange("nonsense")

        viewModel.onInputChange("  ")

        assertEquals(ImportCheck.Empty, viewModel.uiState.value.check)
    }

    @Test
    fun onImport_savesTheDraftAndOpensTheProgram() = runTest {
        val viewModel = createViewModel()
        viewModel.onInputChange(ProgramImportPrompt.EXAMPLE_JSON)

        viewModel.onImport()

        assertEquals(ProgramImportEvent.Imported("imported-1"), viewModel.events.first())
        assertEquals(listOf("Upper / Lower"), programs.imported.map { it.name })
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun onImport_withoutAValidProgram_doesNothing() {
        val viewModel = createViewModel()
        viewModel.onInputChange("not json")

        viewModel.onImport()

        assertTrue(programs.imported.isEmpty())
    }

    @Test
    fun onImport_failure_showsMessageAndAllowsRetry() = runTest {
        programs.writeError = IllegalStateException("disk full")
        val viewModel = createViewModel()
        viewModel.onInputChange(ProgramImportPrompt.EXAMPLE_JSON)

        viewModel.onImport()

        assertEquals(ProgramImportEvent.ShowMessage(R.string.program_import_error_save), viewModel.events.first())
        assertTrue(viewModel.uiState.value.canImport)
    }
}
