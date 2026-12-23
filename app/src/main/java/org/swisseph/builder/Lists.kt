package org.swisseph.builder

/** The letters of `-p` as a set of switches. */
object BodyList {
    /** the order of the builder; a list that follows it stays in it */
    val ORDER: String = Catalog.SETS.getValue('a') + "sfvz" + Catalog.SERVICE.joinToString("")

    fun contains(bodies: String, c: Char) = if (c == Catalog.LABELS) c in bodies else c in Catalog.expand(bodies)

    fun toggle(bodies: String, c: Char): String {
        val labels = (Catalog.LABELS in bodies) != (c == Catalog.LABELS)
        var letters = Catalog.expand(bodies).toList().distinct()
        if (c != Catalog.LABELS) {
            letters = when {
                c in letters -> letters - c
                isOrdered(letters) -> (letters + c).sortedBy(ORDER::indexOf)
                else -> letters + c
            }
        }
        return build(letters, labels)
    }

    fun withSet(bodies: String, set: Char): String = "$set${if (Catalog.LABELS in bodies) "e" else ""}"

    private fun build(letters: List<Char>, labels: Boolean): String {
        val text = letters.joinToString("")
        val short = Catalog.SETS.entries.firstOrNull { it.value == text }?.key?.toString() ?: text
        return if (labels) short + Catalog.LABELS else short
    }

    private fun isOrdered(letters: List<Char>) = letters.map(ORDER::indexOf).let { it == it.sorted() }
}

/** The letters of `-f` as a list of columns: `SS` / `ss` (the speeds of all columns) is one of them. */
object ColumnList {
    const val ALL_SPEEDS = "ss"

    fun split(format: String): List<String> = buildList {
        var i = 0
        while (i < format.length) {
            val double = isSpeed(format[i]) && format.getOrNull(i + 1)?.let(::isSpeed) == true
            add(if (double) ALL_SPEEDS else format[i].toString())
            i += if (double) 2 else 1
        }
    }

    fun join(columns: List<String>) = columns.joinToString("")

    /** adds or removes; the kinds of speed replace each other, since `S` beside `s` would be read as one `ss` */
    fun toggle(format: String, column: String): String {
        val now = split(format)
        if (column in now) return join(now - column)
        val speed = now.indexOfFirst { isSpeed(it[0]) }
        if (!isSpeed(column[0]) || speed < 0) return join(now + column)
        return join(now.mapIndexedNotNull { i, c -> if (i == speed) column else c.takeIf { !isSpeed(it[0]) } })
    }

    fun move(format: String, index: Int, by: Int): String {
        val now = split(format).toMutableList()
        val to = index + by
        if (index !in now.indices || to !in now.indices) return format
        now.add(to, now.removeAt(index))
        return join(now).takeIf { split(it).size == now.size } ?: format
    }

    private fun isSpeed(c: Char) = c == 'S' || c == 's'

    /** Mars on 1.1.2000, 12:00 UT, seen from 30.5 E, 50.45 N: what `swetest` 2.10.04 prints in each column */
    val SAMPLES: Map<String, String> = mapOf(
        "y" to "2000", "Y" to "2000.00", "p" to "4", "P" to "Mars           ", "J" to "2451545.00",
        "T" to "01.01.2000 12:00:00 UT", "t" to "000101",
        "L" to " 327°57'47.8891", "l" to " 327.9633025", "Z" to "27 aq 57'47.8891",
        "S" to "   0°46'32.4262", "s" to "  0.7756740",
        "B" to "  -1° 4' 4.0273", "b" to " -1.0677854", "R" to "   1.849687840", "r" to "   1.849687840",
        "W" to "   0.000029248", "w" to " 276709362.360609114", "q" to "  359",
        "A" to "  22h 2' 4.0347", "a" to " 330.5168111", "m" to " 19.5597387", "z" to " 65.8987397",
        "D" to " -13°10'56.9364", "d" to "-13.1824823",
        "I" to " 339° 4'40.4604", "i" to " 339.0779057", "H" to "  24° 6' 0.1817", "h" to " 24.1000505",
        "K" to "  24° 8' 8.4148", "k" to " 24.1356708",
        "G" to " 293°56'35.7582", "g" to " 293.9432662", "j" to " 10.7981089",
        "X" to "   1.567723843   -0.981019324   -0.034469472", "x" to "   1.567723843   -0.886368349   -0.421827224",
        "U" to "   0.847561307   -0.530370208   -0.018635292", "u" to "   0.847561307   -0.479198884   -0.228053196",
        "n" to "  7.6738665  248.8810670", "N" to "  7.6769806  248.8829808",
        "f" to " 313.2889439  192.2360003  264.4331940", "F" to " 313.3140872  192.2774547  264.4456367",
        "+" to "  31°27'47.4237", "-" to "     0.926487912", "*" to "  47°36'12.5137", "/" to "   0° 0' 5.0532", "=" to "   1.036m",
        "v" to "30.4", "V" to "30.4 69%",
    )

    /** one row as an example; null when it cannot be put together from single columns (`ss`, `Q`) */
    fun sample(format: String, separator: String?): String? =
        split(format).map { SAMPLES[it] ?: return null }.joinToString(separator ?: " ")
}

/** one line of `sefstars.txt`; [magnitude] is null for what is not a star (the galactic centre…) */
data class Star(val name: String, val designation: String, val magnitude: Double?, /** for `-xf` */ val argument: String)

object Stars {
    /**
     * The brightest first. `swetest` takes the first record whose name begins with the text, so a name that would
     * find another star is replaced by its designation (`,alTau`), which is compared whole.
     */
    fun parse(text: String): List<Star> {
        val records = text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split(',') }.filter { it.size >= 14 }.map { r -> Triple(r[0].trim(), r[1].trim(), r[13].trim().toDoubleOrNull()) }.toList()
        val keys = records.map { key(it.first) }
        return records.filter { it.first.isNotEmpty() }.map { (name, designation, magnitude) ->
            val wanted = key(name)
            val found = records[keys.indexOfFirst { it.startsWith(wanted) }].second
            val plain = found == designation && name.first() !in '0'..'9' && name.none { it in ",%?\"'" }
            Star(name, designation, magnitude?.takeIf { it < 90 }, if (plain) name else ",$designation")
        }.distinctBy { it.name to it.designation }.sortedBy { it.magnitude ?: 99.0 }
    }

    private fun key(name: String) = name.filterNot { it == ' ' }.lowercase()
}

/** what stands behind a number of `-xs`, `-xv`, `-xz` */
data class Numbered(val number: Int, val name: String)

object NumberedBodies {
    val ASTEROIDS = listOf(
        Numbered(433, "Eros"), Numbered(136199, "Eris"), Numbered(136472, "Makemake"), Numbered(136108, "Haumea"),
        Numbered(90377, "Sedna"), Numbered(50000, "Quaoar"), Numbered(90482, "Orcus"), Numbered(20000, "Varuna"),
        Numbered(28978, "Ixion"), Numbered(10, "Hygiea"), Numbered(16, "Psyche"), Numbered(1181, "Lilith"),
        Numbered(1221, "Amor"), Numbered(1566, "Icarus"), Numbered(1862, "Apollo"), Numbered(944, "Hidalgo"),
        Numbered(7066, "Nessus"), Numbered(10199, "Chariklo"),
    )

    val MOONS = listOf(
        Numbered(9401, "Phobos"), Numbered(9402, "Deimos"), Numbered(9501, "Io"), Numbered(9502, "Europa"),
        Numbered(9503, "Ganymede"), Numbered(9504, "Callisto"), Numbered(9599, "Jupiter, centre of body"),
        Numbered(9601, "Mimas"), Numbered(9602, "Enceladus"), Numbered(9603, "Tethys"), Numbered(9604, "Dione"),
        Numbered(9605, "Rhea"), Numbered(9606, "Titan"), Numbered(9607, "Hyperion"), Numbered(9608, "Iapetus"),
        Numbered(9699, "Saturn, centre of body"), Numbered(9701, "Ariel"), Numbered(9702, "Umbriel"),
        Numbered(9703, "Titania"), Numbered(9704, "Oberon"), Numbered(9705, "Miranda"),
        Numbered(9799, "Uranus, centre of body"), Numbered(9801, "Triton"), Numbered(9802, "Nereid"),
        Numbered(9899, "Neptune, centre of body"), Numbered(9901, "Charon"), Numbered(9999, "Pluto, centre of body"),
    )

    /** `seorbel.txt`: the number is the place in the list; the test records at the end have no right one */
    fun fictitious(text: String): List<Numbered> = text.lineSequence().map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        .mapIndexedNotNull { i, line ->
            val name = line.substringBefore('#').split(',').drop(8).joinToString(",").trim().removeSuffix(", geo")
            Numbered(i + 1, name).takeIf { name.isNotEmpty() && line.substringAfterLast('#', "").trim() == "${i + 1}" }
        }
}

/** Degrees as people write them: `50.45`, `50,45`, `-0.1`, `50 27`, `50°27'36" N`, `30E31`. */
object Degrees {
    private val TEXT = Regex("""([+-]?)\s*(\d+(?:[.,]\d+)?)(?:[\s°d:]+(\d+(?:[.,]\d+)?))?(?:[\s'′m:]+(\d+(?:[.,]\d+)?))?[\s°'"′″]*([NSEWnsew]?)""")
    private val SIDE = Regex("""(\d+)\s*([NSEWnsew])\s*(\d+(?:[.,]\d+)?)(?:[\s'′:]+(\d+(?:[.,]\d+)?))?['"′″]*""")

    /** null = not understood or beyond [limit]; N, E are positive. [letters] = the sides that fit, `"NS"` or `"EW"` */
    fun parse(text: String, limit: Double, letters: String): Double? {
        val t = text.trim()
        val (sign, parts, side) = SIDE.matchEntire(t)?.destructured?.let { (d, s, m, sec) -> Triple("", listOf(d, m, sec), s) }
            ?: TEXT.matchEntire(t)?.destructured?.let { (g, d, m, sec, s) -> Triple(g, listOf(d, m, sec), s) }
            ?: return null
        if (side.isNotEmpty() && (side.uppercase() !in letters || sign.isNotEmpty())) return null
        val (d, m, s) = parts.map { it.replace(',', '.').ifEmpty { "0" }.toDouble() }
        if (m >= 60 || s >= 60) return null
        val value = round(d + m / 60 + s / 3600, 6)
        if (value > limit) return null
        return if (sign == "-" || side.uppercase() in setOf("S", "W")) -value else value
    }

    fun round(value: Double, digits: Int): Double =
        java.math.BigDecimal(value).setScale(digits, java.math.RoundingMode.HALF_UP).toDouble()
}

/** `-sidN`: the names of `swe_get_ayanamsa_name()` (jni/sweph.c), proper names, not translated */
object Ayanamsas {
    val NAMES = listOf(
        "Fagan/Bradley", "Lahiri", "De Luce", "Raman", "Usha/Shashi", "Krishnamurti", "Djwhal Khul", "Yukteshwar",
        "J.N. Bhasin", "Babylonian/Kugler 1", "Babylonian/Kugler 2", "Babylonian/Kugler 3", "Babylonian/Huber",
        "Babylonian/Eta Piscium", "Babylonian/Aldebaran = 15 Tau", "Hipparchos", "Sassanian", "Galact. Center = 0 Sag",
        "J2000", "J1900", "B1950", "Suryasiddhanta", "Suryasiddhanta, mean Sun", "Aryabhata", "Aryabhata, mean Sun",
        "SS Revati", "SS Citra", "True Citra", "True Revati", "True Pushya (PVRN Rao)", "Galactic Center (Gil Brand)",
        "Galactic Equator (IAU1958)", "Galactic Equator", "Galactic Equator mid-Mula", "Skydram (Mardyks)",
        "True Mula (Chandra Hari)", "Dhruva/Gal.Center/Mula (Wilhelm)", "Aryabhata 522", "Babylonian/Britton",
        "\"Vedic\"/Sheoran", "Cochrane (Gal.Center = 0 Cap)", "Galactic Equator (Fiorenza)", "Vettius Valens",
        "Lahiri 1940", "Lahiri VP285", "Krishnamurti-Senthilathiban", "Lahiri ICRC",
    )

    /** shown as chips; the rest is in the list */
    val FREQUENT = listOf(1, 0, 27, 5, 3, 7)

    fun name(mode: Int): String = NAMES.getOrNull(mode) ?: mode.toString()
}

/** `-house…,X`: the names of `swe_house_name()` (jni/swehouse.c), not translated */
object HouseSystems {
    val NAMES = linkedMapOf(
        'P' to "Placidus", 'K' to "Koch", 'W' to "equal/ whole sign", 'E' to "equal", 'O' to "Porphyry",
        'R' to "Regiomontanus", 'C' to "Campanus", 'A' to "equal", 'B' to "Alcabitius", 'D' to "equal (MC)",
        'F' to "Carter poli-equ.", 'G' to "Gauquelin sectors", 'H' to "horizon/azimut", 'I' to "Sunshine",
        'i' to "Sunshine/alt.", 'L' to "Pullen SD", 'M' to "Morinus", 'N' to "equal/1=Aries", 'Q' to "Pullen SR",
        'S' to "Sripati", 'T' to "Polich/Page", 'U' to "Krusinski-Pisa-Goelzer", 'V' to "equal/Vehlow",
        'X' to "axial rotation system/Meridian houses", 'Y' to "APC houses",
    )

    /** shown as chips (ARCHITECTURE.md, 6.2) */
    const val FREQUENT = "PKWEOR"

    fun name(system: Char): String = NAMES[system] ?: system.toString()
}
