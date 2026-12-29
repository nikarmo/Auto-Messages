package io.github.nikarmo.automessages.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.nikarmo.automessages.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What became of a notification. [onlyLatest] keeps those that come by the dozen from pushing out the rest. */
enum class Outcome(val text: Int, val good: Boolean = false, val onlyLatest: Boolean = false) {
    SHOWN(R.string.outcome_shown, good = true),
    REPLY_SENT(R.string.outcome_reply_sent, good = true),
    REPLY_FAILED(R.string.outcome_reply_failed),
    MUTED(R.string.outcome_muted),
    GROUP(R.string.outcome_group),
    WORDS(R.string.outcome_words),
    NO_CAR(R.string.outcome_no_car, onlyLatest = true),
    BEFORE_DRIVE(R.string.outcome_before_drive, onlyLatest = true),
    NOT_CHOSEN(R.string.outcome_not_chosen, onlyLatest = true),
    NOT_MESSAGE(R.string.outcome_not_message, onlyLatest = true),
    SUMMARY(R.string.outcome_summary, onlyLatest = true),
    REPEATED(R.string.outcome_repeated, onlyLatest = true),
}

/** Tells why a message did not come. Holds neither what it said nor who wrote it. */
object Journal {
    data class Entry(val time: Long, val pkg: String, val outcome: Outcome)

    private lateinit var prefs: SharedPreferences
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())

    /** Newest first. */
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("journal", Context.MODE_PRIVATE)
        _entries.value = prefs.getString(ENTRIES, null).orEmpty().lines().mapNotNull { line ->
            val (time, pkg, name) = line.split('|').takeIf { it.size == 3 } ?: return@mapNotNull null
            val outcome = Outcome.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            Entry(time.toLongOrNull() ?: return@mapNotNull null, pkg, outcome)
        }
    }

    fun add(pkg: String, outcome: Outcome, time: Long = System.currentTimeMillis()) {
        fun Entry.isWithMessage() = this.pkg == pkg && time - this.time < TOGETHER_MS
        val old = _entries.value
        // Messengers post a summary along with every message; it says something only when it comes alone.
        if (outcome == Outcome.SUMMARY && old.any { it.isWithMessage() && it.outcome != Outcome.SUMMARY }) return
        save(
            (listOf(Entry(time, pkg, outcome)) + old.filterNot {
                it.pkg == pkg && it.outcome == outcome && outcome.onlyLatest || it.outcome == Outcome.SUMMARY && it.isWithMessage()
            }).take(MOST),
        )
    }

    fun clear() = save(emptyList())

    private fun save(entries: List<Entry>) {
        _entries.value = entries
        prefs.edit { putString(ENTRIES, entries.joinToString("\n") { "${it.time}|${it.pkg}|${it.outcome.name}" }) }
    }

    private const val ENTRIES = "entries"
    private const val MOST = 60
    private const val TOGETHER_MS = 5_000L
}
