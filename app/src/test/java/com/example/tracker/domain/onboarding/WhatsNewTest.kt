package com.example.tracker.domain.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {

    @Test
    fun showsTheLatestAnnouncementOnceOnboardingIsDone() {
        assertTrue(WhatsNew.shouldShow(lastSeen = WhatsNew.NONE, onboardingDone = true))
    }

    @Test
    fun waitsUntilOnboardingIsDone() {
        assertFalse(WhatsNew.shouldShow(lastSeen = WhatsNew.NONE, onboardingDone = false))
    }

    @Test
    fun neverShowsAnAnnouncementTwice() {
        assertFalse(WhatsNew.shouldShow(lastSeen = WhatsNew.LATEST, onboardingDone = true))
    }
}
