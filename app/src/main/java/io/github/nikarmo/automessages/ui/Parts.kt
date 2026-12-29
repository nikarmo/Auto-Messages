package io.github.nikarmo.automessages.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import io.github.nikarmo.automessages.R
import io.github.nikarmo.automessages.data.Apps
import io.github.nikarmo.automessages.data.LauncherIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Room around a group, the same for all, so that every title keeps the same distance from what is above it. */
fun Modifier.group() = fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)

/** A titled group that sits straight on the page. */
@Composable
fun Section(title: String, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.group(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (hint != null) Hint(hint)
        }
        content()
    }
}

/** Something the user has to do or know about, set apart from the page. */
@Composable
fun Card(title: String, hint: String?, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(softFill).padding(horizontal = 6.dp, vertical = 4.dp)) {
        Section(title, hint, content)
    }

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, modifier, color = color, fontSize = 13.sp, lineHeight = 18.sp)

/** Status is always icon + words + colour. */
@Composable
fun StatusLine(ok: Boolean, text: String) {
    val color = if (ok) okColor else warningColor
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(if (ok) R.drawable.ic_check else R.drawable.ic_warning), null, Modifier.size(18.dp), tint = color)
        Text(text, color = color, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, accent: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    FilledTonalButton(
        onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = CircleShape,
        colors = if (accent) ButtonDefaults.filledTonalButtonColors(primary.copy(alpha = 0.18f), primary)
        else ButtonDefaults.filledTonalButtonColors(softFill, MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(text, textAlign = TextAlign.Center, fontSize = 14.sp) }
}

@Composable
fun softField() = TextFieldDefaults.colors(
    focusedContainerColor = softFill, unfocusedContainerColor = softFill,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
)

/** An app with a switch of its own; a tap anywhere else opens its settings. */
@Composable
fun AppRow(pkg: String, name: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 60.dp).padding(vertical = 6.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            AppIcon(pkg)
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 16.sp, lineHeight = 20.sp)
                Hint(hint)
            }
        }
        // Shows that the two sides do different things, as in the settings of One UI.
        VerticalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        Switch(on, onChange, Modifier.semantics { contentDescription = name })
    }
}

/** A row with a switch, which turns with a tap anywhere on it. */
@Composable
fun SwitchRow(title: String, on: Boolean, hint: String? = null, hintColor: Color = MaterialTheme.colorScheme.onSurfaceVariant, icon: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 60.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) icon()
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, lineHeight = 20.sp)
            if (hint != null) Hint(hint, color = hintColor)
        }
        Switch(on, null)
    }
}

/** One of the launcher icons with its name, to pick by a tap. */
@Composable
fun IconChoice(icon: LauncherIcon, on: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(if (on) primary.copy(alpha = 0.18f) else softFill)
            .selectable(on, role = Role.RadioButton, onClick = onSelect).padding(vertical = 14.dp, horizontal = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(19.dp)), Alignment.Center) {
            // A launcher shows the middle two thirds of each layer.
            listOf(R.drawable.ic_launcher_background, icon.foreground).forEach { Image(painterResource(it), null, Modifier.requiredSize(96.dp)) }
        }
        Text(
            stringResource(icon.label), color = if (on) primary else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center,
        )
    }
}

/** The app's own icon, as in the launcher. */
@Composable
fun AppIcon(pkg: String) {
    val context = LocalContext.current
    fun load(): ImageBitmap? = runCatching { Apps.icon(context, pkg).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull()
    val now = LocalInspectionMode.current
    val image by produceState(if (now) load() else null, pkg) { if (value == null) value = withContext(Dispatchers.IO) { load() } }
    Box(Modifier.size(42.dp)) { image?.let { Image(it, null, Modifier.fillMaxSize()) } }
}

private const val ICON_PX = 144
