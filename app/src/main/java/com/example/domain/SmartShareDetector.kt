package com.example.domain

object SmartShareDetector {

    private val EMAIL_HEADER_REGEX = Regex(
        "(?:^|\\n)(?:from|to|cc|bcc|subject|sent|date)\\s*:\\s*.+",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )

    private val REPLY_QUOTE_REGEX = Regex(
        "\\bon\\s+.{4,60}\\bwrote\\s*:|-----\\s*original message\\s*-----",
        RegexOption.IGNORE_CASE
    )

    private val EMAIL_SALUTATION_REGEX = Regex(
        "(?:^|\\n)(?:dear|hi|hello|good (?:morning|afternoon|evening))\\s+[A-Z][\\w.-]{1,30}[,:]",
        RegexOption.MULTILINE
    )

    private val EMAIL_SIGNOFF_REGEX = Regex(
        "(?:^|\\n)(?:best regards|kind regards|warm regards|sincerely|regards|thanks so much|thank you|best),?\\s*(?:\\n|$)",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )

    fun looksLikeEmail(text: String, subject: String = ""): Boolean {
        if (subject.isNotBlank()) return true
        val trimmed = text.trim()
        if (trimmed.length < 18) return false
        var signals = 0
        if (EMAIL_HEADER_REGEX.containsMatchIn(trimmed)) signals += 2
        if (REPLY_QUOTE_REGEX.containsMatchIn(trimmed)) signals += 2
        if (EMAIL_SALUTATION_REGEX.containsMatchIn(trimmed)) signals += 1
        if (EMAIL_SIGNOFF_REGEX.containsMatchIn(trimmed)) signals += 1
        if (Regex("\\b[\\w.+%-]+@[\\w.-]+\\.[a-z]{2,12}\\b", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) signals += 1
        return signals >= 2
    }
}
