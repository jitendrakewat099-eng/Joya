package com.Lia.assistant.forge

enum class ForgeStage(val index: Int, val label: String, val baseProgress: Float) {
    IGNITING(0, "Igniting reactor", 0.06f),
    BLUEPRINT(1, "Drafting blueprint", 0.18f),
    STYLING(2, "Sculpting glass & light", 0.36f),
    SECTIONS(3, "Assembling sections", 0.58f),
    MOTION(4, "Wiring 3D & motion", 0.78f),
    POLISHING(5, "Finalizing polish", 0.94f)
}

object ForgeStageDetector {
    private val SECTION_ID_REGEX = Regex(
        """<(?:section|header|footer|main)[^>]*(?:id|aria-label)=["']([^"']{2,32})["']""",
        RegexOption.IGNORE_CASE
    )
    private val SECTION_HEADING_REGEX = Regex(
        """<section[\s\S]{0,400}?<h[1-3][^>]*>([^<]{2,36})</h[1-3]>""",
        RegexOption.IGNORE_CASE
    )

    fun detect(partialHtml: String): ForgeStage {
        val len = partialHtml.length
        val lower = partialHtml.lowercase()
        if (len < 120 && !lower.contains("<head") && !lower.contains("<html")) return ForgeStage.IGNITING
        val hasBody = lower.contains("<body")
        val hasStyle = lower.contains("<style") || lower.contains("tailwind")
        val hasSections = "<section".toRegex().findAll(lower).count() >= 1
        val hasVisuals = lower.contains("<canvas") || lower.contains("three") || lower.contains("gsap") ||
            lower.contains("@keyframes") || lower.contains("perspective(")
        val hasClosing = lower.contains("</html>")

        return when {
            hasClosing -> ForgeStage.POLISHING
            !hasBody -> ForgeStage.BLUEPRINT
            hasVisuals && hasSections && len > 4200 -> ForgeStage.MOTION
            hasSections && len > 1800 -> ForgeStage.SECTIONS
            hasStyle -> ForgeStage.STYLING
            else -> ForgeStage.BLUEPRINT
        }
    }

    fun extractSectionNames(partialHtml: String): List<String> {
        val names = LinkedHashSet<String>()
        SECTION_ID_REGEX.findAll(partialHtml).forEach { match ->
            val raw = match.groupValues[1]
                .replace('-', ' ')
                .replace('_', ' ')
                .trim()
            if (raw.isNotEmpty()) {
                names += raw.replaceFirstChar { it.uppercase() }
            }
        }
        SECTION_HEADING_REGEX.findAll(partialHtml).forEach { match ->
            val raw = match.groupValues[1].trim()
            if (raw.isNotEmpty() && names.size < 10) {
                names += raw
            }
        }
        return names.toList().take(10)
    }

    fun estimateProgress(stage: ForgeStage, charCount: Int, isDone: Boolean): Float {
        if (isDone) return 1f
        val sizeBoost = (charCount / 22_000f).coerceIn(0f, 0.22f)
        return (stage.baseProgress + sizeBoost).coerceIn(0.04f, 0.97f)
    }
}
