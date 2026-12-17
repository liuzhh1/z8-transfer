package com.liuzh.z8transfer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.liuzh.z8transfer.core.CameraPage

@Composable
internal fun studioNavigationHeight(): Dp = (72 + ((LocalDensity.current.fontScale - 1f).coerceIn(0f, 1f) * 32)).dp

@Composable
internal fun AppNavigation(page: CameraPage, enabled: Boolean, navigate: (CameraPage) -> Unit, ftp: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = scheme.onPrimaryContainer, selectedTextColor = scheme.primary,
        indicatorColor = scheme.primaryContainer,
        unselectedIconColor = scheme.onSurfaceVariant, unselectedTextColor = scheme.onSurfaceVariant,
    )
    Column {
        HorizontalDivider(color = scheme.outlineVariant)
        NavigationBar(Modifier.height(studioNavigationHeight()).testTag("main-navigation"),
            containerColor = scheme.surfaceContainerLow, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) {
            CameraPage.entries.forEach { destination ->
                NavigationBarItem(selected = page == destination, enabled = enabled,
                    onClick = { navigate(destination) },
                    icon = { NavigationSymbol(destination.ordinal) },
                    label = { NavLabel(destination.label, active = page == destination) },
                    colors = itemColors,
                    modifier = Modifier.testTag(when (destination) {
                        CameraPage.HOME -> "open-home"
                        CameraPage.REMOTE -> "open-remote"
                        CameraPage.PHOTOS -> "open-photos"
                    }))
            }
            if (ftp != null) NavigationBarItem(selected = false, enabled = enabled, onClick = ftp,
                icon = { NavigationSymbol(3) }, label = { NavLabel("FTP 收片") }, colors = itemColors,
                modifier = Modifier.testTag("open-ftp"))
        }
    }
}

@Composable
private fun NavLabel(text: String, active: Boolean = false) {
    Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2,
        fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium)
}

@Composable
internal fun NavigationSymbol(kind: Int) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(1.7.dp.toPx())
        when (kind) {
            0 -> {
                drawPath(Path().apply {
                    moveTo(w * .1f, h * .44f); lineTo(w * .5f, h * .1f); lineTo(w * .9f, h * .44f)
                    moveTo(w * .22f, h * .38f); lineTo(w * .22f, h * .88f); lineTo(w * .78f, h * .88f); lineTo(w * .78f, h * .38f)
                }, color, style = stroke)
            }
            1 -> {
                drawRoundRect(color, Offset(w * .07f, h * .25f), Size(w * .86f, h * .6f), CornerRadius(3.dp.toPx()), style = stroke)
                drawCircle(color, w * .2f, Offset(w * .5f, h * .55f), style = stroke)
                drawLine(color, Offset(w * .3f, h * .16f), Offset(w * .65f, h * .16f), stroke.width)
            }
            2 -> {
                drawRoundRect(color, Offset(w * .12f, h * .12f), Size(w * .76f, h * .76f), CornerRadius(3.dp.toPx()), style = stroke)
                drawPath(Path().apply {
                    moveTo(w * .16f, h * .76f); lineTo(w * .4f, h * .48f); lineTo(w * .58f, h * .66f); lineTo(w * .72f, h * .51f); lineTo(w * .87f, h * .7f)
                }, color, style = stroke)
                drawCircle(color, w * .065f, Offset(w * .65f, h * .33f))
            }
            else -> {
                drawLine(color, Offset(w * .5f, h * .1f), Offset(w * .5f, h * .65f), stroke.width)
                drawPath(Path().apply {
                    moveTo(w * .28f, h * .44f); lineTo(w * .5f, h * .65f); lineTo(w * .72f, h * .44f)
                    moveTo(w * .15f, h * .65f); lineTo(w * .15f, h * .88f); lineTo(w * .85f, h * .88f); lineTo(w * .85f, h * .65f)
                }, color, style = stroke)
            }
        }
    }
}
