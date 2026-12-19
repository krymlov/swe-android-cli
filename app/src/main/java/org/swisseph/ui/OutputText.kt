package org.swisseph.ui

/** The output cut into lines for a lazy list; [text] stays as swetest wrote it, for copying and saving. */
class OutputText private constructor(val text: String, val lines: List<String>, val widest: Int, val warnings: List<String>) {
    companion object {
        private const val TAB = 8

        /** a longer line is continued on the next row: the width of a layout is limited */
        private const val MAX_COLUMNS = 2000

        fun of(text: String): OutputText {
            val lines = text.trimEnd().lineSequence().flatMap { expandTabs(it).chunkedOrEmpty() }.toList()
            val warnings = lines.asSequence()
                .filter { it.contains("using Moshier", true) || it.startsWith("warning", true) || it.startsWith("error", true) }
                .map { it.trim() }.distinct().take(3).toList()
            return OutputText(text, lines, lines.maxOfOrNull { it.length } ?: 0, warnings)
        }

        private fun String.chunkedOrEmpty(): List<String> = if (length <= MAX_COLUMNS) listOf(this) else chunked(MAX_COLUMNS)

        private fun expandTabs(line: String): String {
            if ('\t' !in line) return line
            return buildString {
                for (c in line) if (c == '\t') repeat(TAB - length % TAB) { append(' ') } else append(c)
            }
        }
    }
}
