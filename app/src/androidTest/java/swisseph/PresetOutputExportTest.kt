package swisseph

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import org.swisseph.data.regionOf
import org.swisseph.ui.PresetSet
import org.swisseph.ui.Today
import org.swisseph.ui.makePresets
import swisseph.R
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class PresetOutputExportTest {

    @Test
    fun exportAllPresetOutputs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val epheFolder = TestEphe.folder()
        val epheArg = "-edir" + epheFolder.absolutePath

        val kyiv = regionOf("uk", "UA")
        val today = Today(ZonedDateTime.of(2026, 12, 21, 10, 15, 30, 0, ZoneOffset.UTC), kyiv)
        val presets = makePresets(today)

        val baseDir = File(context.getExternalFilesDir(null), "swetest_android")
        baseDir.mkdirs()

        val tropicalDir = File(baseDir, "tropical").apply { mkdirs() }
        val siderealDir = File(baseDir, "sidereal").apply { mkdirs() }
        val transitsDir = File(baseDir, "transits").apply { mkdirs() }
        val checksDir = File(baseDir, "checks").apply { mkdirs() }

        var tropicalIdx = 0
        var siderealIdx = 0
        var transitsIdx = 0
        var checksIdx = 0

        val resourceNames = mapOf(
            R.string.preset_chart_now to "chart_now",
            R.string.preset_ascendants_today to "ascendants_today",
            R.string.preset_moon_signs_month to "moon_signs_month",
            R.string.preset_moon_nakshatras_month to "moon_nakshatras_month",
            R.string.preset_tithis_month to "tithis_month",
            R.string.preset_karanas_month to "karanas_month",
            R.string.preset_yogas_month to "yogas_month",
            R.string.preset_moon_phases_year to "moon_phases_year",
            R.string.preset_sun_signs_year to "sun_signs_year",
            R.string.preset_planet_signs_3y to "planet_signs_3y",
            R.string.preset_retrograde_3y to "retrograde_3y",
            R.string.preset_graha_nakshatras_2y to "graha_nakshatras_2y",
            R.string.preset_padas_2y to "padas_2y",
            R.string.preset_sun_rise_month to "sun_rise_month",
            R.string.preset_moon_rise_month to "moon_rise_month",
            R.string.preset_noon_month to "noon_month",
            R.string.preset_solar_eclipses_3y to "solar_eclipses_3y",
            R.string.preset_lunar_eclipses_3y to "lunar_eclipses_3y",
            R.string.preset_solar_eclipses_here to "solar_eclipses_here",

            R.string.preset_chart_now_sidereal to "chart_now_sidereal",
            R.string.preset_lagnas_today to "lagnas_today",
            R.string.preset_moon_signs_month_sidereal to "moon_signs_month_sidereal",
            R.string.preset_moon_nakshatras_month_sidereal to "moon_nakshatras_month_sidereal",
            R.string.preset_tithis_month_sidereal to "tithis_month_sidereal",
            R.string.preset_karanas_month_sidereal to "karanas_month_sidereal",
            R.string.preset_yogas_month_sidereal to "yogas_month_sidereal",
            R.string.preset_moon_phases_year_sidereal to "moon_phases_year_sidereal",
            R.string.preset_sankranti_year_sidereal to "sankranti_year_sidereal",
            R.string.preset_graha_signs_3y_sidereal to "graha_signs_3y",
            R.string.preset_retrograde_3y_sidereal to "retrograde_3y_sidereal",
            R.string.preset_graha_nakshatras_2y_sidereal to "graha_nakshatras_2y_sidereal",
            R.string.preset_padas_2y_sidereal to "padas_2y_sidereal",
            R.string.preset_sun_rise_month_sidereal to "sun_rise_month_sidereal",
            R.string.preset_moon_rise_month_sidereal to "moon_rise_month_sidereal",
            R.string.preset_noon_month_sidereal to "noon_month_sidereal",
            R.string.preset_solar_eclipses_3y_sidereal to "solar_eclipses_3y_sidereal",
            R.string.preset_lunar_eclipses_3y_sidereal to "lunar_eclipses_3y_sidereal",
            R.string.preset_solar_eclipses_here_sidereal to "solar_eclipses_here_sidereal",

            R.string.preset_jupiter_saturn to "jupiter_saturn",
            R.string.preset_saturn_nodes to "saturn_nodes",
            R.string.preset_jupiter_nodes to "jupiter_nodes",
            R.string.preset_same_sign to "same_sign",
            R.string.preset_sun_transits_3y to "sun_transits_3y",
            R.string.preset_saturn_drishti_3y to "saturn_drishti_3y",
            R.string.preset_combustion to "combustion",
            R.string.preset_war_3y to "war_3y",
            R.string.preset_exchange to "exchange",
            R.string.preset_stellium to "stellium",
            R.string.preset_obliquity_today to "obliquity_today",

            R.string.preset_jupiter_saturn_sidereal to "jupiter_saturn_sidereal",
            R.string.preset_saturn_nodes_sidereal to "saturn_nodes_sidereal",
            R.string.preset_jupiter_nodes_sidereal to "jupiter_nodes_sidereal",
            R.string.preset_same_sign_sidereal to "same_sign_sidereal",
            R.string.preset_sun_transits_3y_sidereal to "sun_transits_3y_sidereal",
            R.string.preset_saturn_drishti_3y_sidereal to "saturn_drishti_3y_sidereal",
            R.string.preset_combustion_sidereal to "combustion_sidereal",
            R.string.preset_war_3y_sidereal to "war_3y_sidereal",
            R.string.preset_exchange_sidereal to "exchange_sidereal",
            R.string.preset_stellium_sidereal to "stellium_sidereal",
            R.string.preset_ayanamsa_today to "ayanamsa_today",
            R.string.preset_check_jupiter to "jupiter",
            R.string.preset_check_sirius to "sirius",
            R.string.preset_check_ceres to "ceres",
            R.string.preset_check_conjunction to "conjunction",
            R.string.preset_check_full_moon to "full_moon",
            R.string.preset_check_perigee to "perigee",
            R.string.preset_check_sunrise to "sunrise",
            R.string.preset_check_eclipse to "eclipse",
            R.string.preset_check_houses to "houses",
            R.string.preset_check_utc to "utc",
            R.string.preset_check_spica to "spica",
            R.string.preset_check_lahiri_iae to "lahiri_iae",
            R.string.preset_check_lahiri_1954 to "lahiri_1954",
            R.string.preset_check_true_chitra to "true_chitra",
            R.string.preset_check_ingress to "ingress",
            R.string.preset_check_mars to "mars"
        )

        for (m in presets) {
            val name = resourceNames[m.preset.title] ?: "preset_${m.preset.title}"
            val (targetDir, idx) = when (m.preset.set) {
                PresetSet.Tropical -> tropicalDir to ++tropicalIdx
                PresetSet.Sidereal -> siderealDir to ++siderealIdx
                PresetSet.Transits -> transitsDir to ++transitsIdx
                PresetSet.Checks -> checksDir to ++checksIdx
            }

            val fileName = "%02d_%s.txt".format(idx, name)
            val outFile = File(targetDir, fileName)

            val cmdLine = m.line.removePrefix("swetest ").trim()
            val args = (cmdLine.split(" ") + epheArg).toTypedArray()

            val resBytes = SwissephTest.run(args)
            val text = String(resBytes, 1, resBytes.size - 1, StandardCharsets.UTF_8)

            outFile.writeText(text)
        }
    }
}
