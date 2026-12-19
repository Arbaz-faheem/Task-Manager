package com.voicereminder.app.data

import android.content.Context

/**
 * Stores user-defined word replacements (e.g., "johnny" -> "Jani", "metformin" -> "Metformin")
 * locally so recurring voice recognition mistakes get fixed automatically offline.
 */
class CustomDictionaryStore(context: Context) {

    private val prefs = context.getSharedPreferences("custom_dictionary", Context.MODE_PRIVATE)

    fun getReplacements(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for ((key, value) in prefs.all) {
            val strValue = value as? String ?: continue
            result[key] = strValue
        }
        return result
    }

    fun putReplacement(heardPhrase: String, correctedPhrase: String) {
        val cleanKey = heardPhrase.trim().lowercase()
        val cleanVal = correctedPhrase.trim()
        if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty()) {
            prefs.edit().putString(cleanKey, cleanVal).apply()
        }
    }

    fun removeReplacement(heardPhrase: String) {
        prefs.edit().remove(heardPhrase.trim().lowercase()).apply()
    }
}
