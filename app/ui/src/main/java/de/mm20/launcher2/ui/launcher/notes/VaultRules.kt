package de.mm20.launcher2.ui.launcher.notes

/** What of a note is indexed, in characters. */
internal const val MaxNoteLength = 500_000

/** Obsidian keeps its settings and what was deleted in such folders. */
internal fun isHiddenInVault(name: String): Boolean = name.startsWith(".")

internal fun isNote(name: String): Boolean = !isHiddenInVault(name) && name.endsWith(".md", ignoreCase = true)

/** The path in the vault of [name] in [folder], which is "" for the vault itself. */
internal fun vaultPath(folder: String, name: String): String = if (folder.isEmpty()) name else "$folder/$name"

internal fun noteTitle(name: String): String = name.dropLast(3)

internal fun noteVersion(modified: Long, size: Long, title: String): String = "$modified:$size:$title"

/** [note] without the YAML front matter, which holds settings rather than text. */
internal fun withoutFrontMatter(note: String): String {
    val text = note.removePrefix("\uFEFF")
    var end = text.indexOf('\n')
    if (end < 0 || text.substring(0, end).trimEnd() != "---") return text
    while (end >= 0) {
        val start = end + 1
        end = text.indexOf('\n', start)
        val line = text.substring(start, if (end < 0) text.length else end).trimEnd()
        if (line == "---" || line == "...") return if (end < 0) "" else text.substring(end + 1)
    }
    return text // Not closed, so it is only a line across the page
}
