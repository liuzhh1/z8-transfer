package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A title never competes with actions for the last few pixels on a narrow screen. */
@Composable
internal fun StudioPageHeader(title: String, subtitle: String? = null, stackActions: Boolean = false,
    actions: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        val label: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (stackActions || maxWidth < 300.dp || LocalDensity.current.fontScale > 1.35f) {
            Column { label(Modifier); FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { actions() } }
        } else Row(verticalAlignment = Alignment.CenterVertically) { label(Modifier.weight(1f)); actions() }
    }
}
