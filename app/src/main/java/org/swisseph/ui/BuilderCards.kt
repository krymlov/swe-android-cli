package org.swisseph.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.swisseph.builder.BodyList
import org.swisseph.builder.CalendarChoice
import org.swisseph.builder.Catalog
import org.swisseph.builder.ColumnList
import org.swisseph.builder.CommandState
import org.swisseph.builder.Date
import org.swisseph.builder.Degrees
import org.swisseph.builder.Ephemeris
import org.swisseph.builder.Header
import org.swisseph.builder.Julian
import org.swisseph.builder.Numbered
import org.swisseph.builder.NumberedBodies
import org.swisseph.builder.Observer
import org.swisseph.builder.Output
import org.swisseph.builder.Parser
import org.swisseph.builder.Place
import org.swisseph.builder.Recall
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.swisseph.builder.Relation
import org.swisseph.builder.RelationKind
import org.swisseph.builder.Rounding
import org.swisseph.builder.Star
import org.swisseph.builder.Stars
import org.swisseph.builder.StepUnit
import org.swisseph.builder.Steps
import org.swisseph.builder.Task
import org.swisseph.builder.TimeScale
import org.swisseph.builder.WallTime
import org.swisseph.builder.Writer
import org.swisseph.builder.relation
import org.swisseph.builder.withRelation
import org.swisseph.runner.Engine
import swisseph.R

/** the order of `R.array.body_names` */
const val BODY_LETTERS = "0123456789mtABcgCDEFGHIJKLMNOPQRSTUVWXYZwsfvznoqyxbe"

/** the order of `R.array.column_names` */
val COLUMN_KEYS = listOf(
    "y", "Y", "p", "P", "J", "T", "t", "L", "l", "Z", "S", "s", "ss", "B", "b", "R", "r", "W", "w", "q",
    "A", "a", "D", "d", "m", "z", "I", "i", "H", "h", "K", "k", "G", "g", "j", "X", "x", "U", "u", "Q",
    "n", "N", "f", "F", "+", "-", "*", "/", "=", "v", "V",
)

private val BODY_GROUPS = listOf(
    R.string.group_planets to "0123456789",
    R.string.group_lunar to "mtABcg",
    R.string.group_asteroids to "CDEFGHI",
    R.string.group_fictitious to "JKLMNOPQRSTUVWXYZw",
    R.string.group_numbered to "sfvz",
    R.string.group_service to "noqyxbe",
)

private val COLUMN_GROUPS = listOf(
    R.string.colgroup_time to listOf("y", "Y", "J", "T", "t"),
    R.string.colgroup_body to listOf("p", "P"),
    R.string.colgroup_ecliptic to listOf("L", "l", "Z", "S", "s", "ss", "B", "b"),
    R.string.colgroup_distance to listOf("R", "r", "W", "w", "q"),
    R.string.colgroup_equator to listOf("A", "a", "D", "d"),
    R.string.colgroup_horizon to listOf("m", "z", "I", "i", "H", "h", "K", "k"),
    R.string.colgroup_house to listOf("G", "g", "j"),
    R.string.colgroup_vector to listOf("X", "x", "U", "u", "Q"),
    R.string.colgroup_orbit to listOf("n", "N", "f", "F"),
    R.string.colgroup_phase to listOf("+", "-", "*", "/", "="),
    R.string.colgroup_gates to listOf("v", "V"),
)

/** a ready set of columns; [csv] also sets a comma and no header */
private class ColumnPreset(val title: Int, val columns: String, val csv: Boolean = false)

private val COLUMN_PRESETS = listOf(
    ColumnPreset(R.string.cols_standard, Catalog.DEFAULT_COLUMNS),
    ColumnPreset(R.string.cols_short, "PZ"),
    ColumnPreset(R.string.cols_decimal, "Plbrs"),
    ColumnPreset(R.string.cols_equatorial, "PADR"),
    ColumnPreset(R.string.cols_horizontal, "PIHK"),
    ColumnPreset(R.string.cols_table, "TPLS"),
    ColumnPreset(R.string.cols_csv, "TPlbrs", csv = true),
)

private val COUNTS = listOf(1, 10, 30, 100, 366)
private const val HOUR = 3_600_000L
private const val MINUTE = 60_000L

@Composable
fun bodyNames(): Map<Char, String> {
    val names = stringArrayResource(R.array.body_names)
    return remember(names) { BODY_LETTERS.withIndex().associate { (i, c) -> c to names[i] } }
}

@Composable
fun columnNames(): Map<String, String> {
    val names = stringArrayResource(R.array.column_names)
    return remember(names) { COLUMN_KEYS.withIndex().associate { (i, c) -> c to names[i] } }
}

// ---------------------------------------------------------------- Moment

fun Date.Calendar.isJulian() = calendar == CalendarChoice.Julian ||
    calendar == CalendarChoice.Auto && !Julian.isGregorian(day, month, year)

@Composable
fun dateText(d: Date.Calendar): String =
    "${d.day}.${d.month}.${d.year}" + if (d.isJulian()) " " + stringResource(R.string.julian_short) else ""

/** the time as the screen shows it: in the zone of the builder when it is set and the scale is UT */
private fun shownZone(s: CommandState, zone: String?): ZoneId? =
    if (s.moment.scale == TimeScale.UT && zone != null) WallTime.zone(zone) else null

@Composable
fun momentSummary(s: CommandState, zone: String?): String {
    val m = s.moment
    val z = shownZone(s, zone)
    val wall = WallTime.of(m)?.let { if (z != null) it.toZone(z) else it }
    val scale = if (z != null) z.id else m.scale.name
    return when (val d = m.date) {
        null -> stringResource(R.string.moment_none)
        is Date.Raw -> stringResource(R.string.moment_raw, d.text)
        is Date.JulianDay -> if (z != null && wall != null) "${dateText(wall.date(d.calendar))} ${wall.clock() ?: "0:00"} $scale"
        else "JD ${Writer.num(d.value)} $scale"
        is Date.Calendar -> if (wall != null) "${dateText(wall.date(d.calendar))} ${wall.clock() ?: "0:00"} $scale"
        else "${dateText(d)} ${m.clock ?: "0:00"} $scale"
    }
}

/** how many remembered places or moments a card shows; the rest are on the page of history */
private const val KEPT_CHIPS = 8

@Composable
fun MomentCard(s: CommandState, vm: CliViewModel) {
    val m = s.moment
    val zoneId = shownZone(s, vm.zone)
    val utc = WallTime.of(m)
    val shown = utc?.let { if (zoneId != null) it.toZone(zoneId) else it }
    val calendar = when (val d = m.date) {
        is Date.Calendar -> d.calendar
        is Date.JulianDay -> d.calendar
        else -> CalendarChoice.Auto
    }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }

    /** the arrows work on the time as shown; the command keeps UT */
    fun set(how: (WallTime) -> WallTime) = vm.change { st ->
        val now = WallTime.of(st.moment) ?: return@change st
        val z = shownZone(st, vm.zone)
        val next = if (z != null) how(now.toZone(z)).fromZone(z) else how(now)
        st.copy(moment = next.into(st.moment))
    }

    fun now() = vm.change { st ->
        val scale = if (st.moment.scale == TimeScale.UTC) TimeScale.UTC else TimeScale.UT
        val moment = st.moment.copy(scale = scale).let { if (it.date is Date.Raw || it.date == null) it.copy(date = null) else it }
        st.copy(moment = WallTime.now().into(moment))
    }

    // stage 6: the moments of earlier runs, the starred first
    val kept by vm.moments.collectAsStateWithLifecycle()
    if (kept.isNotEmpty()) {
        Label(stringResource(R.string.kept_recent))
        val mine = Recall.momentArgs(m)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kept.take(KEPT_CHIPS).forEach { k ->
                FilterChip(k.args == mine, { vm.use(k) }, { Text((if (k.favorite) "★ " else "") + (k.name ?: k.args), Modifier.sayStarred(k.name ?: k.args, k.favorite)) })
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = ::now) { Text(stringResource(R.string.moment_now)) }
        if (shown != null) {
            OutlinedButton(onClick = { dialog = "date" }) {
                Text(if (m.date is Date.JulianDay && zoneId == null) "JD" else dateText(shown.date(calendar)))
            }
            OutlinedButton(onClick = { dialog = "time" }) { Text(shown.clock() ?: "0:00") }
        }
    }
    when (val d = m.date) {
        null -> Hint(stringResource(R.string.moment_none))
        is Date.Raw -> Hint(stringResource(R.string.moment_raw, d.text))
        else -> Unit
    }

    if (shown != null) {
        val date = shown.date(calendar)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stepper(stringResource(R.string.moment_day), date.day.toString(), { set { it.plusDays(-1) } }, { set { it.plusDays(1) } })
            Stepper(stringResource(R.string.moment_month), date.month.toString(), { set { it.plusMonths(-1, calendar) } }, { set { it.plusMonths(1, calendar) } })
            Stepper(stringResource(R.string.moment_year), date.year.toString(), { set { it.plusYears(-1, calendar) } }, { set { it.plusYears(1, calendar) } })
            Stepper(stringResource(R.string.moment_hour), shown.hour.toString(), { set { it.plusMillis(-HOUR) } }, { set { it.plusMillis(HOUR) } })
            Stepper(stringResource(R.string.moment_minute), shown.minute.toString(), { set { it.plusMillis(-MINUTE) } }, { set { it.plusMillis(MINUTE) } })
        }
        if (m.date is Date.JulianDay) Hint("JD ${Writer.num(utc.julianDay)}")
    }

    // the scale: Local is UT shown in a zone
    Label(stringResource(R.string.moment_clock))
    val local = zoneId != null
    val scales = buildList {
        add("local" to stringResource(R.string.moment_local))
        add("UT" to "UT")
        add("TT" to "TT")
        add("UTC" to "UTC")
        if (!Catalog.isEvent(s.task) || Catalog.printsLocalTime(s.task)) {
            add("LMT" to "LMT")
            add("LAT" to "LAT")
        }
    }
    Choice(scales, if (local) "local" else m.scale.name) { picked ->
        if (picked == "local") {
            vm.showIn(vm.zone ?: vm.region.zone)
            vm.change { it.copy(moment = it.moment.copy(scale = TimeScale.UT)) }
        } else {
            vm.showIn(null)
            vm.change { it.copy(moment = it.moment.copy(scale = TimeScale.valueOf(picked))) }
        }
    }
    if (local) {
        TextButton(onClick = { dialog = "zone" }) { Text(stringResource(R.string.moment_zone) + ": " + zoneId.id) }
        if (utc != null) Hint(stringResource(R.string.moment_in_ut, "${dateText(utc.date(calendar))} ${utc.clock() ?: "0:00"}"))
    }
    Hint(stringResource(R.string.moment_scale_hint))

    if (utc != null) {
        Choice(
            listOf(false to stringResource(R.string.moment_as_date), true to stringResource(R.string.moment_as_jd)),
            m.date is Date.JulianDay,
        ) { jd ->
            vm.change { st ->
                val w = WallTime.of(st.moment) ?: return@change st
                st.copy(
                    moment = if (jd) st.moment.copy(date = Date.JulianDay(w.julianDay, calendar), clock = null)
                    else st.moment.copy(date = w.date(calendar), clock = w.clock()),
                )
            }
        }
        Label(stringResource(R.string.moment_calendar_choice))
        Choice(
            listOf(
                CalendarChoice.Auto to stringResource(R.string.calendar_auto),
                CalendarChoice.Julian to stringResource(R.string.calendar_julian),
                CalendarChoice.Gregorian to stringResource(R.string.calendar_gregorian),
            ),
            calendar,
        ) { c ->
            vm.change { st ->
                st.copy(
                    moment = st.moment.copy(
                        date = when (val d = st.moment.date) {
                            is Date.Calendar -> d.copy(calendar = c)
                            is Date.JulianDay -> d.copy(calendar = c)
                            else -> d
                        },
                    ),
                )
            }
        }
    }

    when (dialog) {
        "date" -> if (m.date is Date.JulianDay && zoneId == null) {
            ValueDialog(
                stringResource(R.string.moment_jd), Writer.num(m.date.value), null,
                read = { it.trim().replace(',', '.').toDoubleOrNull() },
                onDone = { v -> dialog = null; vm.change { st -> st.copy(moment = st.moment.copy(date = Date.JulianDay(v, calendar))) } },
                onDismiss = { dialog = null },
            )
        } else {
            val d = shown?.date(calendar)
            ValueDialog(
                stringResource(R.string.moment_calendar), d?.let { "${it.day}.${it.month}.${it.year}" }.orEmpty(), "D.M.YYYY",
                read = { t -> (Parser.date(t.trim()) as? Date.Calendar)?.takeIf { it.month in 1..12 && it.day in 1..31 } },
                onDone = { d2 -> dialog = null; set { it.with(d2.copy(calendar = calendar)) } },
                onDismiss = { dialog = null },
            )
        }
        "time" -> ValueDialog(
            stringResource(R.string.moment_time), shown?.clock() ?: "0:00", "H:MM:SS",
            read = { WallTime.millis(it.trim())?.takeIf { ms -> ms < 24 * HOUR } },
            onDone = { ms -> dialog = null; set { it.copy(millis = ms) } },
            onDismiss = { dialog = null },
        )
        "zone" -> ValueDialog(
            stringResource(R.string.moment_zone), vm.zone.orEmpty(),
            stringResource(R.string.moment_zone_hint) + "\n" + stringResource(R.string.moment_device_zone, ZoneId.systemDefault().id),
            read = { WallTime.zone(it) },
            onDone = { z -> dialog = null; vm.showIn(z.id) },
            onDismiss = { dialog = null },
        )
    }
}

// ---------------------------------------------------------------- Steps

@Composable
private fun unitName(u: StepUnit) = stringResource(
    when (u) {
        StepUnit.Days -> R.string.unit_days
        StepUnit.Minutes -> R.string.unit_minutes
        StepUnit.Seconds -> R.string.unit_seconds
        StepUnit.Months -> R.string.unit_months
        StepUnit.Years -> R.string.unit_years
    },
)

@Composable
fun stepsSummary(s: CommandState): String {
    val st = s.steps
    if (st.count <= 1) return stringResource(R.string.steps_one)
    if (Catalog.isEvent(s.task)) return st.count.toString()
    val last = WallTime.last(s)
    val calendar = (s.moment.date as? Date.Calendar)?.calendar ?: CalendarChoice.Auto
    val to = last?.let { "${dateText(it.date(calendar))} ${it.clock() ?: "0:00"}" } ?: "?"
    return stringResource(R.string.steps_summary, st.count, Writer.num(st.step), unitName(st.unit), to)
}

@Composable
fun StepsCard(s: CommandState, vm: CliViewModel) {
    val st = s.steps
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    fun set(how: (Steps) -> Steps) = vm.change { it.copy(steps = how(it.steps)) }
    val countLabel = stringResource(
        when (s.task) {
            is Task.RiseSet -> R.string.steps_days
            else -> if (Catalog.isEvent(s.task)) R.string.steps_events else R.string.steps_count
        },
    )
    Stepper(countLabel, st.count.toString(), { set { it.copy(count = (it.count - 1).coerceAtLeast(1)) } }, { set { it.copy(count = it.count + 1) } }) {
        dialog = "count"
    }
    Choice(COUNTS.map { it to it.toString() }, st.count) { n -> set { it.copy(count = n) } }

    if (Catalog.Part.StepSize in Catalog.parts(s)) {
        fun by(d: Double) = set { val next = it.step + d; it.copy(step = if (next == 0.0) next + d else next) }
        Stepper(stringResource(R.string.steps_size), Writer.num(st.step), { by(-1.0) }, { by(1.0) }) { dialog = "step" }
        Choice(StepUnit.entries.map { it to unitName(it) }, st.unit) { u -> set { it.copy(unit = u) } }
    }

    when (dialog) {
        "count" -> ValueDialog(
            countLabel, st.count.toString(), null,
            read = { it.trim().toIntOrNull()?.takeIf { n -> n >= 1 } },
            onDone = { n -> dialog = null; set { it.copy(count = n) } },
            onDismiss = { dialog = null }, number = true,
        )
        "step" -> ValueDialog(
            stringResource(R.string.steps_size), Writer.num(st.step), null,
            read = { it.trim().replace(',', '.').toDoubleOrNull()?.takeIf { d -> d != 0.0 && d.isFinite() } },
            onDone = { d -> dialog = null; set { it.copy(step = d) } },
            onDismiss = { dialog = null }, number = true,
        )
    }
}

// ---------------------------------------------------------------- Bodies

fun Task.bodies(): String? = when (this) {
    is Task.Positions -> bodies
    is Task.OrbitalElements -> bodies
    else -> null
}

fun Task.withBodies(b: String): Task = when (this) {
    is Task.Positions -> copy(bodies = b)
    is Task.OrbitalElements -> copy(bodies = b)
    else -> this
}

@Composable
fun bodiesSummary(s: CommandState): String {
    val bodies = s.task.bodies() ?: return ""
    val names = bodyNames()
    val set = bodies.firstOrNull()?.takeIf { it in Catalog.SETS }
    if (set != null) {
        return stringResource(
            when (set) {
                'd' -> R.string.set_d
                'p' -> R.string.set_p
                'h' -> R.string.set_h
                else -> R.string.set_a
            },
        )
    }
    val letters = Catalog.expand(bodies)
    if (letters.isEmpty()) return stringResource(R.string.bodies_none)
    return letters.take(6).map { names[it] ?: it.toString() }.joinToString(", ") + if (letters.length > 6) " +${letters.length - 6}" else ""
}

@Composable
fun BodiesCard(s: CommandState, vm: CliViewModel) {
    val task = s.task
    val bodies = task.bodies() ?: return
    val names = bodyNames()
    var dialog by rememberSaveable { mutableStateOf<Char?>(null) }
    var more by rememberSaveable { mutableStateOf(false) }
    fun set(b: String) = vm.change { it.copy(task = it.task.withBodies(b)) }

    Label(stringResource(R.string.bodies_sets))
    val set = bodies.firstOrNull()?.takeIf { it in Catalog.SETS && bodies.length <= 2 }
    Choice(
        listOf(
            'd' to stringResource(R.string.set_d), 'p' to stringResource(R.string.set_p),
            'h' to stringResource(R.string.set_h), 'a' to stringResource(R.string.set_a),
        ),
        set,
    ) { set(BodyList.withSet(bodies, it)) }

    BODY_GROUPS.forEach { (title, letters) ->
        Label(stringResource(title))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            letters.forEach { c ->
                FilterChip(
                    selected = BodyList.contains(bodies, c),
                    onClick = { set(BodyList.toggle(bodies, c)) },
                    label = { Text(names[c] ?: c.toString()) },
                )
            }
        }
    }

    // the numbers behind s f v z
    val o = s.objects
    "sfvz".filter { BodyList.contains(bodies, it) }.forEach { c ->
        val value = when (c) {
            's' -> o.asteroid
            'f' -> o.star
            'v' -> o.moon
            else -> o.fictitious
        }
        OutlinedButton(onClick = { dialog = c }) { Text("${names[c]}: ${value ?: "?"}") }
    }

    if (task is Task.Positions || task is Task.OrbitalElements) {
        TextButton(onClick = { more = !more }) { Text(stringResource(if (more) R.string.card_less else R.string.card_more)) }
        if (more || task.relation != null) {
            Label(stringResource(R.string.bodies_relation))
            val kinds = listOf(
                null to stringResource(R.string.relation_none),
                RelationKind.Difference to stringResource(R.string.relation_d),
                RelationKind.HelioDifference to stringResource(R.string.relation_dh),
                RelationKind.Midpoint to stringResource(R.string.relation_D),
            )
            Choice(kinds, task.relation?.kind) { k ->
                vm.change { st ->
                    val t = st.task
                    st.copy(task = t.withRelation(k?.let { Relation(it, Catalog.secondBody(it, st.observer, t.relation?.body, t.bodies().orEmpty())) }))
                }
            }
            task.relation?.let { r ->
                SecondBodyChoice(r, s.observer) { c ->
                    vm.change { st -> st.copy(task = st.task.withRelation(st.task.relation?.copy(body = c))) }
                }
            }
        }
    }

    dialog?.let { c -> NumberedDialog(c, names[c].orEmpty(), vm) { dialog = null } }
}

/** the planets, the nodes, the apogees and the asteroids as chips, the fictitious bodies in a list of all */
@Composable
private fun SecondBodyChoice(r: Relation, observer: Observer, onPick: (Char) -> Unit) {
    val names = bodyNames()
    var all by rememberSaveable { mutableStateOf(false) }
    val known = Catalog.secondBodies(r.kind, observer)
    val chips = BODY_LETTERS.filter { it in known && (it !in Catalog.SETS.getValue('h')) || it == r.body }
    Choice(chips.map { it to (names[it] ?: it.toString()) }, r.body, onPick)
    TextButton(onClick = { all = true }) { Text(stringResource(R.string.bodies_all)) }
    if (all) {
        ListDialog(
            stringResource(R.string.bodies_relation), BODY_LETTERS.filter { it in known }.toList(), { "$it  ${names[it]}" },
            { all = false; onPick(it) }, { all = false },
        )
    }
}

@Composable
fun NumberedDialog(letter: Char, title: String, vm: CliViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val names = bodyNames()
    val numbered = numberedNames()
    var typed by rememberSaveable { mutableStateOf(false) }
    fun put(value: String) {
        onClose()
        vm.change { st ->
            val o = st.objects
            st.copy(
                objects = when (letter) {
                    's' -> o.copy(asteroid = value)
                    'f' -> o.copy(star = value)
                    'v' -> o.copy(moon = value)
                    else -> o.copy(fictitious = value)
                },
            )
        }
    }
    if (typed) {
        ValueDialog(
            title, "", null,
            read = { t -> t.trim().takeIf { it.isNotEmpty() && (letter == 'f' || it.toIntOrNull() != null) } },
            onDone = ::put, onDismiss = onClose,
        )
        return
    }
    val other = stringResource(R.string.dialog_number, "") to { typed = true }
    when (letter) {
        'f' -> {
            val stars by produceState<List<Star>?>(null) {
                value = withContext(Dispatchers.IO) {
                    runCatching { context.assets.open("ephe/sefstars.txt").bufferedReader().use { Stars.parse(it.readText()) } }.getOrDefault(emptyList())
                }
            }
            ListDialog(
                title, stars.orEmpty(),
                label = { st -> "${st.name} (${st.designation})" + (st.magnitude?.let { " ${String.format(Locale.ROOT, "%.2f", it)}m" } ?: "") },
                onPick = { put(it.argument) }, onDismiss = onClose, extra = other,
            )
        }
        'z' -> {
            val list by produceState<List<Numbered>?>(null) {
                value = withContext(Dispatchers.IO) {
                    runCatching { context.assets.open("ephe/seorbel.txt").bufferedReader().use { NumberedBodies.fictitious(it.readText()) } }.getOrDefault(emptyList())
                }
            }
            ListDialog(title, list.orEmpty(), { "${it.number}  ${fictitious(it, names)}" }, { put(it.number.toString()) }, onClose, other)
        }
        else -> ListDialog(
            title,
            if (letter == 's') NumberedBodies.ASTEROIDS else NumberedBodies.MOONS,
            { "${it.number}  ${numbered[it.number]}" }, { put(it.number.toString()) }, onClose, other,
        )
    }
}

// ---------------------------------------------------------------- Place

private fun deg(v: Double, plus: Char, minus: Char) =
    String.format(Locale.ROOT, "%.4f", kotlin.math.abs(v)).trimEnd('0').trimEnd('.') + (if (v < 0) minus else plus)

@Composable
fun placeSummary(s: CommandState): String {
    val p = s.place ?: return stringResource(R.string.place_none)
    return "${deg(p.longitude, 'E', 'W')} ${deg(p.latitude, 'N', 'S')} ${stringResource(R.string.place_meters, Writer.num(p.altitude))}" +
        if (s.observer == Observer.Topocentric) " · " + stringResource(R.string.place_topo_short) else ""
}

/** the place has no effect: no topocentric view, no cusps, no columns of the horizon */
fun placeUnused(s: CommandState): Boolean {
    val t = s.task as? Task.Positions ?: return false
    return !s.moment.scale.isLocal && s.observer != Observer.Topocentric && t.houses == null && s.output.columns.none { it in Catalog.COLUMNS_PLACE }
}

@SuppressLint("MissingPermission")
@Composable
fun PlaceCard(s: CommandState, vm: CliViewModel, isTv: Boolean) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val p = s.place
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<Address>?>(null) }
    fun set(how: (Place) -> Place) = vm.change { it.copy(place = how(it.place ?: vm.defaultPlace)) }

    val located: (Location?) -> Unit = { loc ->
        if (loc == null) {
            status = resources.getString(R.string.place_no_location)
        } else {
            status = null
            set { it.copy(longitude = Degrees.round(loc.longitude, 4), latitude = Degrees.round(loc.latitude, 4), altitude = if (loc.hasAltitude()) Math.round(loc.altitude).toDouble() else it.altitude) }
        }
    }
    fun locate() {
        val lm = context.getSystemService(LocationManager::class.java) ?: return located(null)
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { lm.isProviderEnabled(it) }
            ?: return located(lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER))
        status = resources.getString(R.string.place_locating)
        LocationManagerCompat.getCurrentLocation(lm, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(context)) {
            located(it ?: lm.getLastKnownLocation(provider))
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) locate() else status = resources.getString(R.string.place_denied)
    }
    fun gps() {
        val have = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (have) locate() else ask.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    // stage 6: the places of earlier runs, the starred first
    val kept by vm.places.collectAsStateWithLifecycle()
    if (kept.isNotEmpty()) {
        Label(stringResource(R.string.kept_recent))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kept.take(KEPT_CHIPS).forEach { k ->
                val here = p != null && p.longitude == k.longitude && p.latitude == k.latitude && p.altitude == k.altitude
                FilterChip(here, { vm.use(k) }, { Text((if (k.favorite) "★ " else "") + (k.name ?: placeCoordinates(k)), Modifier.sayStarred(k.name ?: placeCoordinates(k), k.favorite)) })
            }
        }
    }
    // "Choose the place" and "Without a place" go away when pressed: the remote's focus goes to the row's first button
    val rowFocus = remember { FocusRequester() }
    var refocus by remember { mutableStateOf(false) }
    LaunchedEffect(p == null) { if (refocus) { refocus = false; runCatching { rowFocus.requestFocus() } } }
    val buttons = buildList<Pair<Int, () -> Unit>> {
        if (p == null) add(R.string.place_set to { refocus = true; set { it } })
        if (!isTv) add(R.string.place_gps to ::gps)
        if (Geocoder.isPresent()) add(R.string.place_search to { dialog = "search" })
        // an event always has a place
        if (p != null && s.observer != Observer.Topocentric && !Catalog.isEvent(s.task)) {
            add(R.string.place_clear to { refocus = true; vm.change { it.copy(place = null) } })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.forEachIndexed { i, (text, click) ->
            OutlinedButton(onClick = click, if (i == 0) Modifier.focusRequester(rowFocus) else Modifier) { Text(stringResource(text)) }
        }
    }
    status?.let { Hint(it) }

    if (p != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stepper(
                stringResource(R.string.place_longitude), deg(p.longitude, 'E', 'W'),
                { set { it.copy(longitude = (it.longitude - 1).coerceAtLeast(-180.0)) } },
                { set { it.copy(longitude = (it.longitude + 1).coerceAtMost(180.0)) } },
            ) { dialog = "lon" }
            Stepper(
                stringResource(R.string.place_latitude), deg(p.latitude, 'N', 'S'),
                { set { it.copy(latitude = (it.latitude - 1).coerceAtLeast(-90.0)) } },
                { set { it.copy(latitude = (it.latitude + 1).coerceAtMost(90.0)) } },
            ) { dialog = "lat" }
            Stepper(
                stringResource(R.string.place_altitude), Writer.num(p.altitude),
                { set { it.copy(altitude = it.altitude - 100) } },
                { set { it.copy(altitude = it.altitude + 100) } },
            ) { dialog = "alt" }
        }
    }

    if (Catalog.Part.Observer in Catalog.parts(s) && Catalog.observes(s.task, Observer.Topocentric) && (s.observer == Observer.Geocentric || s.observer == Observer.Topocentric)) {
        Toggle(stringResource(R.string.place_topo), s.observer == Observer.Topocentric) { on ->
            vm.change { it.copy(observer = if (on) Observer.Topocentric else Observer.Geocentric) }
        }
    }
    if (placeUnused(s)) Hint(stringResource(R.string.place_unused), warningColor())

    val hint = stringResource(R.string.place_degrees_hint)
    when (dialog) {
        "lon" -> ValueDialog(
            stringResource(R.string.place_longitude), p?.let { Writer.num(it.longitude) }.orEmpty(), hint,
            read = { Degrees.parse(it, 180.0, "EW") },
            onDone = { v -> dialog = null; set { it.copy(longitude = v) } }, onDismiss = { dialog = null },
        )
        "lat" -> ValueDialog(
            stringResource(R.string.place_latitude), p?.let { Writer.num(it.latitude) }.orEmpty(), hint,
            read = { Degrees.parse(it, 90.0, "NS") },
            onDone = { v -> dialog = null; set { it.copy(latitude = v) } }, onDismiss = { dialog = null },
        )
        "alt" -> ValueDialog(
            stringResource(R.string.place_altitude), p?.let { Writer.num(it.altitude) }.orEmpty(), null,
            read = { it.trim().replace(',', '.').toDoubleOrNull()?.takeIf { a -> a in -500.0..20000.0 } },
            onDone = { v -> dialog = null; set { it.copy(altitude = v) } }, onDismiss = { dialog = null }, number = true,
        )
        "search" -> ValueDialog(
            stringResource(R.string.place_search), "", stringResource(R.string.place_search_hint),
            read = { it.trim().takeIf { t -> t.isNotEmpty() } },
            onDone = { name ->
                dialog = null
                status = resources.getString(R.string.place_searching)
                scope.launch {
                    @Suppress("DEPRECATION")
                    val list = withContext(Dispatchers.IO) { runCatching { Geocoder(context).getFromLocationName(name, 8) }.getOrNull() }
                    status = if (list.isNullOrEmpty()) resources.getString(R.string.place_nothing) else null
                    found = list?.takeIf { it.isNotEmpty() }
                }
            },
            onDismiss = { dialog = null },
        )
    }
    found?.let { list ->
        ListDialog(
            stringResource(R.string.place_search), list,
            label = { a -> (a.getAddressLine(0) ?: a.featureName ?: "") + "\n" + deg(a.longitude, 'E', 'W') + " " + deg(a.latitude, 'N', 'S') },
            onPick = { a ->
                found = null
                val name = a.locality ?: a.featureName ?: a.getAddressLine(0)
                val place = (p ?: vm.defaultPlace).copy(longitude = Degrees.round(a.longitude, 4), latitude = Degrees.round(a.latitude, 4))
                if (name != null) vm.found(place, name) else set { place }
            },
            onDismiss = { found = null },
        )
    }
}

// ---------------------------------------------------------------- Columns

@Composable
fun columnsSummary(s: CommandState): String {
    val names = columnNames()
    val cols = ColumnList.split(s.output.columns)
    return s.output.columns + " · " + cols.take(3).joinToString(", ") { names[it] ?: it } + if (cols.size > 3) "…" else ""
}

@Composable
fun ColumnsCard(s: CommandState, vm: CliViewModel) {
    val names = columnNames()
    val format = s.output.columns
    val cols = ColumnList.split(format)
    var pick by rememberSaveable { mutableIntStateOf(-1) }
    fun set(how: (Output) -> Output) = vm.change { it.copy(output = how(it.output)) }

    Label(stringResource(R.string.columns_presets))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        COLUMN_PRESETS.forEach { pr ->
            val on = format == pr.columns && (!pr.csv || s.output.separator == ",")
            FilterChip(
                selected = on,
                onClick = {
                    pick = -1
                    set { if (pr.csv) it.copy(columns = pr.columns, separator = ",", header = Header.Never) else it.copy(columns = pr.columns) }
                },
                label = { Text(stringResource(pr.title)) },
            )
        }
    }

    Label(stringResource(R.string.columns_selected))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cols.forEachIndexed { i, c ->
            FilterChip(selected = i == pick, onClick = { pick = if (pick == i) -1 else i }, label = { Text("$c · ${names[c] ?: c}") })
        }
    }
    if (pick in cols.indices) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { set { it.copy(columns = ColumnList.move(it.columns, pick, -1)) }; if (pick > 0) pick-- }, enabled = pick > 0) {
                val left = stringResource(R.string.columns_left)
                Text("← $left", Modifier.semantics { contentDescription = left })
            }
            OutlinedButton(onClick = { set { it.copy(columns = ColumnList.move(it.columns, pick, 1)) }; if (pick < cols.size - 1) pick++ }, enabled = pick < cols.size - 1) {
                val right = stringResource(R.string.columns_right)
                Text("$right →", Modifier.semantics { contentDescription = right })
            }
            OutlinedButton(onClick = { val c = cols[pick]; pick = -1; set { it.copy(columns = ColumnList.toggle(it.columns, c)) } }) {
                val remove = stringResource(R.string.columns_remove)
                Text("✕ $remove", Modifier.semantics { contentDescription = remove })
            }
        }
    }

    Label(stringResource(R.string.columns_add))
    COLUMN_GROUPS.forEach { (title, keys) ->
        Hint(stringResource(title))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.forEach { c ->
                FilterChip(
                    selected = c in cols,
                    onClick = { pick = -1; set { it.copy(columns = ColumnList.toggle(it.columns, c)) } },
                    label = { Text(names[c] ?: c) },
                )
            }
        }
    }

    ColumnList.sample(format, s.output.separator)?.let {
        Label(stringResource(R.string.columns_sample))
        Text(
            it,
            Modifier.horizontalScroll(rememberScrollState()),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            softWrap = false,
        )
    }
}

// ---------------------------------------------------------------- Layout

@Composable
fun layoutSummary(s: CommandState): String {
    val o = s.output
    val parts = buildList {
        if (o.header != Header.First) add(stringResource(R.string.layout_header) + ": " + stringResource(headerName(o.header)))
        o.separator?.let { add(stringResource(R.string.layout_separator) + ": " + if (it == "\t") stringResource(R.string.sep_tab) else it) }
        if (o.horizontal) add("-hor")
        o.rounding.option?.let(::add)
        if (o.extraPrecision) add("-ep")
        if (o.dms) add("-dms")
        if (o.fileLimits) add("-lim")
        if (o.short) add("-short")
    }
    return if (parts.isEmpty()) stringResource(R.string.layout_default) else parts.joinToString(", ")
}

private fun headerName(h: Header) = when (h) {
    Header.First -> R.string.header_first
    Header.Never -> R.string.header_never
    Header.Always -> R.string.header_always
}

@Composable
fun LayoutCard(s: CommandState, vm: CliViewModel) {
    val o = s.output
    fun set(how: (Output) -> Output) = vm.change { it.copy(output = how(it.output)) }
    Label(stringResource(R.string.layout_header))
    Choice(Header.entries.filter { it != Header.Always || Catalog.repeatsHeader(s.task) }.map { it to stringResource(headerName(it)) }, o.header) { h -> set { it.copy(header = h) } }
    if (Catalog.hasSeparator(s.task)) {
        Label(stringResource(R.string.layout_separator))
        Choice(
            listOf(
                null to stringResource(R.string.sep_blank), "\t" to stringResource(R.string.sep_tab),
                "," to ",", ";" to ";", "|" to "|",
            ),
            o.separator,
        ) { sep -> set { it.copy(separator = sep) } }
    }
    if (Catalog.hasNumbers(s.task)) {
        Toggle(stringResource(R.string.layout_hor), o.horizontal) { v -> set { it.copy(horizontal = v) } }
        Label(stringResource(R.string.layout_rounding))
        Choice(
            listOf(
                Rounding.None to stringResource(R.string.round_none), Rounding.Seconds to stringResource(R.string.round_sec),
                Rounding.Minutes to stringResource(R.string.round_min),
            ),
            o.rounding,
        ) { r -> set { it.copy(rounding = r) } }
        Toggle(stringResource(R.string.layout_ep), o.extraPrecision) { v -> set { it.copy(extraPrecision = v) } }
        if (Catalog.hasDms(s.task)) Toggle(stringResource(R.string.layout_dms), o.dms) { v -> set { it.copy(dms = v) } }
    }
    if (Catalog.hasFileLimits(s.task)) Toggle(stringResource(R.string.layout_lim), o.fileLimits) { v -> set { it.copy(fileLimits = v) } }
    if (Catalog.hasShort(s.task)) Toggle(stringResource(R.string.layout_short), o.short) { v -> set { it.copy(short = v) } }
}

// ---------------------------------------------------------------- Ephemeris

fun Engine.label(): Int = when (this) {
    Engine.Swiss -> R.string.engine_swiss
    Engine.Moshier -> R.string.engine_moshier
    Engine.Jpl -> R.string.engine_jpl
}

/** the engine the command will use: its own option first */
fun used(s: CommandState, engine: Engine?): Engine = when (s.ephemeris) {
    Ephemeris.Swiss -> Engine.Swiss
    Ephemeris.Moshier -> Engine.Moshier
    is Ephemeris.Jpl -> Engine.Jpl
    null -> engine ?: Engine.Swiss
}

@Composable
fun EphemerisCard(s: CommandState, vm: CliViewModel, engine: Engine?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Engine.entries.forEach {
            FilterChip(
                selected = it == used(s, engine),
                modifier = Modifier.testTag("engine_${it.name}"),
                onClick = {
                    vm.choose(it)
                    // the choice of the screen is the one that counts: the command's own option goes away
                    if (s.ephemeris != null) vm.change { st -> st.copy(ephemeris = null) }
                },
                label = { Text(stringResource(it.label())) },
            )
        }
    }
    if (used(s, engine) == Engine.Jpl) {
        val files by vm.files.collectAsStateWithLifecycle()
        val jpl = files.orEmpty().map { it.path }.filter { it.endsWith(".eph") }
        val named = (s.ephemeris as? Ephemeris.Jpl)?.file ?: Catalog.DEFAULT_JPL
        if (jpl.isNotEmpty()) Choice(jpl.map { it to it }, named) { vm.useJpl(it) }
    }
    Hint(stringResource(R.string.engine_hint))
}
