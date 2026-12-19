package com.voicereminder.app.nlp

/**
 * Offline deterministic sentence repair engine.
 * Fixes common speech-to-text dropouts, split words, spoken numbers,
 * stuttered repetitions, and user-specific vocabulary mistakes.
 */
object SentenceCorrector {

    private val numberWords = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "sixty" to 60
    )

    private val phraseReplacements: List<Pair<Regex, String>> = listOf(
        Regex("\\b(to\\s+morrow|two\\s+morrow|tommorow|tomorow|2morrow)\\b", RegexOption.IGNORE_CASE) to "tomorrow",
        Regex("\\b(to\\s+day|2day)\\b", RegexOption.IGNORE_CASE) to "today",
        Regex("\\b(to\\s+night|2night)\\b", RegexOption.IGNORE_CASE) to "tonight",
        Regex("\\ba\\.?\\s*m\\.?\\b", RegexOption.IGNORE_CASE) to "AM",
        Regex("\\bp\\.?\\s*m\\.?\\b", RegexOption.IGNORE_CASE) to "PM",
        Regex("\\b(o'clock|o\\s+clock)\\b", RegexOption.IGNORE_CASE) to "",
        Regex("\\bhalf\\s+an\\s+hour\\b", RegexOption.IGNORE_CASE) to "30 minutes",
        Regex("\\ban\\s+hour\\b", RegexOption.IGNORE_CASE) to "1 hour",
        Regex("\\ba\\s+minute\\b", RegexOption.IGNORE_CASE) to "1 minute",
        Regex("\\b(i\\s+m|im)\\b", RegexOption.IGNORE_CASE) to "I'm",
        Regex("\\bdont\\b", RegexOption.IGNORE_CASE) to "don't",
        Regex("\\bcant\\b", RegexOption.IGNORE_CASE) to "can't",
        Regex("\\bwont\\b", RegexOption.IGNORE_CASE) to "won't",
        Regex("\\bdidnt\\b", RegexOption.IGNORE_CASE) to "didn't",
        Regex("\\bwake\\s+up\\s+me\\b", RegexOption.IGNORE_CASE) to "wake me up",
        // Common STT dropped pronoun/preposition repairs
        Regex("\\bremind\\s+to\\b", RegexOption.IGNORE_CASE) to "remind me to",
        Regex("\\bremember\\s+me\\s+to\\b", RegexOption.IGNORE_CASE) to "remind me to",
        Regex("\\badd\\s+task\\s+(?!to\\b)", RegexOption.IGNORE_CASE) to "add task to ",
        Regex("\\bschedule\\s+me\\s+(?!to\\b)", RegexOption.IGNORE_CASE) to "remind me to "
    )

    fun correct(rawInput: String, customDictionary: Map<String, String> = emptyMap()): String {
        if (rawInput.isBlank()) return ""

        var text = rawInput
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // 1. User's personal vocabulary overrides (names, medicines, places)
        for ((wrong, right) in customDictionary) {
            if (wrong.isNotBlank() && right.isNotBlank()) {
                val pattern = Regex("\\b${Regex.escape(wrong.trim())}\\b", RegexOption.IGNORE_CASE)
                text = pattern.replace(text, Regex.escapeReplacement(right.trim()))
            }
        }

        // 2. Common STT phrase and contraction repairs
        for ((regex, replacement) in phraseReplacements) {
            text = regex.replace(text, replacement)
        }

        // 3. Convert spoken compound numbers ("twenty five" -> "25") & clock phrases ("seven thirty" -> "7:30")
        text = normalizeSpokenNumbersAndClock(text)

        // 4. Remove immediate stuttered duplicate words ("call call mom" -> "call mom")
        text = removeStutteredDuplicates(text)

        // 5. Fix standalone lowercase "i"
        text = Regex("\\bi\\b").replace(text, "I")

        // 6. Collapse whitespace and capitalize first letter
        text = text.replace(Regex("\\s+"), " ").trim()
        return text.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase() else ch.toString()
        }
    }

    private fun normalizeSpokenNumbersAndClock(input: String): String {
        var text = input

        // "half past six" -> "6:30"
        text = Regex("\\bhalf\\s+past\\s+(\\w+)\\b", RegexOption.IGNORE_CASE).replace(text) { m ->
            val hour = parseNumberToken(m.groupValues[1])
            if (hour in 1..23) "$hour:30" else m.value
        }

        // "quarter past six" -> "6:15"
        text = Regex("\\bquarter\\s+past\\s+(\\w+)\\b", RegexOption.IGNORE_CASE).replace(text) { m ->
            val hour = parseNumberToken(m.groupValues[1])
            if (hour in 1..23) "$hour:15" else m.value
        }

        // "quarter to six" -> "5:45"
        text = Regex("\\bquarter\\s+to\\s+(\\w+)\\b", RegexOption.IGNORE_CASE).replace(text) { m ->
            val hour = parseNumberToken(m.groupValues[1])
            if (hour in 1..23) {
                val prev = if (hour == 1) 12 else hour - 1
                "$prev:45"
            } else m.value
        }

        // "seven thirty" / "ten fifteen" -> "7:30" / "10:15" when followed by AM/PM or preceded by at/for/by
        text = Regex(
            "(?:(\\bat\\b|\\bfor\\b|\\bby\\b)\\s+)?\\b([a-z0-9]+)\\s+(fifteen|thirty|forty\\s*five|forty-five|ten|twenty|twenty\\s*five|forty|fifty)\\b(\\s*(?:AM|PM))?",
            RegexOption.IGNORE_CASE
        ).replace(text) { m ->
            val prep = m.groupValues[1]
            val hour = parseNumberToken(m.groupValues[2])
            val minWord = m.groupValues[3].lowercase().replace("-", " ").replace(Regex("\\s+"), " ")
            val min = when (minWord) {
                "ten" -> 10
                "fifteen" -> 15
                "twenty" -> 20
                "twenty five" -> 25
                "thirty" -> 30
                "forty" -> 40
                "forty five" -> 45
                "fifty" -> 50
                else -> -1
            }
            val amPm = m.groupValues[4]
            if (hour in 1..12 && min in 0..59 && (prep.isNotEmpty() || amPm.isNotEmpty())) {
                val prefix = if (prep.isNotEmpty()) "$prep " else ""
                val minPadded = min.toString().padStart(2, '0')
                "$prefix$hour:$minPadded$amPm"
            } else {
                m.value
            }
        }

        // Compound numbers 21..59 ("twenty five" -> "25")
        text = Regex("\\b(twenty|thirty|forty|fifty)[\\s-]+(one|two|three|four|five|six|seven|eight|nine)\\b", RegexOption.IGNORE_CASE)
            .replace(text) { m ->
                val tens = numberWords[m.groupValues[1].lowercase()] ?: 0
                val ones = numberWords[m.groupValues[2].lowercase()] ?: 0
                (tens + ones).toString()
            }

        // Single number words ("in five minutes" -> "in 5 minutes", "at eight PM" -> "at 8 PM")
        text = Regex("\\b(${numberWords.keys.joinToString("|")})\\b", RegexOption.IGNORE_CASE)
            .replace(text) { m ->
                val word = m.groupValues[1].lowercase()
                numberWords[word]?.toString() ?: m.value
            }

        return text
    }

    private fun parseNumberToken(token: String): Int {
        token.toIntOrNull()?.let { return it }
        return numberWords[token.lowercase()] ?: -1
    }

    private fun removeStutteredDuplicates(input: String): String {
        val words = input.split(Regex("\\s+"))
        if (words.size < 2) return input
        val cleaned = ArrayList<String>(words.size)
        var prevLower: String? = null
        for (word in words) {
            val lower = word.lowercase()
            if (lower != prevLower) {
                cleaned.add(word)
                prevLower = lower
            }
        }
        return cleaned.joinToString(" ")
    }
}
