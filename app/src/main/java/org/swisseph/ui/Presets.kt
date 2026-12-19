package org.swisseph.ui

import androidx.annotation.StringRes
import swisseph.R

/** @param needs files that are not in the app; without them swetest reports an error or falls back */
class Preset(@param:StringRes val title: Int, val line: String, val needs: String? = null)

/** the examples of the former versions; stage 4 adds presets with the date and the place of today */
val PRESETS = listOf(
    Preset(R.string.preset_bodies_1900, "swetest -b1.1.1900"),
    Preset(R.string.preset_mercury_15, "swetest -p2 -b1.12.1900 -n15 -s2"),
    Preset(R.string.preset_mercury_csv, "swetest -p2 -b1.12.1900 -n15 -s2 -fTZ -roundsec -g, -head"),
    Preset(R.string.preset_aldebaran, "swetest -pf -xfAldebaran -b1.1.2000"),
    Preset(R.string.preset_moon_sun, "swetest -p1 -d0 -b1.12.1900 -n10 -fPTl -head"),
    Preset(R.string.preset_houses_koch, "swetest -b5.1.2002 -p -house12.05,49.50,K -ut12:30"),
    Preset(R.string.preset_saturn_chiron, "swetest -p6 -DD -b1.12.1900 -n100 -s5 -fPTZ -head -roundmin"),
    Preset(R.string.preset_table_2016, "swetest -b1.1.2016 -g -fTlbR -p0123456789Dmte -hor -n366 -roundsec"),
    Preset(R.string.preset_sid27, "swetest -b15.08.1947 -ut10:30 -fPl -sid27 -house81.83,25.95,P"),
    Preset(R.string.preset_sid1, "swetest -b15.08.1947 -ut10:30 -fPl -sid1 -house81.83,25.95,P"),
    Preset(R.string.preset_ayanamsa_nonut, "swetest -b29.2.2024 -sid1 -pb -nonut -fPTL"),
    Preset(R.string.preset_ayanamsa, "swetest -b29.2.2024 -sid1 -pb -fPTL"),
    Preset(R.string.preset_eros, "swetest -ps -xs433 -b1.12.1900", needs = "se00433s.se1"),
    Preset(R.string.preset_jpl_17000, "swetest -b1.1.17000 -n1 -s1 -fPlbRFN -p1C234 -ejpl -ut00:00:00 -g -hel -true", needs = "JPL"),
    Preset(R.string.preset_testaa95, "swetest -testaa95", needs = "de200.eph"),
    Preset(R.string.preset_testaa96, "swetest -testaa96", needs = "de200.eph"),
    Preset(R.string.preset_testaa97, "swetest -testaa97", needs = "de200.eph"),
)
