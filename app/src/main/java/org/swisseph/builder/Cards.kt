package org.swisseph.builder

import org.swisseph.builder.Note.Code

/**
 * The cards of the builder, in the order they are shown. [Task] chooses what is computed, [Event] holds what only
 * that task has (the target of an event, the kind of eclipse, the ayanamsa of `-ay`); [Text] is the line itself:
 * what has no card of its own is edited there.
 */
enum class Card {
    Task, Event, Moment, Steps, Bodies, Houses, Place, Observer, Zodiac, Columns, Layout, Precision, Atmosphere, Eye,
    Ephemeris, Text,
}

object Cards {
    fun of(s: CommandState): List<Card> {
        val task = s.task
        val parts = Catalog.parts(s)
        return buildList {
            add(Card.Task)
            if (hasEvent(task)) add(Card.Event)
            if (Catalog.Part.Moment in parts) add(Card.Moment)
            if (Catalog.Part.Steps in parts) add(Card.Steps)
            if (Catalog.Part.Bodies in parts) add(Card.Bodies)
            if (Catalog.Part.Houses in parts) add(Card.Houses)
            if (Catalog.Part.Place in parts) add(Card.Place)
            if (Catalog.Part.Observer in parts) add(Card.Observer)
            if (Catalog.Part.Zodiac in parts) add(Card.Zodiac)
            if (Catalog.Part.Columns in parts) add(Card.Columns)
            if (Catalog.Part.Layout in parts) add(Card.Layout)
            if (Catalog.Part.Corrections in parts || Catalog.Part.Speed in parts) add(Card.Precision)
            if (Catalog.Part.Atmosphere in parts) add(Card.Atmosphere)
            if (Catalog.Part.Eye in parts) add(Card.Eye)
            if (Catalog.Part.Ephemeris in parts) add(Card.Ephemeris)
            add(Card.Text)
        }
    }

    /** the tasks with options of their own */
    fun hasEvent(task: Task) = Catalog.isEvent(task) || task is Task.Ayanamsa || task is Task.AsteroidsNear ||
        task is Task.AaTest || task is Task.Help

    private val MOMENT = Regex("""-b(j?[\d+-].*)?|-j(?!2000$)\d.*|-t(\d.*)?|-ut.*|-lmt.*|-lat""")
    private val STEPS = Regex("""-n\d*|-s[\d.+-].*""")
    private val BODIES = Regex("""-p(?!c\d|artial|enumbral).*|-x[sfvz].*|-(d|dh|D).""")
    private val HOUSES = Regex("""-house.*|-hsy.*""")
    private val PLACE = Regex("""-(geopos|topo).*""")
    private val OBSERVER = Regex("""-hel|-bary|-pc\d+""")
    private val ZODIAC = Regex("""-sid.*""")
    private val COLUMNS = Regex("""-f.*""")
    private val LAYOUT = Regex("""-g(?!lp).*|[-+]head|-hor|-round(sec|min)|-ep|-dms|-lim|-short""")
    private val PRECISION = Regex("""-true|-noaberr|-nodefl|-nonut|-j2000|-icrs|-cob|-speed3?|-nospeed""")
    private val ATMOSPHERE = Regex("""-at.*""")
    private val EYE = Regex("""-obs.*|-opt.*""")
    private val TASK = Regex("""-orbel""")
    private val EVENT = Regex(
        """-solecl|-lunecl|-occult|-rise|-metr|-hev\d*(AV)?|-total|-annular|-anntot|-partial|-penumbral|-central|""" +
            """-noncentral|-local|-how|-bwd|-hindu|-disccenter|-discbottom|-norefrac|-ay\d+|-astpos.*|-testaa\d*|""" +
            """-h|-hcmd|-hplan|-hform|-hdate|-hexamp""",
    )
    private val EPHEMERIS = Regex("""-eswe|-emos|-ejpl.*""")

    /**
     * The card that writes [arg]; meant for the full names `Writer` uses, the rest is [Card.Text].
     * With [task], `-p…` and `-x…` of an event goes to its target in [Card.Event].
     */
    fun of(arg: String, task: Task? = null): Card = when {
        HOUSES.matches(arg) -> Card.Houses
        PLACE.matches(arg) -> Card.Place
        EPHEMERIS.matches(arg) -> Card.Ephemeris
        LAYOUT.matches(arg) -> Card.Layout
        PRECISION.matches(arg) -> Card.Precision
        MOMENT.matches(arg) -> Card.Moment
        STEPS.matches(arg) -> Card.Steps
        OBSERVER.matches(arg) -> Card.Observer
        EVENT.matches(arg) -> Card.Event
        TASK.matches(arg) -> Card.Task
        BODIES.matches(arg) -> if (task != null && Catalog.target(task) != null && arg[1] in "px") Card.Event else Card.Bodies
        ZODIAC.matches(arg) -> Card.Zodiac
        COLUMNS.matches(arg) -> Card.Columns
        ATMOSPHERE.matches(arg) -> Card.Atmosphere
        EYE.matches(arg) -> Card.Eye
        else -> Card.Text
    }

    /** where a remark can be settled, for [task]: a target and `-ay` are in [Card.Event] */
    fun of(code: Code, task: Task): Card = when {
        code == Code.BadAyanamsa && task is Task.Ayanamsa -> Card.Event
        code == Code.NeedsNumber && Catalog.target(task) != null -> Card.Event
        else -> of(code)
    }

    /** the same for a remark with its details: the file of an asteroid or a moon is offered beside the body */
    fun of(note: Note, task: Task): Card = when {
        note.code != Code.NeedsFile || note.detail.endsWith(".eph") -> of(note.code, task)
        Catalog.target(task) != null -> Card.Event
        else -> Card.Bodies
    }

    /** where a remark can be settled */
    fun of(code: Code): Card = when (code) {
        Code.NoDate, Code.BadDate, Code.RawDate, Code.JulianDayClock, Code.OddClock, Code.LatNotConverted,
        Code.LmtReadAsUt, Code.LocalTimeOfEvents, Code.LatOfLocalEclipse, Code.HousesInTT, Code.MissingFile, Code.AsteroidFile, Code.OutsideMoshier -> Card.Moment
        Code.BadCount, Code.LineLimit, Code.ManyEvents, Code.FractionalStep, Code.MonthOverflow -> Card.Steps
        Code.BadBody, Code.NoBodies, Code.NeedsNumber, Code.SkippedBody, Code.RelationInList, Code.SecondBodyIsZero, Code.UnusedObject -> Card.Bodies
        Code.NeedsPlace -> Card.Place
        Code.LmtHeader, Code.LmtWithoutHeader -> Card.Layout
        Code.NeedsFile, Code.CenterWithoutMoshier -> Card.Ephemeris
        Code.BadHouseSystem, Code.BadHouseMethod -> Card.Houses
        Code.BadAyanamsa, Code.SiderealElements, Code.SiderealGates -> Card.Zodiac
        Code.FrameWithSidereal -> Card.Precision
        Code.HinduDisc, Code.BadTarget, Code.BadHeliacalEvent, Code.CentralityFindsNothing,
        Code.SeveralKinds, Code.HybridOfPlace, Code.AnnularOccultation, Code.PartialOfStar -> Card.Event
        Code.DroppedPart, Code.ConflictKept, Code.IllegalOption -> Card.Text
    }
}
