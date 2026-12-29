package io.github.nikarmo.automessages.data

import io.github.nikarmo.automessages.core.Message
import org.json.JSONArray
import org.json.JSONObject

/** What the user wants from one app. */
data class Rules(
    val noGroups: Boolean = false,
    /** Also conversations that come quietly on the phone. */
    val muted: Boolean = false,
    /** Only say who writes, e.g. because of passengers. */
    val hideText: Boolean = false,
    /** Messages with any of these are left out. */
    val words: List<String> = emptyList(),
) {
    fun skips(message: Message, conversation: String) =
        words.any { word -> listOf(message.text, message.sender, conversation).any { it.contains(word, ignoreCase = true) } }

    companion object {
        fun write(rules: Map<String, Rules>): String = JSONObject().apply {
            rules.forEach { (pkg, r) ->
                put(pkg, JSONObject().put(NO_GROUPS, r.noGroups).put(MUTED, r.muted).put(HIDE_TEXT, r.hideText).put(WORDS, JSONArray(r.words)))
            }
        }.toString()

        fun read(json: String?): Map<String, Rules> = runCatching {
            val all = JSONObject(json.orEmpty())
            all.keys().asSequence().associateWith { pkg ->
                val r = all.getJSONObject(pkg)
                val words = r.optJSONArray(WORDS) ?: JSONArray()
                Rules(r.optBoolean(NO_GROUPS), r.optBoolean(MUTED), r.optBoolean(HIDE_TEXT), List(words.length()) { words.getString(it) })
            }
        }.getOrDefault(emptyMap())

        private const val NO_GROUPS = "noGroups"
        private const val MUTED = "muted"
        private const val HIDE_TEXT = "hideText"
        private const val WORDS = "words"
    }
}
