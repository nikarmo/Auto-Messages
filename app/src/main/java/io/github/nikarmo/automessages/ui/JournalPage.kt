package io.github.nikarmo.automessages.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nikarmo.automessages.R
import io.github.nikarmo.automessages.data.Apps
import io.github.nikarmo.automessages.data.Journal
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** What became of the latest notifications. */
@Composable
fun JournalPage(entries: List<Journal.Entry>, onBack: () -> Unit) = Page(stringResource(R.string.journal), onBack) {
    Hint(stringResource(if (entries.isEmpty()) R.string.journal_empty else R.string.journal_hint), Modifier.padding(horizontal = 12.dp))
    Column(Modifier.group(), verticalArrangement = Arrangement.spacedBy(14.dp)) { entries.forEach { EntryRow(it) } }
    if (entries.isNotEmpty()) SoftButton(stringResource(R.string.journal_clear), Modifier.fillMaxWidth().padding(horizontal = 12.dp)) { Journal.clear() }
}

@Composable
private fun EntryRow(entry: Journal.Entry) {
    val context = LocalContext.current
    val name = remember(entry.pkg) { Apps.name(context, entry.pkg) }
    val short = DateFormat.SHORT
    val day = Instant.ofEpochMilli(entry.time).atZone(ZoneId.systemDefault()).toLocalDate()
    val format = if (day == LocalDate.now()) DateFormat.getTimeInstance(short) else DateFormat.getDateTimeInstance(short, short)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        AppIcon(entry.pkg)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.weight(1f), fontSize = 16.sp, lineHeight = 20.sp)
                Hint(format.format(Date(entry.time)))
            }
            Hint(stringResource(entry.outcome.text), color = if (entry.outcome.good) okColor else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
