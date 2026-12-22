package com.example

import com.example.model.withRetiredModelsReplaced
import com.example.data.BackupBundleV2
import com.example.data.BackupManager
import com.example.data.db.PromptDatabase
import com.example.domain.DiffOp
import com.example.domain.OptimizationRequest
import com.example.domain.PromptCoachingEngine
import com.example.domain.PromptEngine
import com.example.domain.ScorerAndDiff
import com.example.domain.SecretsGuard
import com.example.model.BackupConflictStrategy
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.PromptWorkflow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreDomainUnitTest {

    @Test
    fun secretsGuard_detectsAndRedactsCredentials() {
        val sample = "Use key sk-proj-ABCDEFGHIJKLMNOPQRSTUVWXYZ123456 and AIzaSyD1234567890abcdefghijklmnopqrstuv"
        val detected = SecretsGuard.detectSecrets(sample)
        assertTrue(detected.any { it.contains("AI provider API key") })
        assertTrue(detected.any { it.contains("Google API key") })
        assertTrue(SecretsGuard.hasCredentials(sample))

        val redacted = SecretsGuard.redactCredentials(sample)
        assertFalse(redacted.contains("sk-proj-"))
        assertFalse(redacted.contains("AIzaSyD"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun secretsGuard_masksAndRestoresPiiRoundTrip() {
        val raw = "Contact alice@example.com or 555-234-5678 regarding ticket."
        val masked = SecretsGuard.maskSensitive(raw)
        assertTrue(masked.changed)
        assertFalse(masked.text.contains("alice@example.com"))
        assertFalse(masked.text.contains("555-234-5678"))

        val restored = masked.restore("Rewritten: ${masked.text}")
        assertTrue(restored.contains("alice@example.com"))
        assertTrue(restored.contains("555-234-5678"))
    }

    @Test
    fun secretsGuard_cleansGatewayKeys() {
        val cleaned = SecretsGuard.cleanGatewayKey("  \"Authorization: Bearer sk-test-12345\"  ")
        assertEquals("sk-test-12345", cleaned)
    }

    @Test
    fun promptEngine_extractsAndFillsTemplateVariablesCaseInsensitively() {
        val tpl = "Write a {{Tone}} email to {{Recipient}} about {{tone}} updates."
        val vars = PromptEngine.extractVariables(tpl)
        assertEquals(listOf("Tone", "Recipient"), vars)

        val filled = PromptEngine.fillTemplate(tpl, mapOf("tone" to "direct", "recipient" to "Alex"))
        assertEquals("Write a direct email to Alex about direct updates.", filled)
    }

    @Test
    fun promptEngine_choosesAppropriateFrameworkAndNormalizesLabels() {
        assertEquals(
            "gc-review",
            PromptEngine.chooseFramework("Review this NDA contract clause for liability", PromptEngine.DEFAULT_FRAMEWORKS)
        )
        assertEquals(
            "chain-of-thought",
            PromptEngine.chooseFramework("Debug the root cause of this crash", PromptEngine.DEFAULT_FRAMEWORKS)
        )
        assertEquals(
            listOf("Favorite", "coding", "Work"),
            PromptEngine.normalizeLabels("#Favorite, coding, favorite,  Work ; ;")
        )
    }

    @Test
    fun promptEngine_offlineOptimizationProducesStructuredOutput() {
        val req = OptimizationRequest(
            draft = "Explain why our Kotlin coroutine leaks memory in ViewModel",
            frameworkId = "auto"
        )
        val (optimized, fw) = PromptEngine.generateOfflineOptimization(req)
        assertTrue(optimized.contains("Kotlin coroutine"))
        assertTrue(optimized.length > req.draft.length)
        assertEquals("smart-expand", fw.id)
    }

    @Test
    fun scorerAndDiff_scoresStrongVsWeakPromptsAndComputesDiff() {
        val weak = ScorerAndDiff.scorePrompt("write stuff about things")
        val strong = ScorerAndDiff.scorePrompt(
            """
            Act as a senior Kotlin engineer.
            Context: We are refactoring our local database layer.
            1. List constraints and edge cases.
            2. Output format: Markdown table with verification checks and success criteria.
            """.trimIndent()
        )
        assertNotNull(weak.score)
        assertNotNull(strong.score)
        assertTrue(strong.score!! > weak.score!!)

        val diff = ScorerAndDiff.computeWordDiff("write good code", "write clean Kotlin code")
        val stats = ScorerAndDiff.computeDiffStats(diff)
        assertTrue(diff.any { it.op == DiffOp.INSERT && it.text.contains("Kotlin") })
        assertTrue(stats.addedWords >= 2)
        assertTrue(stats.removedWords >= 1)
        assertTrue(stats.unchangedWords >= 2)

        val eval = ScorerAndDiff.evaluateRewrite("make stuff better", "Provide a concise checklist.")
        assertTrue(eval.vagueBefore > eval.vagueAfter)
    }

    @Test
    fun coachingEngine_offlineVariantsUseValidDistinctFrameworks() {
        val req = OptimizationRequest(draft = "Plan a migration from SQLite to Room without losing data")
        val variants = PromptCoachingEngine.generateOfflineVariants(req, PromptEngine.DEFAULT_FRAMEWORKS)
        assertEquals(3, variants.size)
        assertEquals(listOf("concise", "structured", "reasoning"), variants.map { it.id })
        assertTrue(variants.all { it.text.isNotBlank() })
        assertEquals(3, variants.map { it.text }.toSet().size)
    }

    @Test
    fun coachingEngine_parsesClarifyAndVariantsJsonWithOrWithoutFences() {
        val clarifyRaw = """
            ```json
            [
              {"id": "aud", "question": "Who is the audience?", "options": ["Devs", "Execs", "Users"]},
              {"id": "bad", "question": "Missing options", "options": ["Only one"]}
            ]
            ```
        """.trimIndent()
        val parsedQuestions = PromptCoachingEngine.parseClarifyingQuestionsJson(clarifyRaw)
        assertEquals(1, parsedQuestions.size)
        assertEquals("aud", parsedQuestions[0].id)
        assertEquals(3, parsedQuestions[0].options.size)

        val variantsRaw = """
            Here are your variants:
            [
              {"id":"concise","styleLabel":"Concise","summary":"Short version","text":"Fix the bug cleanly."},
              {"id":"structured","styleLabel":"Structured","summary":"Full spec","text":"Role: Engineer. Task: Fix bug."}
            ]
        """.trimIndent()
        val parsedVariants = PromptCoachingEngine.parseVariantsJson(variantsRaw)
        assertEquals(2, parsedVariants.size)
        assertEquals("Concise", parsedVariants[0].styleLabel)
        assertEquals("Role: Engineer. Task: Fix bug.", parsedVariants[1].text)

        assertTrue(PromptCoachingEngine.parseClarifyingQuestionsJson("not json").isEmpty())
        assertTrue(PromptCoachingEngine.parseVariantsJson("{}").isEmpty())
    }

    @Test
    fun backupAndDatabaseHelpers_handleConflictsAndFtsSanitization() {
        assertEquals("item_1", BackupManager.resolveConflictId("item_1", exists = false, strategy = BackupConflictStrategy.SKIP))
        assertNull(BackupManager.resolveConflictId("item_1", exists = true, strategy = BackupConflictStrategy.SKIP))
        assertEquals("item_1", BackupManager.resolveConflictId("item_1", exists = true, strategy = BackupConflictStrategy.OVERWRITE))
        val kept = BackupManager.resolveConflictId("item_1", exists = true, strategy = BackupConflictStrategy.KEEP_BOTH)
        assertNotNull(kept)
        assertNotEquals("item_1", kept)
        assertTrue(kept!!.startsWith("item_1_"))

        assertEquals("kotlin* room* fts4*", PromptDatabase.buildFtsQuery("kotlin \"room\" (fts4):*"))
        assertEquals("", PromptDatabase.buildFtsQuery("   ***   "))
    }

    @Test
    fun aiProviderClient_resolvesGatewayChatUrlsCorrectly() {
        val client = com.example.network.AiProviderClient()
        // Standard bare URL
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", client.resolveGatewayChatUrl("http://127.0.0.1:11434"))
        // Trailing slash
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", client.resolveGatewayChatUrl("http://127.0.0.1:11434/"))
        // Already ends with /v1
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", client.resolveGatewayChatUrl("http://127.0.0.1:11434/v1"))
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", client.resolveGatewayChatUrl("http://127.0.0.1:11434/v1/"))
        // Full endpoint supplied
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", client.resolveGatewayChatUrl("http://127.0.0.1:11434/v1/chat/completions"))
        // Remote HTTPS gateway
        assertEquals("https://my-proxy.com/api/v1/chat/completions", client.resolveGatewayChatUrl("https://my-proxy.com/api/v1"))

        // Remote cleartext HTTP must throw
        var threw = false
        try {
            client.resolveGatewayChatUrl("http://insecure-remote.example.com:8080")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun providerSettings_retiredModelsAreReplacedWithCurrentDefaults() {
        val defaults = com.example.model.ProviderSettings()
        assertEquals(defaults, defaults.withRetiredModelsReplaced())
        val old = defaults.copy(
            anthropicModel = "claude-3-5-sonnet-20241022",
            openAiModel = "gpt-4o-mini",
            geminiModel = "gemini-2.5-flash"
        )
        assertEquals(defaults, old.withRetiredModelsReplaced())
        val custom = defaults.copy(openAiModel = "my-custom-model")
        assertEquals("my-custom-model", custom.withRetiredModelsReplaced().openAiModel)
    }

    @Test
    fun emailEngine_generatesStructuredOfflineDraft() {
        val style = com.example.domain.EmailEngine.DEFAULT_STYLE_PRESETS.first()
        val reply = com.example.domain.EmailEngine.generateOfflineEmail(
            task = com.example.domain.EmailTask.REPLY,
            incomingEmail = "Can you send the Q3 report by Friday?",
            notes = "Will send by Thursday 3pm",
            currentDraft = "",
            stylePreset = style
        )
        assertTrue(reply.isNotBlank())
        assertTrue(reply.contains("Thursday 3pm") || reply.contains("Friday"))

        val compose = com.example.domain.EmailEngine.generateOfflineEmail(
            task = com.example.domain.EmailTask.COMPOSE,
            incomingEmail = "",
            notes = "Announce product launch date for next Tuesday",
            currentDraft = "",
            stylePreset = style
        )
        assertTrue(compose.isNotBlank())
        assertTrue(compose.contains("next Tuesday") || compose.contains("Subject:"))
    }

    @Test
    fun scorerAndDiff_computesSideBySideDiffAlignments() {
        val rows = ScorerAndDiff.computeSideBySideDiff(
            original = "Line 1\nLine 2\nLine 3",
            revised = "Line 1\nLine 2 modified\nLine 3"
        )
        assertEquals(3, rows.size)
        assertEquals(com.example.domain.LineDiffKind.UNCHANGED, rows[0].kind)
        assertEquals(com.example.domain.LineDiffKind.MODIFIED, rows[1].kind)
        assertEquals(com.example.domain.LineDiffKind.UNCHANGED, rows[2].kind)
    }

    @Test
    fun backupManager_previewMerge_reportsNewConflictsOrphansAndStrategies() {
        val bundle = BackupBundleV2(
            library = listOf(
                LibraryEntry(id = "lib-existing", title = "Code Review", text = "Updated body"),
                LibraryEntry(id = "lib-new", title = "Release Notes", text = "New body")
            ),
            memoryProjects = listOf(
                MemoryProject(id = "proj-1", name = "Android")
            ),
            memoryEntries = listOf(
                MemoryEntry(id = "mem-valid", projectId = "proj-1", title = "Stack", text = "Kotlin"),
                MemoryEntry(id = "mem-orphan", projectId = "missing-proj", title = "Orphan", text = "Unlinked")
            )
        )

        val skipPreview = BackupManager.previewMerge(
            bundle = bundle,
            existingLibraryIds = setOf("lib-existing"),
            existingProjectIds = emptySet(),
            existingMemoryIds = emptySet(),
            existingFrameworkIds = emptySet(),
            existingStyleIds = emptySet(),
            existingHistoryIds = emptySet(),
            strategy = BackupConflictStrategy.SKIP
        )
        assertEquals(3, skipPreview.totalNew)
        assertEquals(2, skipPreview.totalSkipped) // lib-existing + mem-orphan
        assertEquals(0, skipPreview.totalOverwrites)
        assertEquals(listOf("Code Review"), skipPreview.conflictingPromptTitles)

        val overwritePreview = BackupManager.previewMerge(
            bundle = bundle,
            existingLibraryIds = setOf("lib-existing"),
            existingProjectIds = emptySet(),
            existingMemoryIds = emptySet(),
            existingFrameworkIds = emptySet(),
            existingStyleIds = emptySet(),
            existingHistoryIds = emptySet(),
            strategy = BackupConflictStrategy.OVERWRITE
        )
        assertEquals(1, overwritePreview.totalOverwrites)
        assertEquals(1, overwritePreview.totalSkipped) // only mem-orphan skipped
        assertEquals(4, overwritePreview.totalWillImport)

        val keepBothPreview = BackupManager.previewMerge(
            bundle = bundle,
            existingLibraryIds = setOf("lib-existing"),
            existingProjectIds = emptySet(),
            existingMemoryIds = emptySet(),
            existingFrameworkIds = emptySet(),
            existingStyleIds = emptySet(),
            existingHistoryIds = emptySet(),
            strategy = BackupConflictStrategy.KEEP_BOTH
        )
        assertEquals(1, keepBothPreview.totalDuplicates)
        assertEquals(4, keepBothPreview.totalWillImport)
    }

    @Test
    fun promptEngine_sanitizesWorkflowStepsAndResolvesActionLabels() {
        val raw = listOf(" IMPROVE ", "invalid_step", "Grammar", "shorten", "expand", "professional", "technical", "legal")
        val cleaned = PromptEngine.sanitizeWorkflowSteps(raw)
        assertEquals(PromptEngine.MAX_WORKFLOW_STEPS, cleaned.size)
        assertEquals(listOf("improve", "grammar", "shorten", "expand", "professional", "technical"), cleaned)
        assertEquals("Fix grammar", PromptEngine.quickActionLabel("grammar"))
        assertEquals(3, PromptEngine.DEFAULT_WORKFLOWS.size)
        assertTrue(PromptEngine.DEFAULT_WORKFLOWS.all { it.isDefault })
    }

    @Test
    fun backupManager_previewMerge_tracksCustomWorkflows() {
        val bundle = BackupBundleV2(
            workflows = listOf(
                PromptWorkflow(id = "wf-existing", name = "Existing Flow", steps = listOf("improve")),
                PromptWorkflow(id = "wf-launch", name = "Launch Brief", steps = listOf("grammar", "professional"))
            )
        )
        val preview = BackupManager.previewMerge(
            bundle = bundle,
            existingLibraryIds = emptySet(),
            existingProjectIds = emptySet(),
            existingMemoryIds = emptySet(),
            existingFrameworkIds = emptySet(),
            existingStyleIds = emptySet(),
            existingHistoryIds = emptySet(),
            strategy = BackupConflictStrategy.SKIP,
            existingWorkflowIds = setOf("wf-existing")
        )
        val wfCategory = preview.categories.find { it.label == "Workflows" }
        assertNotNull(wfCategory)
        assertEquals(1, wfCategory!!.newCount)
        assertEquals(1, wfCategory.skippedCount)
    }

    @Test
    fun customInstruction_reachesOfflineAndProviderPromptsWithoutAnActionId() {
        val req = OptimizationRequest(
            draft = "write a launch post",
            customInstruction = "Audience -> alice@example.com",
            outputLanguage = "French"
        )

        assertTrue(PromptEngine.generateOfflineOptimization(req).first.contains("Audience -> alice@example.com"))

        val (system, user, _) = PromptEngine.buildProviderPrompts(req)
        assertTrue(user.contains("Audience -> alice@example.com"))
        // Only the user message is masked for emails and phone numbers, so typed answers must stay out of here.
        assertFalse(system.contains("alice@example.com"))
        assertTrue(system.contains("answer in French"))
    }

    @Test
    fun offlineTraitFix_makesEveryMissingTraitPass() {
        ScorerAndDiff.scorePrompt("hello").missed.forEach { trait ->
            val fixed = "hello\n\n" + PromptCoachingEngine.buildOfflineTraitFix(trait)
            assertTrue(trait.id, ScorerAndDiff.scorePrompt(fixed).hit.any { it.id == trait.id })
        }
    }
}
