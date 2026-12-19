package org.swisseph.builder

/**
 * Stage 6: what a run leaves to remember, so that places and moments are not typed twice (ARCHITECTURE.md, 8).
 * Pure: the app keeps the result in Room.
 */
object Recall {
    /** @param momentArgs the options of the moment as the builder writes them; null = nothing worth keeping */
    data class Found(val place: Place?, val momentArgs: String?)

    fun of(line: String): Found {
        val state = Parser.parse(line).state
        return Found(state.place, momentArgs(state.moment))
    }

    /** null for a moment without a date (today, read from stdin) and for what only swetest reads (`+20`) */
    fun momentArgs(m: Moment): String? {
        if (m.date == null || m.date is Date.Raw) return null
        return Writer.write(CommandState(moment = m)).filter { Cards.of(it) == Card.Moment }.joinToString(" ").ifEmpty { null }
    }

    /** a remembered moment put into the line: the rest stays */
    fun withMoment(s: CommandState, args: String): CommandState = s.copy(moment = Parser.parse(args).state.moment)

    fun withPlace(s: CommandState, p: Place): CommandState = s.copy(place = p)
}
