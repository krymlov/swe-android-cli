package org.swisseph.ui

import androidx.annotation.StringRes
import swisseph.R

/** @param needs files that are not in the app; without them swetest reports an error or falls back */
class Preset(@param:StringRes val title: Int, val line: String, val needs: String? = null)

/** the examples of the former versions, then one or more for each task (stage 5) */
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
    Preset(R.string.preset_jh_panchanga, "swetest -bj2461369.5 -ut -p01 -fPlR -n1177 -s60m -sid27 -true -g, -head"),
    Preset(R.string.preset_jh_grahas, "swetest -b20.12.2026 -ut10:00:00 -p0142536t -fPls -house30.52,50.45,P -sid27 -true -g, -head"),
    Preset(R.string.preset_ayanamsa_nonut, "swetest -b29.2.2024 -sid1 -pb -nonut -fPTL"),
    Preset(R.string.preset_ayanamsa, "swetest -b29.2.2024 -sid1 -pb -fPTL"),
    Preset(R.string.preset_solecl, "swetest -b1.1.2027 -solecl -n3"),
    Preset(R.string.preset_solecl_local, "swetest -b1.1.2027 -solecl -local -n2 -geopos30.52,50.45,180"),
    Preset(R.string.preset_lunecl, "swetest -b1.1.2027 -lunecl -n3"),
    Preset(R.string.preset_occult, "swetest -b1.1.2027 -occult -p3 -n2"),
    Preset(R.string.preset_rise, "swetest -b1.1.2027 -rise -p0 -n7 -geopos30.52,50.45,180"),
    Preset(R.string.preset_rise_hindu, "swetest -b1.1.2027 -rise -p0 -hindu -n7 -geopos77.21,28.61,216"),
    Preset(R.string.preset_metr, "swetest -b1.1.2027 -metr -p0 -n3 -geopos30.52,50.45,180"),
    Preset(R.string.preset_hev, "swetest -b1.1.2027 -hev1 -p3 -geopos30.52,50.45,180"),
    Preset(R.string.preset_orbel, "swetest -b1.1.2027 -p23456789 -orbel"),
    Preset(R.string.preset_ay_year, "swetest -b1.1.2027 -n12 -s1mo -ay1"),
    Preset(R.string.preset_houses_w, "swetest -b1.1.2027 -ut12 -p -house30.52,50.45,W"),
    Preset(R.string.preset_helio, "swetest -b1.1.2027 -p23456789 -fPLBR -hel"),
    Preset(R.string.preset_eros, "swetest -ps -xs433 -b1.12.1900", needs = "se00433s.se1"),
    Preset(R.string.preset_jpl_17000, "swetest -b1.1.17000 -n1 -s1 -fPlbRFN -p1C234 -ejpl -ut00:00:00 -g -hel -true", needs = "JPL"),
    Preset(R.string.preset_testaa95, "swetest -testaa95", needs = "de200.eph"),
    Preset(R.string.preset_testaa96, "swetest -testaa96", needs = "de200.eph"),
    Preset(R.string.preset_testaa97, "swetest -testaa97", needs = "de200.eph"),
)
