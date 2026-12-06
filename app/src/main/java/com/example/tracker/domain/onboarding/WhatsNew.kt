package com.example.tracker.domain.onboarding

/**
 * "What's new" announcements, each shown once on Home to anyone who reaches this version,
 * whether they updated or installed it fresh (after onboarding). Announcing a new feature is
 * adding an id here and pointing [LATEST] at it.
 */
object WhatsNew {
    /** Nothing seen yet. */
    const val NONE = 0

    /** Building a program with an AI chat; see ProgramImportPrompt. */
    const val AI_PROGRAM_IMPORT = 1

    const val LATEST = AI_PROGRAM_IMPORT

    /** Whether to announce [LATEST] to someone who last saw [lastSeen]. */
    fun shouldShow(lastSeen: Int, onboardingDone: Boolean): Boolean = onboardingDone && lastSeen < LATEST
}
