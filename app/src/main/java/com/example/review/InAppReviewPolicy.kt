package com.example.review

import com.example.model.AppSettings

/**
 * Pure, testable policy governing when to request Google Play's In-App Review sheet.
 *
 * Follows Google Play In-App Review guidelines:
 * - Trigger only after the user has experienced meaningful value (completed optimizations).
 * - Enforce a strict cooldown and lifetime cap so users are never nagged.
 * - Never gate or filter reviews with opinion questions beforehand.
 */
object InAppReviewPolicy {
    const val MIN_COMPLETED_OPTIMIZATIONS = 5
    const val FAST_TRACK_OPTIMIZATIONS = 8
    const val MIN_DAYS_BEFORE_FIRST_PROMPT = 2L
    const val COOLDOWN_DAYS = 30L
    const val MAX_LIFETIME_PROMPTS = 3

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun shouldRequestInAppReview(settings: AppSettings, nowMs: Long): Boolean {
        if (settings.completedOptimizationsCount < MIN_COMPLETED_OPTIMIZATIONS) return false
        if (settings.reviewPromptCount >= MAX_LIFETIME_PROMPTS) return false

        if (settings.lastReviewPromptEpochMs > 0L) {
            val elapsedSinceLast = nowMs - settings.lastReviewPromptEpochMs
            return elapsedSinceLast >= COOLDOWN_DAYS * DAY_MS
        }

        val elapsedSinceFirstLaunch = if (settings.firstLaunchEpochMs > 0L) {
            nowMs - settings.firstLaunchEpochMs
        } else {
            0L
        }
        return elapsedSinceFirstLaunch >= MIN_DAYS_BEFORE_FIRST_PROMPT * DAY_MS ||
            settings.completedOptimizationsCount >= FAST_TRACK_OPTIMIZATIONS
    }
}
