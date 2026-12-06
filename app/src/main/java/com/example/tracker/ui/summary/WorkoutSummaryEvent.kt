package com.example.tracker.ui.summary

import androidx.annotation.StringRes

/** One-off effects the workout summary handles once. */
sealed interface WorkoutSummaryEvent {
    /** The workout was deleted; leave the screen. */
    data object Deleted : WorkoutSummaryEvent

    data class ShowMessage(@StringRes val messageRes: Int) : WorkoutSummaryEvent
}
