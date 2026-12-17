package com.liuzh.z8transfer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.core.*

@Composable
internal fun LiveViewFocusLayer(imageWidth: Int, imageHeight: Int, info: LiveViewInfo?,
    request: FocusRequest?, enabled: Boolean, fresh: Boolean, onPoint: (FocusPoint) -> Unit) {
    val callback by rememberUpdatedState(onPoint)
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(request?.point) {
        if (request != null) { pulse.snapTo(1.25f); pulse.animateTo(1f,tween(180)) }
    }
    val activeRequest = request?.takeIf { fresh && it.geometry == info?.geometry }
    Canvas(Modifier.fillMaxSize().testTag("live-view-focus")
        .semantics {
            contentDescription = if (enabled) "点按实时画面选择对焦点" else "实时画面选点暂不可用"
            stateDescription = when (activeRequest?.phase) {
                FocusRequestPhase.SENDING -> "选点指令发送中"
                FocusRequestPhase.ACCEPTED -> "选点指令已接受"
                FocusRequestPhase.FAILED -> "选点失败"
                null -> if (fresh && info?.area != null) "机身对焦区域已显示" else "机身对焦区域未显示"
            }
            if (enabled) onClick("选择画面中心对焦点") { callback(FocusPoint(.5f,.5f)); true }
        }
        .pointerInput(enabled,imageWidth,imageHeight,info?.geometry) {
            if (enabled) detectTapGestures { offset ->
                previewBounds(size.width.toFloat(),size.height.toFloat(),imageWidth,imageHeight)
                    .point(offset.x,offset.y)?.let { callback(it) }
            }
        }) {
        val bounds = previewBounds(size.width,size.height,imageWidth,imageHeight)
        fun bracket(left: Float, top: Float, right: Float, bottom: Float, color: Color, stroke: Float) {
            val w = right-left; val h = bottom-top
            if (w <= 0 || h <= 0) return
            val arm = minOf(w/3,h/3,12.dp.toPx())
            for ((x,dx) in listOf(left to arm,right to -arm)) for ((y,dy) in listOf(top to arm,bottom to -arm)) {
                drawLine(Color.Black.copy(alpha = .7f),Offset(x,y),Offset(x+dx,y),stroke+2.dp.toPx())
                drawLine(Color.Black.copy(alpha = .7f),Offset(x,y),Offset(x,y+dy),stroke+2.dp.toPx())
                drawLine(color,Offset(x,y),Offset(x+dx,y),stroke)
                drawLine(color,Offset(x,y),Offset(x,y+dy),stroke)
            }
        }
        if (fresh) info?.area?.let { area ->
            bracket(bounds.left+area.left*bounds.width,bounds.top+area.top*bounds.height,
                bounds.left+area.right*bounds.width,bounds.top+area.bottom*bounds.height,
                Color.White.copy(alpha = .8f),1.dp.toPx())
        }
        activeRequest?.let {
            val x = bounds.left+it.point.x*bounds.width; val y = bounds.top+it.point.y*bounds.height
            val half = 22.dp.toPx()*pulse.value
            bracket(maxOf(bounds.left,x-half),maxOf(bounds.top,y-half),
                minOf(bounds.left+bounds.width,x+half),minOf(bounds.top+bounds.height,y+half),
                if (it.phase == FocusRequestPhase.FAILED) Color(0xFFFF7474) else FocusRequestMark,2.dp.toPx())
        }
    }
}
