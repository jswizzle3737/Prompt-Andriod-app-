package com.example.review

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException

/**
 * Wraps the Google Play In-App Review API and the direct Google Play Store listing redirect.
 *
 * Per Google Play In-App Review guidelines:
 * - Automatic flows invoke [requestAndLaunchInAppReview] quietly at natural milestones and never
 *   surface error UI or alter normal app navigation on failure/quota suppression.
 * - Explicit user-tapped actions (such as Settings -> Help -> Rate & review) call
 *   [openPlayStoreListing] directly so the user never hits a silent Play quota no-op.
 */
object InAppReviewManager {
    private const val TAG = "InAppReviewManager"

    /**
     * Requests a [com.google.android.play.core.review.ReviewInfo] token and launches the Play
     * In-App Review flow. Returns `true` if the API flow completed without throwing (Play does not
     * disclose whether the sheet was displayed or submitted).
     */
    suspend fun requestAndLaunchInAppReview(context: Context): Boolean {
        val activity = context.findActivity() ?: return false
        if (activity.isFinishing || activity.isDestroyed) return false
        return try {
            val manager = ReviewManagerFactory.create(activity.applicationContext)
            val reviewInfo = manager.requestReview()
            if (activity.isFinishing || activity.isDestroyed) return false
            manager.launchReview(activity, reviewInfo)
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.d(TAG, "In-app review unavailable on this device/build: ${e.message}")
            false
        }
    }

    /**
     * Opens the app's Google Play Store listing (Play Store app first, HTTPS browser fallback).
     * Returns `true` if an activity handled the intent.
     */
    fun openPlayStoreListing(context: Context): Boolean {
        val packageName = context.packageName
        val isActivityContext = context.findActivity() != null
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            if (!isActivityContext) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(marketIntent)
            true
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
            ).apply {
                if (!isActivityContext) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(webIntent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
