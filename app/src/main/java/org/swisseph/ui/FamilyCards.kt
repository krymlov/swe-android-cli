package org.swisseph.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.unit.dp
import org.swisseph.builder.Atmosphere
import org.swisseph.builder.Ayanamsas
import org.swisseph.builder.Catalog
import org.swisseph.builder.Centrality
import org.swisseph.builder.CommandState
import org.swisseph.builder.Correction
import org.swisseph.builder.EclipseType
import org.swisseph.builder.Eye
import org.swisseph.builder.HelpTopic
import org.swisseph.builder.HouseSystems
import org.swisseph.builder.Houses
import org.swisseph.builder.LunarScope
import org.swisseph.builder.Observer
import org.swisseph.builder.Plane
import org.swisseph.builder.Speed
import org.swisseph.builder.Task
import org.swisseph.builder.Writer
import org.swisseph.builder.Zodiac
import org.swisseph.builder.relation
import org.swisseph.builder.houses
import org.swisseph.builder.withHouses
import org.swisseph.builder.withZodiac
import swisseph.R

/*
 * Stage 5: the cards of the other tasks (ARCHITECTURE.md, 6.2): what to compute, the options of an event, houses,
 * observer, zodiac, precision, atmosphere and the eye. Like the cards of stage 4 they only change the state;
 * the line is written by Writer and checked by Rules.
 */

// ---------------------------------------------------------------- Task

/** the tasks as chips; the rare ones under "More" */
private val TASKS = listOf("positions", "orbel", "ayanamsa", "solecl", "lunecl", "occult", "rise", "metr", "hev")
private val RARE_TASKS = listOf("astpos", "testaa", "help")

private fun kind(task: Task): String = when (task) {
    is Task.Positions -> "positions"
    is Task.OrbitalElements -> "orbel"
    is Task.Ayanamsa -> "ayanamsa"
    is Task.SolarEclipse -> "solecl"
    is Task.LunarEclipse -> "lunecl"
    is Task.Occultation -> "occult"
    is Task.RiseSet -> "rise"
    is Task.MeridianTransit -> "metr"
    is Task.Heliacal -> "hev"
    is Task.AsteroidsNear -> "astpos"
    is Task.AaTest -> "testaa"
    is Task.Help -> "help"
    Task.Raw -> "raw"
}

fun taskName(task: Task): Int = taskName(kind(task))

private fun taskName(kind: String): Int = when (kind) {
    "positions" -> R.string.b_task_positions
    "orbel" -> R.string.task_orbel
    "ayanamsa" -> R.string.task_ayanamsa
    "solecl" -> R.string.task_solecl
    "lunecl" -> R.string.task_lunecl
    "occult" -> R.string.task_occult
    "rise" -> R.string.task_rise
    "metr" -> R.string.task_metr
    "hev" -> R.string.task_hev
    "astpos" -> R.string.task_astpos
    "testaa" -> R.string.task_testaa
    "help" -> R.string.task_help
    else -> R.string.task_raw
}

/** a new task keeps what the old one had in common with it: the bodies, the target, the ayanamsa */
internal fun switchTo(kind: String, s: CommandState): Task {
    val bodies = s.task.bodies() ?: Catalog.MAIN_SET
    val target = Catalog.target(s.task)
    return when (kind) {
        "positions" -> Task.Positions(bodies, s.task.relation, s.task.houses)
        "orbel" -> Task.OrbitalElements(bodies, s.task.relation).withHouses(s.task.houses)
        "ayanamsa" -> Task.Ayanamsa((s.zodiac as? Zodiac.Sidereal)?.mode ?: 1)
        "solecl" -> Task.SolarEclipse()
        "lunecl" -> Task.LunarEclipse()
        "occult" -> Task.Occultation(target?.takeIf { it != Catalog.MOON && it !in Catalog.ONLY_GEOCENTRIC } ?: '3')
        "rise" -> Task.RiseSet(target ?: Catalog.SUN)
        "metr" -> Task.MeridianTransit(target ?: Catalog.SUN)
        "hev" -> Task.Heliacal(target?.takeIf { it in Catalog.targets(Task.Heliacal()) } ?: '3')
        "astpos" -> Task.AsteroidsNear(0.0)
        "testaa" -> Task.AaTest(95)
        else -> Task.Help()
    }
}

/** [s] with a new task; an ayanamsa takes the number of the zodiac and starts from the Earth: the rest would only change its header */
internal fun switched(kind: String, s: CommandState): CommandState {
    val n = s.copy(task = switchTo(kind, s))
    return if (n.task is Task.Ayanamsa) n.copy(zodiac = n.zodiac as? Zodiac.User ?: Zodiac.Tropical, observer = Observer.Geocentric) else n
}

@Composable
fun taskSummary(task: Task): String = stringResource(taskName(task)).replaceFirstChar { it.uppercase() }

@Composable
fun TaskCard(s: CommandState, vm: CliViewModel) {
    val now = kind(s.task)
    var more by rememberSaveable { mutableStateOf(now in RARE_TASKS) }
    val shown = if (more) TASKS + RARE_TASKS else TASKS
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { k ->
            FilterChip(
                selected = k == now,
                onClick = { if (k != now) vm.switchTask { switched(k, it) } },
                label = { Text(stringResource(taskName(k)).replaceFirstChar { it.uppercase() }) },
                modifier = Modifier.testTag("task_$k"),
            )
        }
    }
    TextButton(onClick = { more = !more }) { Text(stringResource(if (more) R.string.card_less else R.string.card_more)) }
    if (vm.canGoBack) OutlinedButton(onClick = vm::backToTask) { Text(stringResource(R.string.task_back)) }
}

// ---------------------------------------------------------------- Event

@Composable
fun eventSummary(s: CommandState): String {
    val names = bodyNames()
    val target = Catalog.target(s.task)?.let { t ->
        when (t) {
            's' -> s.objects.asteroid?.let { "${names[t]} $it" }
            'f' -> s.objects.star
            else -> null
        } ?: names[t] ?: t.toString()
    }
    return when (val t = s.task) {
        is Task.SolarEclipse -> typesText(t.types) + (if (t.local) " · " + stringResource(R.string.ev_local_short) else "")
        is Task.LunarEclipse -> typesText(t.types) + (if (t.scope != LunarScope.Global) " · " + stringResource(R.string.ev_local_short) else "")
        is Task.Occultation -> listOfNotNull(target, typesText(t.types)).joinToString(" · ")
        is Task.RiseSet -> listOfNotNull(target, if (t.hindu) stringResource(R.string.rise_hindu_short) else null).joinToString(" · ")
        is Task.MeridianTransit -> target.orEmpty()
        is Task.Heliacal -> "${target.orEmpty()} · ${stringResource(HEV_EVENTS[t.event.coerceIn(0, 4)])}"
        is Task.Ayanamsa -> Ayanamsas.name(t.mode and 0xFF)
        is Task.AsteroidsNear -> "${Writer.num(t.longitude)}° ± ${Writer.num(t.orb)}°"
        is Task.AaTest -> "19${t.year}"
        is Task.Help -> stringResource(helpName(t.topic))
        else -> ""
    }
}

@Composable
private fun typesText(types: Set<EclipseType>): String =
    if (types.isEmpty()) stringResource(R.string.ev_any) else EclipseType.entries.filter { it in types }.map { stringResource(typeName(it)) }.joinToString(", ")

private fun typeName(t: EclipseType) = when (t) {
    EclipseType.Total -> R.string.ecl_total
    EclipseType.Annular -> R.string.ecl_annular
    EclipseType.AnnularTotal -> R.string.ecl_anntot
    EclipseType.Partial -> R.string.ecl_partial
    EclipseType.Penumbral -> R.string.ecl_penumbral
}

private val HEV_EVENTS = listOf(R.string.hev_0, R.string.hev_1, R.string.hev_2, R.string.hev_3, R.string.hev_4)

private fun helpName(t: HelpTopic) = when (t) {
    HelpTopic.All -> R.string.help_all
    HelpTopic.Commands -> R.string.help_cmd
    HelpTopic.Planets -> R.string.help_plan
    HelpTopic.Format -> R.string.help_form
    HelpTopic.Date -> R.string.help_date
    HelpTopic.Examples -> R.string.help_examp
}

/** chips of which any number is chosen */
@Composable
private fun <T> Several(items: List<Pair<T, String>>, chosen: Set<T>, onChange: (Set<T>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (value, label) ->
            FilterChip(selected = value in chosen, onClick = { onChange(if (value in chosen) chosen - value else chosen + value) }, label = { Text(label) })
        }
    }
}

@Composable
fun EventCard(s: CommandState, vm: CliViewModel) {
    fun set(how: (Task) -> Task) = vm.change { it.copy(task = how(it.task)) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val names = bodyNames()

    @Composable
    fun target(current: Char, put: (Task, Char) -> Task) {
        Label(stringResource(R.string.ev_target))
        Choice(Catalog.targets(s.task).map { it to (names[it] ?: it.toString()) }, current) { c ->
            set { put(it, c) }
            if (c == 's' || c == 'f') dialog = c.toString()
        }
    }

    @Composable
    fun types(allowed: List<EclipseType>, chosen: Set<EclipseType>, put: (Task, Set<EclipseType>) -> Task) {
        Label(stringResource(R.string.ev_types))
        Several(allowed.map { it to stringResource(typeName(it)) }, chosen) { n -> set { put(it, n) } }
        if (chosen.isEmpty()) Hint(stringResource(R.string.ev_any_hint))
    }

    when (val t = s.task) {
        is Task.SolarEclipse -> {
            types(listOf(EclipseType.Total, EclipseType.Annular, EclipseType.AnnularTotal, EclipseType.Partial), t.types) { x, n -> (x as Task.SolarEclipse).copy(types = n) }
            // for a place it selects nothing; one that is left there without a kind is an error, and can be taken back
            if (!t.local || t.centrality != null) {
                Label(stringResource(R.string.ev_centrality))
                Choice(
                    listOf(null to stringResource(R.string.ev_any), Centrality.Central to stringResource(R.string.central), Centrality.NonCentral to stringResource(R.string.noncentral)),
                    t.centrality,
                ) { c -> set { (it as Task.SolarEclipse).copy(centrality = c) } }
            }
            Toggle(stringResource(R.string.ev_local), t.local) { b -> set { (it as Task.SolarEclipse).copy(local = b) } }
            Toggle(stringResource(R.string.ev_backward), t.backward) { b -> set { (it as Task.SolarEclipse).copy(backward = b) } }
        }
        is Task.LunarEclipse -> {
            types(listOf(EclipseType.Total, EclipseType.Partial, EclipseType.Penumbral), t.types) { x, n -> (x as Task.LunarEclipse).copy(types = n) }
            Label(stringResource(R.string.lun_scope))
            Choice(
                listOf(LunarScope.Global to stringResource(R.string.scope_global), LunarScope.Local to stringResource(R.string.scope_local), LunarScope.How to stringResource(R.string.scope_how)),
                t.scope,
            ) { c -> set { (it as Task.LunarEclipse).copy(scope = c) } }
            Toggle(stringResource(R.string.ev_backward), t.backward) { b -> set { (it as Task.LunarEclipse).copy(backward = b) } }
        }
        is Task.Occultation -> {
            target(t.target) { x, c -> (x as Task.Occultation).copy(target = c) }
            Hint(stringResource(R.string.occult_hint))
            types(listOf(EclipseType.Total, EclipseType.Annular, EclipseType.Partial), t.types) { x, n -> (x as Task.Occultation).copy(types = n) }
            Toggle(stringResource(R.string.ev_local), t.local) { b -> set { (it as Task.Occultation).copy(local = b) } }
            Toggle(stringResource(R.string.ev_backward), t.backward) { b -> set { (it as Task.Occultation).copy(backward = b) } }
        }
        is Task.RiseSet -> {
            target(t.target) { x, c -> (x as Task.RiseSet).copy(target = c) }
            Toggle(stringResource(R.string.rise_hindu), t.hindu) { b -> set { (it as Task.RiseSet).copy(hindu = b) } }
            if (!t.hindu) {
                Toggle(stringResource(R.string.rise_center), t.center) { b -> set { (it as Task.RiseSet).copy(center = b) } }
                Toggle(stringResource(R.string.rise_refraction), t.refraction) { b -> set { (it as Task.RiseSet).copy(refraction = b) } }
            }
            Toggle(stringResource(R.string.rise_bottom), t.bottom) { b -> set { (it as Task.RiseSet).copy(bottom = b) } }
        }
        is Task.MeridianTransit -> target(t.target) { x, c -> (x as Task.MeridianTransit).copy(target = c) }
        is Task.Heliacal -> {
            target(t.target) { x, c -> (x as Task.Heliacal).copy(target = c) }
            Label(stringResource(R.string.hev_event))
            Choice(HEV_EVENTS.mapIndexed { i, r -> i to stringResource(r) }, t.event) { e -> set { (it as Task.Heliacal).copy(event = e) } }
            Toggle(stringResource(R.string.hev_av), t.arcusVisionis) { b -> set { (it as Task.Heliacal).copy(arcusVisionis = b) } }
        }
        is Task.Ayanamsa -> {
            Label(stringResource(R.string.ay_mode))
            AyanamsaChoice(t.mode and 0xFF) { m ->
                vm.change { st ->
                    when (val z = st.zodiac) {
                        Zodiac.Tropical -> st.copy(task = t.copy(mode = m or (t.mode and 0xFF.inv())))
                        is Zodiac.Sidereal -> st.withZodiac(z.copy(mode = m))
                        is Zodiac.User -> st.copy(task = t.copy(mode = m), zodiac = Zodiac.Tropical)
                    }
                }
            }
            Hint(stringResource(R.string.ay_hint))
        }
        is Task.AsteroidsNear -> {
            Stepper(stringResource(R.string.astpos_lon), Writer.num(t.longitude), {
                set { (it as Task.AsteroidsNear).copy(longitude = (t.longitude - 1 + 360) % 360) }
            }, { set { (it as Task.AsteroidsNear).copy(longitude = (t.longitude + 1) % 360) } }) { dialog = "lon" }
            Stepper(stringResource(R.string.astpos_orb), Writer.num(t.orb), {
                set { (it as Task.AsteroidsNear).copy(orb = maxOf(0.1, Math.round((t.orb - 0.1) * 10) / 10.0)) }
            }, { set { (it as Task.AsteroidsNear).copy(orb = minOf(Catalog.MAX_ORB, Math.round((t.orb + 0.1) * 10) / 10.0)) } }) { dialog = "orb" }
        }
        is Task.AaTest -> {
            Label(stringResource(R.string.aa_year))
            Choice(Catalog.AA_TESTS.keys.map { it to "19$it" }, t.year) { y -> set { Task.AaTest(y) } }
            Hint(stringResource(R.string.aa_hint))
        }
        is Task.Help -> Choice(HelpTopic.entries.map { it to stringResource(helpName(it)) }, t.topic) { h -> set { Task.Help(h) } }
        else -> Unit
    }

    when (dialog) {
        "s", "f" -> NumberedDialog(dialog!![0], names[dialog!![0]].orEmpty(), vm) { dialog = null }
        "lon", "orb" -> {
            val t = s.task as? Task.AsteroidsNear
            if (t == null) dialog = null else ValueDialog(
                stringResource(if (dialog == "lon") R.string.astpos_lon else R.string.astpos_orb),
                Writer.num(if (dialog == "lon") t.longitude else t.orb), null,
                read = { it.trim().replace(',', '.').toDoubleOrNull()?.takeIf { d -> d.isFinite() && d >= 0 && (dialog == "lon" || d <= Catalog.MAX_ORB) } },
                onDone = { d ->
                    val which = dialog
                    dialog = null
                    set { x -> (x as Task.AsteroidsNear).let { if (which == "lon") it.copy(longitude = d % 360) else it.copy(orb = d) } }
                },
                onDismiss = { dialog = null }, number = true,
            )
        }
    }
}

/** the frequent ayanamsas as chips, the others in a list */
@Composable
private fun AyanamsaChoice(mode: Int?, onPick: (Int) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    val chips = (Ayanamsas.FREQUENT + listOfNotNull(mode?.takeIf { it !in Ayanamsas.FREQUENT && it in Ayanamsas.NAMES.indices })).distinct()
    Choice(chips.map { it to Ayanamsas.name(it) }, mode, onPick)
    TextButton(onClick = { all = true }) { Text(stringResource(R.string.ay_all)) }
    if (all) {
        ListDialog(
            stringResource(R.string.ay_mode), Ayanamsas.NAMES.indices.toList(), { "$it  ${Ayanamsas.name(it)}" },
            { all = false; onPick(it) }, { all = false },
        )
    }
}

// ---------------------------------------------------------------- Houses

@Composable
fun housesSummary(s: CommandState): String {
    val h = s.task.houses ?: return stringResource(R.string.houses_none)
    return "${houseName(h.system)} (${h.system})"
}

@Composable
fun HousesCard(s: CommandState, vm: CliViewModel) {
    val h = s.task.houses
    var all by rememberSaveable { mutableStateOf(false) }
    fun set(houses: Houses?) = vm.change { it.copy(task = it.task.withHouses(houses)) }
    // a digit the new system does not know goes away
    fun system(c: Char) = h?.let { set(it.copy(system = c, method = it.method.takeIf { m -> m in Catalog.houseMethods(c) } ?: 0)) }
    Toggle(stringResource(R.string.houses_show), h != null) { on -> set(if (on) Houses() else null) }
    if (h == null) return
    val systems = Catalog.HOUSE_SYSTEMS
    val names = systems.toList().associateWith { houseName(it) }
    val chips = (HouseSystems.FREQUENT.toList() + listOfNotNull(h.system.takeIf { it !in HouseSystems.FREQUENT })).distinct()
    Choice(chips.map { it to "${houseName(it)} ($it)" }, h.system) { c -> system(c) }
    TextButton(onClick = { all = true }) { Text(stringResource(R.string.houses_all)) }
    if (s.task is Task.Positions) Toggle(stringResource(R.string.houses_cusps), h.cusps) { b -> set(h.copy(cusps = b)) }
    Hint(stringResource(if (h.cusps) R.string.houses_cusps_hint else R.string.houses_hsy_hint))
    val methods = Catalog.houseMethods(h.system)
    if (methods.last > 0) {
        val labels = stringArrayResource(R.array.house_methods)
        Label(stringResource(R.string.houses_method))
        Choice(methods.map { it to labels[it] }, h.method) { m -> set(h.copy(method = m)) }
        Hint(stringResource(if (h.method >= 2) R.string.houses_method_rise_hint else R.string.houses_method_hint))
    }
    if (all) {
        ListDialog(
            stringResource(R.string.card_houses), systems.toList(), { "$it  ${names[it]}" },
            { all = false; system(it) }, { all = false },
        )
    }
}

// ---------------------------------------------------------------- Observer

@Composable
fun observerSummary(s: CommandState): String = when (val o = s.observer) {
    Observer.Geocentric -> stringResource(R.string.obs_geo)
    Observer.Topocentric -> stringResource(R.string.obs_topo)
    Observer.Heliocentric -> stringResource(R.string.obs_helio)
    Observer.Barycentric -> stringResource(R.string.obs_bary)
    is Observer.Planetocentric -> stringResource(R.string.obs_planet_of, centerName(o.center, bodyNames()))
}

private fun centerName(n: Int, names: Map<Char, String>) = Catalog.CENTERS.entries.firstOrNull { it.value == n }?.let { names[it.key] } ?: n.toString()

@Composable
fun ObserverCard(s: CommandState, vm: CliViewModel) {
    val names = bodyNames()
    val o = s.observer
    val kinds = buildList {
        add(Observer.Geocentric to stringResource(R.string.obs_geo))
        val place = Catalog.Part.Place in Catalog.parts(s) || s.task is Task.OrbitalElements
        if (place && Catalog.observes(s.task, Observer.Topocentric)) add(Observer.Topocentric to stringResource(R.string.obs_topo))
        add(Observer.Heliocentric to stringResource(R.string.obs_helio))
        add(Observer.Barycentric to stringResource(R.string.obs_bary))
        val center = o as? Observer.Planetocentric ?: Observer.Planetocentric(4)
        if (Catalog.observes(s.task, center)) add(center to stringResource(R.string.obs_planet))
    }
    Choice(kinds, o) { n -> vm.change { it.copy(observer = n, place = if (n == Observer.Topocentric) it.place ?: vm.defaultPlace else it.place) } }
    if (o == Observer.Topocentric) Hint(stringResource(R.string.obs_topo_hint))
    if (o is Observer.Planetocentric) {
        Label(stringResource(R.string.obs_planet))
        Choice(Catalog.CENTERS.map { (c, n) -> n to (names[c] ?: c.toString()) }, o.center) { n -> vm.change { it.copy(observer = Observer.Planetocentric(n)) } }
    }
    if (s.task !is Task.Ayanamsa && (o == Observer.Heliocentric || o == Observer.Barycentric)) Hint(stringResource(R.string.obs_skip_hint))
}

// ---------------------------------------------------------------- Zodiac

@Composable
fun zodiacSummary(s: CommandState): String = when (val z = s.zodiac) {
    Zodiac.Tropical -> stringResource(R.string.zod_tropical)
    is Zodiac.Sidereal -> Ayanamsas.name(z.mode)
    is Zodiac.User -> stringResource(R.string.zod_user)
}

@Composable
fun ZodiacCard(s: CommandState, vm: CliViewModel) {
    val z = s.zodiac
    val kind = when (z) {
        Zodiac.Tropical -> 0
        is Zodiac.Sidereal -> 1
        is Zodiac.User -> 2
    }
    Choice(
        listOf(0 to stringResource(R.string.zod_tropical), 1 to stringResource(R.string.zod_sidereal)),
        kind.takeIf { it < 2 },
    ) { k -> vm.change { it.withZodiac(if (k == 0) Zodiac.Tropical else (it.zodiac as? Zodiac.Sidereal ?: Zodiac.Sidereal(1))) } }
    when (z) {
        is Zodiac.Sidereal -> {
            Label(stringResource(R.string.ay_mode))
            AyanamsaChoice(z.mode) { m -> vm.change { it.withZodiac(z.copy(mode = m)) } }
            Label(stringResource(R.string.zod_plane))
            Choice(
                listOf(Plane.OfDate to stringResource(R.string.plane_date), Plane.EclipticT0 to stringResource(R.string.plane_t0), Plane.SolarSystem to stringResource(R.string.plane_ss)),
                z.plane,
            ) { p -> vm.change { it.withZodiac(z.copy(plane = p)) } }
        }
        is Zodiac.User -> Hint(stringResource(R.string.zod_user_hint))
        Zodiac.Tropical -> Unit
    }
}

// ---------------------------------------------------------------- Precision

private fun correctionName(c: Correction) = when (c) {
    Correction.TruePositions -> R.string.corr_true
    Correction.NoAberration -> R.string.corr_noaberr
    Correction.NoDeflection -> R.string.corr_nodefl
    Correction.NoNutation -> R.string.corr_nonut
    Correction.J2000 -> R.string.corr_j2000
    Correction.Icrs -> R.string.corr_icrs
    Correction.CenterOfBody -> R.string.corr_cob
}

private fun speedName(sp: Speed) = when (sp) {
    Speed.Auto -> R.string.speed_auto
    Speed.Precise -> R.string.speed_precise
    Speed.ThreePoints -> R.string.speed_3
    Speed.None -> R.string.speed_none
}

@Composable
fun precisionSummary(s: CommandState): String {
    val parts = Correction.entries.filter { it in s.corrections }.map { stringResource(correctionName(it)) } +
        listOfNotNull(if (s.speed != Speed.Auto) stringResource(speedName(s.speed)) else null)
    return if (parts.isEmpty()) stringResource(R.string.prec_none) else parts.joinToString(", ")
}

@Composable
fun PrecisionCard(s: CommandState, vm: CliViewModel) {
    val parts = Catalog.parts(s)
    if (Catalog.Part.Corrections in parts) {
        Catalog.corrections(s.task).forEach { c ->
            Toggle(stringResource(correctionName(c)), c in s.corrections) { on ->
                vm.change { it.copy(corrections = if (on) it.corrections + c else it.corrections - c) }
            }
        }
    }
    if (Catalog.Part.Speed in parts) {
        Label(stringResource(R.string.speed_label))
        Choice((Speed.entries - Speed.Precise).map { it to stringResource(speedName(it)) }, s.speed) { sp -> vm.change { it.copy(speed = sp) } }
    }
}

// ---------------------------------------------------------------- Atmosphere and eye

@Composable
fun atmosphereSummary(s: CommandState): String = s.atmosphere?.let {
    "${Writer.num(it.pressure)} hPa, ${Writer.num(it.temperature)} °C, ${Writer.num(it.humidity)} %"
} ?: stringResource(R.string.atm_default)

@Composable
fun AtmosphereCard(s: CommandState, vm: CliViewModel) {
    val a = s.atmosphere
    var dialog by rememberSaveable { mutableStateOf<Int?>(null) }
    fun set(x: Atmosphere?) = vm.change { it.copy(atmosphere = x) }
    Toggle(stringResource(R.string.atm_on), a != null) { on -> set(if (on) Atmosphere() else null) }
    if (a == null) return
    val fields = listOf(
        Triple(R.string.atm_pressure, a.pressure, 1.0),
        Triple(R.string.atm_temp, a.temperature, 1.0),
        Triple(R.string.atm_hum, a.humidity, 5.0),
        Triple(R.string.atm_vis, a.visibility, 1.0),
    )
    fun with(i: Int, v: Double) = when (i) {
        0 -> a.copy(pressure = v)
        1 -> a.copy(temperature = v)
        2 -> a.copy(humidity = v.coerceIn(0.0, 100.0))
        else -> a.copy(visibility = maxOf(0.0, v))
    }
    fields.forEachIndexed { i, (label, v, d) ->
        Stepper(stringResource(label), Writer.num(v), { set(with(i, v - d)) }, { set(with(i, v + d)) }) { dialog = i }
    }
    dialog?.let { i ->
        val (label, v, _) = fields[i]
        ValueDialog(
            stringResource(label), Writer.num(v), null,
            read = { it.trim().replace(',', '.').toDoubleOrNull()?.takeIf { d -> d.isFinite() } },
            onDone = { d -> dialog = null; set(with(i, d)) },
            onDismiss = { dialog = null }, number = true,
        )
    }
}

@Composable
fun eyeSummary(s: CommandState): String = s.eye?.let {
    "${Writer.num(it.age)} · ${Writer.num(it.snellen)}" + if (it.optics) " · " + stringResource(R.string.eye_optics_short) else ""
} ?: stringResource(R.string.eye_default)

@Composable
fun EyeCard(s: CommandState, vm: CliViewModel) {
    val e = s.eye
    fun set(x: Eye?) = vm.change { it.copy(eye = x) }
    Toggle(stringResource(R.string.eye_on), e != null) { on -> set(if (on) Eye(age = 36.0, snellen = 1.0) else null) }
    if (e == null) return
    Stepper(stringResource(R.string.eye_age), Writer.num(e.age), { set(e.copy(age = maxOf(0.0, e.age - 1))) }, { set(e.copy(age = e.age + 1)) })
    Stepper(
        stringResource(R.string.eye_snellen), Writer.num(e.snellen),
        { set(e.copy(snellen = maxOf(0.0, Math.round((e.snellen - 0.1) * 10) / 10.0))) },
        { set(e.copy(snellen = Math.round((e.snellen + 0.1) * 10) / 10.0)) },
    )
    Hint(stringResource(R.string.eye_hint))
    if (e.optics) Hint(stringResource(R.string.eye_optics))
}
