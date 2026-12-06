package com.example.tracker.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.tracker.R
import com.example.tracker.ui.theme.spacing

/**
 * Announces building a program with an AI chat and how it works. [onTryIt] and [onDismiss]
 * both close it for good; [onTryIt] also opens the feature.
 */
@Composable
fun WhatsNewDialog(onTryIt: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
        title = { Text(stringResource(R.string.whats_new_ai_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
            ) {
                Text(stringResource(R.string.whats_new_ai_body))
                listOf(
                    R.string.whats_new_ai_step_copy,
                    R.string.whats_new_ai_step_chat,
                    R.string.whats_new_ai_step_paste,
                ).forEachIndexed { index, step -> Step(number = index + 1, text = stringResource(step)) }
            }
        },
        confirmButton = { TextButton(onClick = onTryIt) { Text(stringResource(R.string.whats_new_try_it)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.whats_new_not_now)) } },
    )
}

@Composable
private fun Step(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        Text(
            text = stringResource(R.string.whats_new_step_number, number),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}
