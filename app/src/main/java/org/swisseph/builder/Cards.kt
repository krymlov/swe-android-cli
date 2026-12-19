package org.swisseph.builder

import org.swisseph.builder.Note.Code

/** The cards of the builder; [Text] is the line itself: what has no card of its own is edited there. */
enum class Card { Moment, Steps, Bodies, Place, Columns, Layout, Ephemeris, Text }

object Cards {
    fun of(task: Task): List<Card> {
        val parts = Catalog.parts(task)
        return buildList {
            if (Catalog.Part.Moment in parts) add(Card.Moment)
            if (Catalog.Part.Steps in parts) add(Card.Steps)
            if (Catalog.Part.Bodies in parts) add(Card.Bodies)
            if (Catalog.Part.Place in parts) add(Card.Place)
            if (Catalog.Part.Columns in parts) add(Card.Columns)
            if (Catalog.Part.Layout in parts) add(Card.Layout)
            if (Catalog.Part.Ephemeris in parts) add(Card.Ephemeris)
            add(Card.Text)
        }
    }

    private val MOMENT = Regex("""-b(j?[\d+-].*)?|-j(?!2000$)\d.*|-t(\d.*)?|-ut.*|-lmt.*|-lat""")
    private val STEPS = Regex("""-n\d*|-s[\d.+-].*""")
    private val BODIES = Regex("""-p(?!c\d|artial|enumbral).*|-x[sfvz].*|-(d|dh|D).""")
    private val PLACE = Regex("""-(geopos|topo|house).*""")
    private val COLUMNS = Regex("""-f.*""")
    private val LAYOUT = Regex("""-g.*|[-+]head|-hor|-round(sec|min)|-ep|-dms|-lim|-short""")
    private val EPHEMERIS = Regex("""-eswe|-emos|-ejpl.*""")

    /** the card that writes [arg]; meant for the full names `Writer` uses, the rest is [Card.Text] */
    fun of(arg: String): Card = when {
        PLACE.matches(arg) -> Card.Place
        EPHEMERIS.matches(arg) -> Card.Ephemeris
        LAYOUT.matches(arg) -> Card.Layout
        MOMENT.matches(arg) -> Card.Moment
        STEPS.matches(arg) -> Card.Steps
        BODIES.matches(arg) -> Card.Bodies
        COLUMNS.matches(arg) -> Card.Columns
        else -> Card.Text
    }

    /** where a remark can be settled */
    fun of(code: Code): Card = when (code) {
        Code.NoDate, Code.BadDate, Code.RawDate, Code.JulianDayClock, Code.OddClock, Code.LatNotConverted,
        Code.LmtReadAsUt, Code.HousesInTT, Code.MissingFile, Code.OutsideMoshier -> Card.Moment
        Code.BadCount, Code.LineLimit, Code.FractionalStep, Code.MonthOverflow -> Card.Steps
        Code.BadBody, Code.NoBodies, Code.NeedsNumber, Code.SkippedBody, Code.RelationInList, Code.UnusedObject -> Card.Bodies
        Code.NeedsPlace -> Card.Place
        Code.LmtHeader, Code.LmtWithoutHeader -> Card.Layout
        Code.NeedsFile -> Card.Ephemeris
        Code.DroppedPart, Code.HinduDisc, Code.FrameWithSidereal, Code.ConflictKept, Code.BadHouseSystem,
        Code.BadAyanamsa, Code.BadTarget, Code.IllegalOption, Code.BadHeliacalEvent -> Card.Text
    }
}
