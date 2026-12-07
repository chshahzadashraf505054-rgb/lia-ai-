package com.Lia.assistant.forge

data class ForgeDetection(
    val stage: ForgeStage,
    val sections: List<String>,
    val progress: Float
)

object ForgeStageDetector {
    private val SECTION_TAG_REGEX = Regex(
        "<(section|header|footer|main)\\b([^>]*)>",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val ATTR_LABEL_REGEX = Regex(
        "(?:aria-label|data-section|id)\\s*=\\s*[\"']([^\"']+)[\"']",
        RegexOption.IGNORE_CASE
    )
    private val HEADING_REGEX = Regex(
        "<h[12][^>]*>\\s*([^<]{2,40})\\s*</h[12]>",
        RegexOption.IGNORE_CASE
    )

    fun detect(partialHtml: String): ForgeDetection {
        val clean = ForgeHtml.stripFences(partialHtml)
        val lower = clean.lowercase()

        val hasBody = lower.contains("<body")
        if (!hasBody) {
            val headProgress = (clean.length / 4000f).coerceIn(0.04f, 0.16f)
            return ForgeDetection(
                stage = ForgeStage.CONCEIVING,
                sections = emptyList(),
                progress = headProgress
            )
        }

        val bodyPart = clean.substring(lower.indexOf("<body"))
        val bodyLower = bodyPart.lowercase()

        val sections = extractSectionNames(bodyPart)
        val hasStyling = lower.contains("<style") || lower.contains("tailwind") || bodyLower.contains("class=")
        val hasVisuals = bodyLower.contains("<canvas") || lower.contains("three.") ||
            lower.contains("new three") || bodyLower.contains("<svg")
        val hasMotion = lower.contains("gsap") || lower.contains("scrolltrigger") ||
            lower.contains("@keyframes") || lower.contains("requestanimationframe") ||
            lower.contains("perspective(")
        val hasEnd = lower.contains("</html>") || lower.contains("</body>")

        val stage = when {
            hasEnd -> ForgeStage.POLISH
            hasMotion -> ForgeStage.MOTION
            hasVisuals -> ForgeStage.VISUALS
            hasStyling && (sections.isNotEmpty() || bodyLower.length > 1200) -> ForgeStage.STYLING
            else -> ForgeStage.STRUCTURE
        }

        val lenProgress = (clean.length / 22000f).coerceIn(0f, 0.98f)
        val progress = if (lower.contains("</html>")) {
            1f
        } else {
            maxOf(stage.baseProgress, lenProgress).coerceIn(0.05f, 0.98f)
        }
        return ForgeDetection(stage = stage, sections = sections, progress = progress)
    }

    fun extractSectionNames(htmlBody: String): List<String> {
        val result = LinkedHashSet<String>()
        for (match in SECTION_TAG_REGEX.findAll(htmlBody)) {
            val tag = match.groupValues[1].lowercase()
            val attrs = match.groupValues[2]
            val snippetStart = match.range.last + 1
            val snippet = htmlBody.substring(snippetStart, minOf(htmlBody.length, snippetStart + 400))

            val attrLabel = ATTR_LABEL_REGEX.find(attrs)?.groupValues?.getOrNull(1)
            val heading = HEADING_REGEX.find(snippet)?.groupValues?.getOrNull(1)
            val rawName = when {
                !attrLabel.isNullOrBlank() -> attrLabel
                tag == "header" -> "Hero Header"
                tag == "footer" -> "Footer"
                !heading.isNullOrBlank() -> heading
                else -> "Section ${result.size + 1}"
            }
            val nice = rawName
                .replace('-', ' ')
                .replace('_', ' ')
                .trim()
                .split(Regex("\\s+"))
                .take(3)
                .joinToString(" ") { w ->
                    w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                }
            if (nice.isNotEmpty()) {
                result.add(nice)
            }
        }
        return result.toList()
    }
}
