package com.example

import com.example.data.BackupBundleV2
import com.example.data.BackupManager
import com.example.model.LibraryEntry
import com.example.model.PromptFramework
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chrome extension <-> Android backup file compatibility. */
class BackupPortabilityUnitTest {

    @Test
    fun extensionLibraryExport_entriesShape_imports() {
        val raw = """
            {"version":1,"entries":[
              {"title":"Summarize","text":"Summarize this thread","labels":["Work","Favorite"],"framework":"rtf"},
              {"title":"","text":"Untitled prompt body"}
            ]}
        """.trimIndent()
        val bundle = BackupManager.parsePlainBundle(raw)
        assertEquals(2, bundle.library.size)
        assertEquals("Summarize", bundle.library[0].title)
        assertEquals(listOf("Work", "Favorite"), bundle.library[0].labels)
        assertTrue(bundle.library[1].title.isNotBlank())
    }

    @Test
    fun extensionLibraryExport_bareArray_imports() {
        val bundle = BackupManager.parsePlainBundle("""[{"title":"A","text":"Alpha"},{"title":"B","text":"Beta"}]""")
        assertEquals(listOf("A", "B"), bundle.library.map { it.title })
        assertTrue(bundle.frameworks.isEmpty())
    }

    @Test
    fun extensionFrameworksExport_bareArray_imports() {
        val bundle = BackupManager.parsePlainBundle(
            """[{"id":"legal-memo","name":"Legal memo","systemPrompt":"Write a memo","template":"{{prompt}}"}]"""
        )
        assertEquals(listOf("legal-memo"), bundle.frameworks.map { it.id })
        assertTrue(bundle.library.isEmpty())
    }

    @Test
    fun extensionLabels_commaString_split() {
        val bundle = BackupManager.parsePlainBundle("""{"entries":[{"title":"T","text":"x","labels":"Work, Draft"}]}""")
        assertEquals(listOf("Work", "Draft"), bundle.library.single().labels)
    }

    @Test
    fun extensionMemoryExport_importsAsPrivateProject_andSkipsExpired() {
        val past = System.currentTimeMillis() - 60_000
        val raw = """
            {"format":"PromptOptimizer.memory.1","name":"Client Alpha","entries":[
              {"title":"Rule","text":"Use Ontario law","type":"Instruction","expires":0,"private":false},
              {"title":"Old","text":"Expired note","type":"Note","expires":$past}
            ]}
        """.trimIndent()
        val bundle = BackupManager.parsePlainBundle(raw)
        val project = bundle.memoryProjects.single()
        assertEquals("Client Alpha", project.name)
        val entry = bundle.memoryEntries.single()
        assertEquals(project.id, entry.projectId)
        assertEquals("Instruction", entry.type)
        assertTrue("imported memory starts private, like the extension", entry.isPrivate)
    }

    @Test
    fun extensionMemoryExport_sameName_sameProjectId() {
        val raw = """{"format":"PromptOptimizer.memory.1","name":"Client Alpha","entries":[{"title":"a","text":"b","type":"Note"}]}"""
        assertEquals(
            BackupManager.parsePlainBundle(raw).memoryProjects.single().id,
            BackupManager.parsePlainBundle(raw).memoryProjects.single().id
        )
    }

    @Test
    fun androidExport_isReadableByExtensionImporters_andRoundTrips() {
        val bundle = BackupBundleV2(
            library = listOf(LibraryEntry(id = "lib_1", title = "Saved", text = "Body", labels = listOf("Work"))),
            frameworks = listOf(
                PromptFramework("rtf", "RTF", "R", "Role", "sys", "{{prompt}}", isDefault = true),
                PromptFramework("custom", "Custom", "C", "Mine", "sys2", "{{prompt}}", isDefault = false)
            )
        )
        val raw = BackupManager.toPortableJson(bundle)
        val root = Json.parseToJsonElement(raw).jsonObject

        // The extension's Library importer reads `entries`; its Frameworks importer reads `frameworks`.
        val entries = root["entries"]!!.jsonArray
        assertEquals("Body", entries.single().jsonObject["text"]!!.jsonPrimitive.content)
        val frameworks = root["frameworks"]!!.jsonArray
        assertEquals("built-in frameworks are not exported to the extension", 1, frameworks.size)
        assertEquals("custom", frameworks.single().jsonObject["id"]!!.jsonPrimitive.content)

        // Android still reads its own file back unchanged.
        val back = BackupManager.parsePlainBundle(raw)
        assertEquals(listOf("lib_1"), back.library.map { it.id })
        assertEquals(listOf("rtf", "custom"), back.frameworks.map { it.id })
    }
}
