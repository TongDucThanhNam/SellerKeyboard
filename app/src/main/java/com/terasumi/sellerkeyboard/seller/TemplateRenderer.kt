package com.terasumi.sellerkeyboard.seller

sealed interface TemplateRenderResult {
    data class Ready(val text: String) : TemplateRenderResult
    data class Unresolved(val variables: Set<String>) : TemplateRenderResult
}

/** A reply is plain text with blanks in it, written as {{name}}. */
sealed interface TemplatePart {
    data class Text(val text: String) : TemplatePart
    data class Blank(val name: String) : TemplatePart
}

object TemplateRenderer {
    // Escape both closing braces explicitly. The desktop JVM accepts bare `}}`
    // here, but Android's ICU regex compiler rejects that pattern at runtime.
    private val placeholder = Regex("\\{\\{\\s*([\\p{L}_][\\p{L}\\p{M}\\p{N}_ ]*?)\\s*\\}\\}")

    fun parts(template: String): List<TemplatePart> = buildList {
        var end = 0
        placeholder.findAll(template).forEach { match ->
            if (match.range.first > end) add(TemplatePart.Text(template.substring(end, match.range.first)))
            add(TemplatePart.Blank(match.groupValues[1]))
            end = match.range.last + 1
        }
        if (end < template.length) add(TemplatePart.Text(template.substring(end)))
    }

    /** Where the blanks are, with their braces. */
    fun blankRanges(template: String): List<IntRange> = placeholder.findAll(template).map { it.range }.toList()

    /** The names of the blanks, in the order in which they are read. */
    fun variables(template: String): Set<String> =
        parts(template).filterIsInstance<TemplatePart.Blank>().mapTo(linkedSetOf()) { it.name }

    fun render(template: String, values: Map<String, String>): TemplateRenderResult {
        val unresolved = variables(template).filterTo(linkedSetOf()) { values[it].isNullOrBlank() }
        if (unresolved.isNotEmpty()) return TemplateRenderResult.Unresolved(unresolved)
        return TemplateRenderResult.Ready(
            parts(template).joinToString("") { part ->
                when (part) {
                    is TemplatePart.Text -> part.text
                    is TemplatePart.Blank -> values.getValue(part.name)
                }
            }
        )
    }
}
