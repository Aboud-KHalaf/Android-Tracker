package com.example.tracker.testing

import androidx.test.core.app.ApplicationProvider
import com.example.tracker.TrackerApplication
import com.example.tracker.domain.onboarding.WhatsNew
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/**
 * Marks onboarding and the "What's new" announcement as done before the activity starts, for
 * app tests that begin on Home. Order it before the compose rule, which launches the activity.
 */
class SkipOnboardingRule : ExternalResource() {
    override fun before() = runBlocking {
        val settings = ApplicationProvider.getApplicationContext<TrackerApplication>().container.settingsRepository
        settings.setOnboardingDone()
        settings.setLastSeenWhatsNew(WhatsNew.LATEST)
    }
}
