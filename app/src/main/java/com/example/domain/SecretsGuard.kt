package com.example.domain

import java.util.UUID

data class MaskedPayload(
    val text: String,
    val changed: Boolean,
    val restore: (String) -> String
)

object SecretsGuard {

    private val PATTERNS: List<Pair<String, Regex>> = listOf(
        "a FreeLLMAPI key" to Regex("\\bfreellmapi-[A-Za-z0-9_-]{20,}", RegexOption.IGNORE_CASE),
        "an AI provider API key" to Regex("\\bsk-(?:ant-|proj-|or-v1-)?[A-Za-z0-9_-]{20,}"),
        "an AWS access key" to Regex("\\b(?:AKIA|ASIA)[0-9A-Z]{16}\\b"),
        "a GitHub token" to Regex("\\b(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{40,})\\b"),
        "a GitLab token" to Regex("\\bglpat-[A-Za-z0-9_-]{20,}"),
        "a Google API key" to Regex("\\bAIza[0-9A-Za-z_-]{35}\\b"),
        "a Slack token" to Regex("\\bxox[abprs]-[A-Za-z0-9-]{10,}"),
        "a Stripe secret key" to Regex("\\b[rs]k_live_[0-9A-Za-z]{20,}"),
        "a JSON Web Token" to Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}"),
        "a private key" to Regex("-----BEGIN (?:[A-Z]+ )*PRIVATE KEY-----"),
        "a password" to Regex("\\b(?:password|passwd|pwd)\\s*[:=]\\s*\\S{6,}", RegexOption.IGNORE_CASE)
    )

    private val PRIVATE_KEY_BLOCK = Regex(
        "-----BEGIN (?:[A-Z]+ )*PRIVATE KEY-----[\\s\\S]*?(?:-----END (?:[A-Z]+ )*PRIVATE KEY-----|$)"
    )

    private val AUTH_HEADER = Regex(
        "\\b(?:authorization\\s*:\\s*bearer\\s+|(?:api[_-]?key|access[_-]?token|client[_-]?secret)\\s*[:=]\\s*)[^\\s<>,;]{6,}",
        RegexOption.IGNORE_CASE
    )

    private val PII_REGEX = Regex(
        "\\b[\\w.+%-]{1,64}@[\\w.-]{1,190}\\.[a-z]{2,24}\\b|" +
            "(?<!\\w)(?:\\+?1[ .-]?)?(?:\\(\\d{3}\\)[ .-]?|\\d{3}[ .-])\\d{3}[ .-]\\d{4}\\b|" +
            "\\b\\d{3}-\\d{2}-\\d{4}\\b",
        RegexOption.IGNORE_CASE
    )

    fun detectSecrets(text: String): List<String> {
        return PATTERNS.filter { (_, re) -> re.containsMatchIn(text) }.map { it.first }
    }

    fun redactCredentials(original: String): String {
        var text = PRIVATE_KEY_BLOCK.replace(original, "[REDACTED]")
        for ((_, pattern) in PATTERNS) {
            text = pattern.replace(text, "[REDACTED]")
        }
        text = AUTH_HEADER.replace(text, "[REDACTED]")
        return text
    }

    fun maskSensitive(value: String): MaskedPayload {
        var text = redactCredentials(value)
        val table = HashMap<String, String>()
        val ids = HashMap<String, String>()
        val prefix = "PO_${UUID.randomUUID().toString().replace("-", "").take(12)}_"

        text = PII_REGEX.replace(text) { match ->
            val raw = match.value
            val token = ids.getOrPut(raw) {
                val created = "${prefix}${ids.size}_END"
                table[created] = raw
                created
            }
            token
        }

        val tokenRegex = Regex("PO_[0-9a-f]{12}_\\d+_END")
        return MaskedPayload(
            text = text,
            changed = text != value,
            restore = { output ->
                tokenRegex.replace(output) { m -> table[m.value] ?: m.value }
            }
        )
    }

    fun privateHistoryText(text: String): String {
        return maskSensitive(text).text.replace(Regex("PO_[0-9a-f]{12}_\\d+_END"), "[PRIVATE]")
    }

    fun hasCredentials(text: String): Boolean = redactCredentials(text) != text

    /** True when text holds a recognised credential or PII (email, phone, SSN-style number). */
    fun containsSensitive(text: String): Boolean = hasCredentials(text) || PII_REGEX.containsMatchIn(text)

    fun cleanGatewayKey(input: String): String {
        return input
            .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .trim()
            .trim('"', '\'', '`')
            .replace(Regex("^(?:authorization\\s*:\\s*)?bearer\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .trim('"', '\'', '`')
    }
}
