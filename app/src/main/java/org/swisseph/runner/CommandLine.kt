package org.swisseph.runner

/** The ephemeris the app asks for when the command itself names none. */
enum class Engine(val option: String) {
    Swiss("-eswe"), Moshier("-emos"), Jpl("-ejpl");

    companion object {
        fun byName(name: String?): Engine = entries.firstOrNull { it.name == name } ?: Swiss
    }
}

/** A typed line <-> the argument list of `swetest`. */
object CommandLine {
    private const val PROGRAM = "swetest"
    private val ENGINES = setOf("-eswe", "-emos")

    /**
     * Splits at blanks; a pair of quotes keeps blanks inside (`"-xfGalactic Center"`), a quote without
     * its pair is an ordinary character. The first word may be the name of the program.
     */
    fun parse(line: String): List<String> {
        val args = mutableListOf<String>()
        val word = StringBuilder()
        var open = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            val close = if (c == '"' || c == '\'') line.indexOf(c, i + 1) else -1
            when {
                close > 0 -> {
                    word.append(line, i + 1, close)
                    open = true
                    i = close
                }
                c.isWhitespace() -> if (open) {
                    args += word.toString()
                    word.clear()
                    open = false
                }
                else -> {
                    word.append(c)
                    open = true
                }
            }
            i++
        }
        if (open) args += word.toString()
        if (args.isNotEmpty() && args[0].firstOrNull() != '-' && args[0].firstOrNull() != '+') args.removeAt(0)
        return args
    }

    /**
     * The defaults of the app go in FRONT: swetest lets the later option win, so whatever the user typed is
     * stronger, `-testaa95` (it selects JPL by itself) included.
     */
    fun effective(args: List<String>, engine: Engine, epheDir: String): List<String> = buildList {
        if (args.none { it in ENGINES || it.startsWith("-ejpl") }) add(engine.option)
        if (args.none { it.startsWith("-edir") }) add("-edir$epheDir")
        addAll(args)
    }

    /** the line to show: without `-edir`, which only says where the app keeps its files */
    fun display(args: List<String>): String =
        (listOf(PROGRAM) + args.filterNot { it.startsWith("-edir") }).joinToString(" ", transform = ::quote)

    /** a quote of the argument itself is always inside the other kind: left bare, [parse] would pair it with a later one */
    private fun quote(arg: String): String = when {
        arg.isNotEmpty() && arg.none { it.isWhitespace() || it == '"' || it == '\'' } -> arg
        '"' !in arg -> "\"$arg\""
        '\'' !in arg -> "'$arg'"
        // both kinds: piece by piece, "…" up to a double quote and '…' for it
        else -> PIECES.findAll(arg).joinToString("") { if (it.value[0] == '"') "'${it.value}'" else "\"${it.value}\"" }
    }

    private val PIECES = Regex("\"+|[^\"]+")
}
