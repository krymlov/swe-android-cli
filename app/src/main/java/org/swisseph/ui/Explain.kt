package org.swisseph.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import org.swisseph.builder.HouseSystems
import org.swisseph.builder.Numbered
import org.swisseph.builder.NumberedBodies
import org.swisseph.data.RegionPlace
import org.swisseph.runner.CommandLine
import swisseph.R

/**
 * 22.12.2026 (the author): the page of the output says in words what the command of a built-in preset does, and what each of
 * its "only the changes" finds — as long as the line is what the preset makes; a line edited by hand is not explained.
 */
internal object Explain {
    /** the letters of `-p` in the built-in presets, as swetest names the bodies */
    private val BODIES = mapOf(
        '0' to "Sun", '1' to "Moon", '2' to "Mercury", '3' to "Venus", '4' to "Mars", '5' to "Jupiter", '6' to "Saturn",
        '7' to "Uranus", '8' to "Neptune", '9' to "Pluto", 't' to "true Node",
    )

    /** the preset that makes [line], by its [name] first: the tithis of both zodiacs are one line */
    fun presetOf(line: String, place: RegionPlace, name: (Preset) -> Boolean): Preset? =
        PRESETS.filter { it.makes(line, place) }.let { same -> same.firstOrNull(name) ?: same.firstOrNull() }

    fun bodies(line: String): List<String> = option(line, "-p").mapNotNull { BODIES[it] }

    /** the body of `-dX` */
    fun other(line: String): String? = option(line, "-d").singleOrNull()?.let { BODIES[it] }

    /** the number of `-sN`, in days as the presets that name it have */
    fun step(line: String): String = CommandLine.parse(line).firstOrNull { STEP.matches(it) }?.drop(2).orEmpty()

    /** whether [line] prints longitudes: only then the zodiac matters, not in a difference, a speed or an event */
    fun zodiacal(line: String): Boolean =
        option(line, "-d").isEmpty() && option(line, "-p").none { it in "ob" } && option(line, "-f").any { it in "ZlL" }

    private val STEP = Regex("""-s\d+""")

    private fun option(line: String, key: String): String =
        CommandLine.parse(line).firstOrNull { it.startsWith(key) && !(key == "-d" && it.startsWith("-dms")) }?.removePrefix(key).orEmpty()
}

/** what the command of [preset] does, and what [change] finds in its table */
@Composable
internal fun explanation(preset: Preset, line: String, change: Change?, names: ChangeNames, sidereal: Boolean): String {
    val about = stringResource(
        preset.about,
        Explain.bodies(line).joinToString(", ") { names.body(it) },
        names.body(Explain.other(line) ?: "Ascendant"),
        Explain.step(line),
    )
    // the sentence names True Chitra; a check has an ayanamsa of its own and names it itself
    val zodiac = if (preset.source == null && Explain.zodiacal(line)) " " + stringResource(if ("-sid" in line) R.string.about_zodiac_sidereal else R.string.about_zodiac_tropical) else ""
    val events = change?.let { "\n" + stringResource(changeAbout(it, sidereal), names.rahu, names.ketu) }.orEmpty()
    val source = preset.source?.let { "\n" + stringResource(R.string.about_source, it.author, it.message.toString()) }.orEmpty()
    return about + zodiac + events + source
}

/** the chip of [c]: western words for the tropical zodiac, those of Jyotisha for the sidereal one */
@StringRes
internal fun changeName(c: Change, sidereal: Boolean): Int = when (c) {
    Change.Sign -> if (sidereal) R.string.change_sign_sidereal else R.string.change_sign
    Change.Nakshatra -> R.string.change_nakshatra
    Change.Pada -> R.string.change_pada
    Change.Motion -> R.string.change_motion
    Change.Tithi -> R.string.change_tithi
    Change.Karana -> R.string.change_karana
    Change.Yoga -> R.string.change_yoga
    Change.Phase -> R.string.change_phase
    Change.Lagna -> if (sidereal) R.string.name_ascendant_sidereal else R.string.name_ascendant
    Change.Conjunction -> R.string.change_conjunction
    Change.Drishti -> if (sidereal) R.string.change_drishti_sidereal else R.string.change_drishti
    Change.Combustion -> if (sidereal) R.string.change_combustion_sidereal else R.string.change_combustion
    Change.War -> if (sidereal) R.string.change_war_sidereal else R.string.change_war
    Change.SameSign -> if (sidereal) R.string.change_same_sign_sidereal else R.string.change_same_sign
    Change.SameNakshatra -> R.string.change_same_nakshatra
    Change.Exchange -> if (sidereal) R.string.change_exchange_sidereal else R.string.change_exchange
    Change.Stellium -> R.string.change_stellium
    Change.SadeSati -> R.string.change_sade_sati
    Change.Return -> R.string.change_return
}

/** what the events of [c] are; `%1$s` and `%2$s` — the names of the nodes */
@StringRes
internal fun changeAbout(c: Change, sidereal: Boolean): Int = when (c) {
    Change.Sign -> if (sidereal) R.string.events_sign_sidereal else R.string.events_sign
    Change.Nakshatra -> R.string.events_nakshatra
    Change.Pada -> R.string.events_pada
    Change.Motion -> R.string.events_motion
    Change.Tithi -> R.string.events_tithi
    Change.Karana -> R.string.events_karana
    Change.Yoga -> R.string.events_yoga
    Change.Phase -> R.string.events_phase
    Change.Lagna -> if (sidereal) R.string.events_lagna_sidereal else R.string.events_lagna
    Change.Conjunction -> R.string.events_conjunction
    Change.Drishti -> if (sidereal) R.string.events_drishti_sidereal else R.string.events_drishti
    Change.Combustion -> if (sidereal) R.string.events_combustion_sidereal else R.string.events_combustion
    Change.War -> R.string.events_war
    Change.SameSign -> if (sidereal) R.string.events_same_sign_sidereal else R.string.events_same_sign
    Change.SameNakshatra -> R.string.events_same_nakshatra
    Change.Exchange -> if (sidereal) R.string.events_exchange_sidereal else R.string.events_exchange
    Change.Stellium -> if (sidereal) R.string.events_stellium_sidereal else R.string.events_stellium
    Change.SadeSati -> R.string.events_sade_sati
    Change.Return -> R.string.events_return
}

/** a house system: proper names as swetest writes them, the words in the language of the screen */
@Composable
internal fun houseName(system: Char): String = when (system) {
    'W' -> stringResource(R.string.house_whole)
    'E', 'A' -> stringResource(R.string.house_equal)
    'D' -> stringResource(R.string.house_equal_mc)
    'N' -> stringResource(R.string.house_equal_aries)
    'V' -> stringResource(R.string.house_equal_vehlow)
    'G' -> stringResource(R.string.house_gauquelin)
    'H' -> stringResource(R.string.house_horizon)
    'X' -> stringResource(R.string.house_meridian)
    'Y' -> stringResource(R.string.house_apc)
    else -> HouseSystems.name(system)
}

/** the names of `-xs` and `-xv` by number; the 95…99 of a planet is the centre of its body */
@Composable
internal fun numberedNames(): Map<Int, String> {
    val names = stringArrayResource(R.array.numbered_names)
    val bodies = stringArrayResource(R.array.body_names)
    val centre = stringResource(R.string.moon_centre)
    return (NumberedBodies.ASTEROIDS + NumberedBodies.MOONS.filterNot { it.isCentre }).mapIndexed { i, n -> n.number to names[i] }.toMap() +
        NumberedBodies.MOONS.filter { it.isCentre }.associate { it.number to centre.format(bodies[it.number / 100 % 10]) }
}

/** 9599 is Jupiter itself, 9999 Pluto */
private val Numbered.isCentre: Boolean get() = number / 100 in 95..99 && number % 100 == 99

/** a body of `seorbel.txt`: the first 19 are those of the builder's own letters, except for Proserpina */
internal fun fictitious(body: Numbered, names: Map<Char, String>): String =
    "JKLMNOPQRSTUVWXYZ w".getOrNull(body.number - 1)?.let { names[it] } ?: body.name
