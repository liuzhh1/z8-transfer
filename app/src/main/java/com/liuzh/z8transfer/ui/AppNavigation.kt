package com.liuzh.z8transfer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.core.CameraPage

@Composable
internal fun AppNavigation(page: CameraPage, enabled: Boolean, navigate: (CameraPage) -> Unit, ftp: (() -> Unit)?) {
    NavigationBar(Modifier.height(72.dp).testTag("main-navigation"), containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) {
        CameraPage.entries.forEach { destination ->
            NavigationBarItem(selected = page == destination, enabled = enabled,
                onClick = { navigate(destination) },
                icon = { NavigationSymbol(destination.ordinal) },
                label = { Text(destination.label, fontSize = 11.sp, maxLines = 1) },
                modifier = Modifier.testTag(when (destination) {
                    CameraPage.HOME -> "open-home"
                    CameraPage.REMOTE -> "open-remote"
                    CameraPage.PHOTOS -> "open-photos"
                }))
        }
        if (ftp != null) NavigationBarItem(selected = false, enabled = enabled, onClick = ftp,
            icon = { NavigationSymbol(3) }, label = { Text("FTP 收片", fontSize = 11.sp) }, modifier = Modifier.testTag("open-ftp"))
    }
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
