package com.headsup.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val Edge = 16.dp

/** Rows glide to their new place, and fade in and out, using the theme's own springs. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LazyItemScope.glide(): Modifier = MaterialTheme.motionScheme.run {
    Modifier.animateItem(fadeInSpec = defaultEffectsSpec(), placementSpec = defaultSpatialSpec(), fadeOutSpec = fastEffectsSpec())
}

/** Space around one row of a grouped list. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.inGroup() = padding(start = Edge, end = Edge, bottom = ListItemDefaults.SegmentedGap)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun groupColors() = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = color,
    modifier = modifier.padding(start = Edge + 4.dp, end = Edge, top = 20.dp, bottom = 8.dp).semantics { heading() },
)

/** One choice out of a few, side by side. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> Choice(options: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit, modifier: Modifier = Modifier, icon: ((T) -> ImageVector)? = null) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, option ->
            ToggleButton(
                checked = option == chosen, onCheckedChange = { onChoose(option) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            ) {
                icon?.let { Icon(it(option), null, Modifier.padding(end = ToggleButtonDefaults.IconSpacing).size(18.dp)) }
                Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** An arrow that points down when closed and up when open. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FoldArrow(open: Boolean) {
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "fold")
    Icon(Icons.Default.KeyboardArrowDown, null, Modifier.rotate(turn))
}

@Composable
fun Notice(title: String, text: String, bad: Boolean, action: String, modifier: Modifier = Modifier, onAction: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (bad) colors.onErrorContainer else colors.onTertiaryContainer
    Card(
        colors = CardDefaults.cardColors(if (bad) colors.errorContainer else colors.tertiaryContainer, ink),
        shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 4.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, end = 8.dp, bottom = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
            TextButton(onAction, Modifier.align(Alignment.End)) { Text(action, color = ink) }
        }
    }
}
