package moe.shizuku.manager.ui.component

/**
 * Minimal HTML tag removal, so strings that contain markup (the legacy View UI
 * rendered them with HtmlCompat, Compose Text does not parse HTML) don't show
 * raw tags. Paragraph/line-break tags become newlines.
 */
private val HTML_BR_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("(?i)<\\s*br\\s*/?\\s*>") }
private val HTML_P_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("(?i)<\\s*/?\\s*p\\s*>") }
private val HTML_ANY_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("<[^>]*>") }

fun String.stripHtmlTags(): String =
    replace(HTML_BR_REGEX, "\n")
        .replace(HTML_P_REGEX, "\n")
        .replace(HTML_ANY_TAG_REGEX, "")
        .trim()
