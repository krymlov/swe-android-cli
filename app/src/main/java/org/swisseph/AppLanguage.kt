package org.swisseph

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * 26.12.2026 (author): the language of the app, chosen in its menu. From Android 13 on the system keeps it, the same as its own
 * page "App languages"; before that the app does, and gives it to the activity and to itself.
 */
object AppLanguage {
    /** those of res/values-* and res/xml/locales_config.xml */
    val TAGS = listOf("uk", "en", "de", "fr", "it")

    private const val FILE = "language"
    private const val TAG = "tag"

    private val bySystem = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** one of [TAGS], null = that of the phone */
    fun chosen(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) manager(context).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language
        else kept(context)

    fun nameOf(tag: String): String = Locale.forLanguageTag(tag).let { l -> l.getDisplayLanguage(l).replaceFirstChar { it.titlecase(l) } }

    /** the activity is made anew in it */
    fun choose(activity: Activity, tag: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val all = manager(activity).systemLocales
            manager(activity).applicationLocales = tag?.let { LocaleList(withCountry(it, all)) } ?: LocaleList.getEmptyLocaleList()
            return
        }
        // written at once: the new activity reads it
        preferences(activity).edit(commit = true) { if (tag == null) remove(TAG) else putString(TAG, tag) }
        if (tag == null) LocaleList.setDefault(ofPhone())
        (activity.application as CliApplication).languageChanged()
        activity.recreate()
    }

    /** what the app adds to its configuration; null when there is nothing to add */
    internal fun override(context: Context): Configuration? {
        if (bySystem) return null
        val locale = withCountry(kept(context) ?: return null, ofPhone())
        // the dates of Android are written in the default one
        Locale.setDefault(locale)
        return Configuration().apply { setLocales(LocaleList(locale)) }
    }

    /** the language and the country of the phone, whatever is chosen here */
    fun ofDevice(context: Context): Locale = when {
        chosen(context) == null -> Locale.getDefault()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> manager(context).systemLocales[0]
        else -> ofPhone()[0]
    }

    /** "en" of a phone in British English stays British: its dates are not the American ones */
    internal fun withCountry(tag: String, phone: LocaleList): Locale =
        (0 until phone.size()).map { phone[it] }.firstOrNull { it.language == tag } ?: Locale.forLanguageTag(tag)

    private fun ofPhone(): LocaleList = Resources.getSystem().configuration.locales

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun manager(context: Context) = context.getSystemService(LocaleManager::class.java)

    private fun preferences(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun kept(context: Context): String? = preferences(context).getString(TAG, null)?.takeIf { it in TAGS }
}
