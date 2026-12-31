package de.mm20.launcher2.widgets

/**
 * The [wanted] widgets that aren't among the [existing] ones. A note doesn't count as the daily note,
 * nor the other way round.
 */
internal fun missingWidgets(wanted: List<Widget>, existing: List<Widget>): List<Widget> {
    return wanted.filter { widget ->
        existing.none {
            if (widget is NotesWidget) {
                it is NotesWidget && it.config.dailyNote == widget.config.dailyNote
            } else {
                it.javaClass == widget.javaClass
            }
        }
    }
}
