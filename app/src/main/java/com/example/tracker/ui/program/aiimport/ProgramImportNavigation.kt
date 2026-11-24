package com.example.tracker.ui.program.aiimport

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object ProgramImportDestination

fun NavController.navigateToProgramImport() = navigate(ProgramImportDestination) { launchSingleTop = true }

/** [onImported] gets the new program's id. */
fun NavGraphBuilder.programImportScreen(
    onBack: () -> Unit,
    onImported: (programId: String) -> Unit,
) {
    composable<ProgramImportDestination> {
        ProgramImportRoute(onBack = onBack, onImported = onImported)
    }
}
