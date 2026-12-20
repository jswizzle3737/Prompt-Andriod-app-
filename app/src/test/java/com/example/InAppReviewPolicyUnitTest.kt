package com.example

import com.example.model.AppSettings
import com.example.review.InAppReviewPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InAppReviewPolicyUnitTest {

    private val dayMs = 24L * 60L * 60L * 1000L
    private val baseTime = 1_750_000_000_000L

    @Test
    fun blocksBeforeMinimumOptimizations() {
        val settings = AppSettings(
            firstLaunchEpochMs = baseTime - 10 * dayMs,
            completedOptimizationsCount = InAppReviewPolicy.MIN_COMPLETED_OPTIMIZATIONS - 1
        )
        assertFalse(InAppReviewPolicy.shouldRequestInAppReview(settings, baseTime))
    }

    @Test
    fun blocksOnDayZeroBeforeFastTrackThreshold() {
        val settings = AppSettings(
            firstLaunchEpochMs = baseTime - dayMs,
            completedOptimizationsCount = InAppReviewPolicy.MIN_COMPLETED_OPTIMIZATIONS
        )
        assertFalse(InAppReviewPolicy.shouldRequestInAppReview(settings, baseTime))
    }

    @Test
    fun allowsAfterMinimumDaysAndOptimizations() {
        val settings = AppSettings(
            firstLaunchEpochMs = baseTime - InAppReviewPolicy.MIN_DAYS_BEFORE_FIRST_PROMPT * dayMs,
            completedOptimizationsCount = InAppReviewPolicy.MIN_COMPLETED_OPTIMIZATIONS
        )
        assertTrue(InAppReviewPolicy.shouldRequestInAppReview(settings, baseTime))
    }

    @Test
    fun allowsFastTrackForPowerUsers() {
        val settings = AppSettings(
            firstLaunchEpochMs = baseTime,
            completedOptimizationsCount = InAppReviewPolicy.FAST_TRACK_OPTIMIZATIONS
        )
        assertTrue(InAppReviewPolicy.shouldRequestInAppReview(settings, baseTime))
    }

    @Test
    fun enforcesCooldownBetweenPrompts() {
        val recent = AppSettings(
            firstLaunchEpochMs = baseTime - 40 * dayMs,
            completedOptimizationsCount = 15,
            lastReviewPromptEpochMs = baseTime - (InAppReviewPolicy.COOLDOWN_DAYS - 1) * dayMs,
            reviewPromptCount = 1
        )
        assertFalse(InAppReviewPolicy.shouldRequestInAppReview(recent, baseTime))

        val cooledDown = recent.copy(
            lastReviewPromptEpochMs = baseTime - InAppReviewPolicy.COOLDOWN_DAYS * dayMs
        )
        assertTrue(InAppReviewPolicy.shouldRequestInAppReview(cooledDown, baseTime))
    }

    @Test
    fun respectsLifetimePromptCap() {
        val capped = AppSettings(
            firstLaunchEpochMs = baseTime - 365 * dayMs,
            completedOptimizationsCount = 100,
            lastReviewPromptEpochMs = baseTime - 90 * dayMs,
            reviewPromptCount = InAppReviewPolicy.MAX_LIFETIME_PROMPTS
        )
        assertFalse(InAppReviewPolicy.shouldRequestInAppReview(capped, baseTime))
    }
}
