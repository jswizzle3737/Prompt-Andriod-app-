package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.example.MainActivity
import com.example.QuickLibrarySheetActivity
import com.example.R
import com.example.data.PromptRepository
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.model.LibraryEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Material 3 Home Screen Widget showing Quick Optimize, Email Reply, Quick Library Search,
 * and up to 3 pinned (Favorite) or recent prompts for one-tap copy or {{variable}} filling.
 */
class PromptHomeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val pinned = loadPinnedPrompts(appContext)
                for (widgetId in appWidgetIds) {
                    val views = buildRemoteViews(appContext, widgetId, pinned)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update home widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_COPY_PINNED_PROMPT) {
            val entryId = intent.getStringExtra(EXTRA_ENTRY_ID)?.trim().orEmpty()
            if (entryId.isEmpty()) return
            val pendingResult = goAsync()
            val appContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val repo = PromptRepository.getInstance(appContext)
                    val entry = repo.getLibraryById(entryId) ?: return@launch
                    val isSensitive = SecretsGuard.hasCredentials(entry.text)
                    withContext(Dispatchers.Main) {
                        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = ClipData.newPlainText(entry.title, entry.text)
                        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            clip.description.extras = PersistableBundle().apply {
                                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                            }
                        }
                        cm?.setPrimaryClip(clip)
                        Toast.makeText(
                            appContext,
                            appContext.getString(R.string.widget_copied_toast, entry.title),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to copy pinned prompt from widget", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    private suspend fun loadPinnedPrompts(context: Context): List<LibraryEntry> {
        val repo = PromptRepository.getInstance(context)
        val all = repo.library.first()
        if (all.isEmpty()) return emptyList()
        val favorites = all.filter { entry ->
            entry.labels.any { it.equals("Favorite", ignoreCase = true) }
        }
        val ordered = if (favorites.isNotEmpty()) {
            favorites + all.filterNot { fav -> favorites.any { it.id == fav.id } }
        } else {
            all
        }
        return ordered.take(3)
    }

    private fun buildRemoteViews(
        context: Context,
        widgetId: Int,
        pinned: List<LibraryEntry>
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prompt_home)

        // Header -> open Studio
        val studioIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_STUDIO
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val studioPi = PendingIntent.getActivity(
            context,
            widgetId * 10 + 1,
            studioIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_title, studioPi)
        views.setOnClickPendingIntent(R.id.widget_quick_optimize, studioPi)

        // Email Reply action
        val emailIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_EMAIL
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val emailPi = PendingIntent.getActivity(
            context,
            widgetId * 10 + 2,
            emailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_quick_email, emailPi)

        // Quick Library Search sheet
        val searchIntent = Intent(context, QuickLibrarySheetActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val searchPi = PendingIntent.getActivity(
            context,
            widgetId * 10 + 3,
            searchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_search_btn, searchPi)
        views.setOnClickPendingIntent(R.id.widget_empty_state, studioPi)

        val hasFavorites = pinned.any { e -> e.labels.any { it.equals("Favorite", ignoreCase = true) } }
        views.setTextViewText(
            R.id.widget_section_label,
            context.getString(
                if (hasFavorites) R.string.widget_pinned_heading else R.string.widget_recent_heading
            )
        )

        val slots = listOf(
            SlotIds(R.id.widget_slot_1, R.id.widget_slot_1_title, R.id.widget_slot_1_preview, R.id.widget_slot_1_badge),
            SlotIds(R.id.widget_slot_2, R.id.widget_slot_2_title, R.id.widget_slot_2_preview, R.id.widget_slot_2_badge),
            SlotIds(R.id.widget_slot_3, R.id.widget_slot_3_title, R.id.widget_slot_3_preview, R.id.widget_slot_3_badge)
        )

        if (pinned.isEmpty()) {
            views.setViewVisibility(R.id.widget_empty_state, View.VISIBLE)
            slots.forEach { slot -> views.setViewVisibility(slot.containerId, View.GONE) }
        } else {
            views.setViewVisibility(R.id.widget_empty_state, View.GONE)
            slots.forEachIndexed { index, slot ->
                val entry = pinned.getOrNull(index)
                if (entry == null) {
                    views.setViewVisibility(slot.containerId, View.GONE)
                } else {
                    val isFav = entry.labels.any { it.equals("Favorite", ignoreCase = true) }
                    val vars = PromptEngine.extractVariables(entry.text)
                    val titlePrefix = if (isFav) "★ " else ""
                    views.setViewVisibility(slot.containerId, View.VISIBLE)
                    views.setTextViewText(slot.titleId, "$titlePrefix${entry.title}")
                    views.setTextViewText(slot.previewId, entry.text.replace('\n', ' ').trim())
                    views.setTextViewText(
                        slot.badgeId,
                        if (vars.isNotEmpty()) "{{${vars.size}}}" else context.getString(R.string.action_copy)
                    )

                    val clickPi = if (vars.isNotEmpty()) {
                        val fillIntent = Intent(context, QuickLibrarySheetActivity::class.java).apply {
                            putExtra(QuickLibrarySheetActivity.EXTRA_PREFILL_ENTRY_ID, entry.id)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        PendingIntent.getActivity(
                            context,
                            widgetId * 10 + 4 + index,
                            fillIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    } else {
                        val copyIntent = Intent(context, PromptHomeWidgetProvider::class.java).apply {
                            action = ACTION_COPY_PINNED_PROMPT
                            putExtra(EXTRA_ENTRY_ID, entry.id)
                        }
                        PendingIntent.getBroadcast(
                            context,
                            widgetId * 10 + 4 + index,
                            copyIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    }
                    views.setOnClickPendingIntent(slot.containerId, clickPi)
                }
            }
        }

        return views
    }

    private data class SlotIds(
        val containerId: Int,
        val titleId: Int,
        val previewId: Int,
        val badgeId: Int
    )

    companion object {
        private const val TAG = "PromptHomeWidget"
        const val ACTION_COPY_PINNED_PROMPT = "com.example.widget.ACTION_COPY_PINNED_PROMPT"
        const val EXTRA_ENTRY_ID = "extra_entry_id"

        fun requestUpdate(context: Context) {
            val _ = runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val component = ComponentName(appContext, PromptHomeWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val intent = Intent(appContext, PromptHomeWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    appContext.sendBroadcast(intent)
                }
            }
        }
    }
}
