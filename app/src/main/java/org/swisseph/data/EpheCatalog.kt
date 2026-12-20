package org.swisseph.data

import org.swisseph.builder.Rules

/**
 * A file that can be downloaded.
 *
 * @param path where it belongs in the folder of ephemeris files
 * @param size -1 = only the server knows it (asteroids)
 * @param sha1 of the git blob (`blob <size>\0` + the file); null = no published sum, the header is checked instead
 */
data class CatalogFile(val path: String, val size: Long, val sha1: String?, val url: String) {
    val name get() = path.substringAfterLast('/')
    val host get() = url.substringAfter("//").substringBefore('/')
}

/** six centuries of Swiss Ephemeris: planets, the Moon and, from -8400 to 8999, the main asteroids */
class EpheBlock(val start: Int, val files: List<CatalogFile>) {
    val end get() = start + 599
}

/**
 * What the app offers to download (ARCHITECTURE, 9). There are no other addresses: a file that is not here
 * can only be imported.
 */
object EpheCatalog {
    /** the folder of the authors of Swiss Ephemeris, and the address that gives its files */
    private const val OFFICIAL = "github.com/aloistr/swisseph/tree/$EPHE_REF/ephe"
    private const val GITHUB = "https://raw.githubusercontent.com/aloistr/swisseph/$EPHE_REF/ephe/"
    private const val ASTEROIDS = "https://ephe.scryr.io/ephe/"
    private val BLOCK = Regex("""se(?:pl|mo|as)([_m])(\d+)\.se1""")
    private val ASTEROID = Regex("""se?(\d{5,6})s?\.se1""")
    private const val MAX_ASTEROID = 999_999

    val files: List<CatalogFile> = EPHE_FILES.trim().lines().map {
        val (size, sha1, path) = it.split(' ')
        CatalogFile(path, size.toLong(), sha1, GITHUB + path)
    }

    /** JPL publishes it under another name; years 1550..2650 */
    val de440 = CatalogFile(
        "de440.eph", 102_272_352, "e5eb6c02805437e085a14bdf7e7d9bd669ab0734",
        "https://ssd.jpl.nasa.gov/ftp/eph/planets/Linux/de440/linux_p1550p2650.440",
    )

    val blocks: List<EpheBlock> = files.mapNotNull { f -> startYear(f.name)?.let { it to f } }
        .groupBy({ it.first }, { it.second }).map { EpheBlock(it.key, it.value) }.sortedBy { it.start }

    val moons: List<CatalogFile> = files.filter { it.path.startsWith("sat/") }

    /** names of all numbered asteroids */
    val names: CatalogFile = files.first { it.name == "seasnam.txt" }

    /** where a file comes from, for the user */
    fun source(file: CatalogFile) = if (file.url.startsWith(GITHUB)) OFFICIAL else file.host

    private val byName = (files + de440).associateBy { it.name }

    /** the first year (astronomical) of `sepl_12.se1`, `semom06.se1`; null for another file */
    fun startYear(name: String): Int? = BLOCK.matchEntire(name)?.destructured?.let { (sign, century) ->
        century.toInt() * if (sign == "m") -100 else 100
    }

    /** @param short 1500..2099; the long file covers -3000..3000 */
    fun asteroid(number: Int, short: Boolean = true): CatalogFile? {
        if (number !in 1..MAX_ASTEROID) return null
        val path = "ast${number / 1000}/" + Rules.asteroidFile(number, short)
        return CatalogFile(path, -1, null, ASTEROIDS + path)
    }

    /** by the name of the file, as the rules of the builder and a stored download know it */
    fun find(name: String): CatalogFile? = byName[name] ?: ASTEROID.matchEntire(name)?.let {
        asteroid(it.groupValues[1].toInt(), name.endsWith("s.se1"))?.takeIf { f -> f.name == name }
    }
}
