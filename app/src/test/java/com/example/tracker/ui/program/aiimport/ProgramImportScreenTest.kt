package com.example.tracker.ui.program.aiimport

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.tracker.domain.program.ProgramImportError
import com.example.tracker.domain.program.ProgramImportPrompt
import com.example.tracker.domain.program.ProgramJson
import com.example.tracker.domain.program.ProgramJsonResult
import com.example.tracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ProgramImportScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(uiState: ProgramImportUiState, actions: ProgramImportActions = ProgramImportActions()) {
        compose.setContent { TrackerTheme { ProgramImportScreen(uiState = uiState, actions = actions) } }
    }

    @Test
    fun copyPrompt_isOfferedFirst() {
        var copies = 0
        show(ProgramImportUiState(), ProgramImportActions(onCopyPrompt = { copies++ }))

        compose.onNodeWithText("Copy prompt").performClick()

        assertEquals(1, copies)
        compose.onNodeWithText("Create program").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun validProgram_isPreviewedAndCanBeImported() {
        val draft = (ProgramJson.parse(ProgramImportPrompt.EXAMPLE_JSON) as ProgramJsonResult.Valid).draft
        var imports = 0
        show(
            ProgramImportUiState(input = ProgramImportPrompt.EXAMPLE_JSON, check = ImportCheck.Valid(draft)),
            ProgramImportActions(onImport = { imports++ }),
        )

        compose.onNodeWithText("Ready to import").performScrollTo()
        compose.onNodeWithText("3 days · 5 exercises").assertExists()
        compose.onNodeWithText("Upper A · Monday").performScrollTo()
        compose.onNodeWithText("Conditioning · Any day").performScrollTo()
        compose.onNodeWithText("Create program").performScrollTo().assertIsEnabled().performClick()

        assertEquals(1, imports)
    }

    @Test
    fun invalidProgram_listsWhatToFix() {
        show(
            ProgramImportUiState(
                input = "{}",
                check = ImportCheck.Invalid(
                    listOf(ProgramImportError.MissingProgramName, ProgramImportError.DuplicateWeekday(DayOfWeek.MONDAY)),
                ),
            ),
        )

        compose.onNodeWithText("• The program has no name.").performScrollTo()
        compose.onNodeWithText("• More than one day is on Monday.").performScrollTo()
        compose.onNodeWithText("Create program").performScrollTo().assertIsNotEnabled()
    }
}
