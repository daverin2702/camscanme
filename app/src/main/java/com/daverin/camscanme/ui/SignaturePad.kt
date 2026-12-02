package com.daverin.camscanme.ui

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.max
import kotlin.math.min

private data class Stroke2(val points: List<Offset>, val color: Color)

/** Papan tanda tangan: gambar dengan jari, hasilnya PNG transparan. */
@Composable
fun SignaturePadDialog(onDismiss: () -> Unit, onDone: (Bitmap) -> Unit) {
    val strokes = remember { mutableStateListOf<Stroke2>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var color by remember { mutableStateOf(Color.Black) }
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    val widthPx = 9f

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
            Column(Modifier.padding(16.dp)) {
                Text("Buat tanda tangan", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF7F9FA))
                        .border(1.dp, Color(0xFFD5DADD), RoundedCornerShape(10.dp))
                        .onSizeChanged { size = it }
                        .pointerInput(color) {
                            detectDragGestures(
                                onDragStart = { current = listOf(it) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    current = current + change.position
                                },
                                onDragEnd = {
                                    if (current.size > 1) strokes.add(Stroke2(current, color))
                                    current = emptyList()
                                },
                                onDragCancel = { current = emptyList() }
                            )
                        }
                ) {
                    if (strokes.isEmpty() && current.isEmpty()) {
                        Text("Tanda tangan di sini", color = Color.LightGray, modifier = Modifier.align(Alignment.Center))
                    }
                    Canvas(Modifier.matchParentSize()) {
                        fun pathOf(pts: List<Offset>) = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                        }
                        val st = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        strokes.forEach { drawPath(pathOf(it.points), it.color, style = st) }
                        if (current.size > 1) drawPath(pathOf(current), color, style = st)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(Color.Black, Color(0xFF1546C9), Color(0xFFC62828)).forEach { c ->
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .then(if (c == color) Modifier.border(3.dp, Brand, CircleShape) else Modifier)
                                .clickable { color = c }
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { strokes.clear() }) { Text("Hapus") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    TextButton(onClick = {
                        if (strokes.isNotEmpty()) onDone(renderSignature(strokes.toList(), size, widthPx))
                    }) { Text("Gunakan") }
                }
            }
        }
    }
}

private fun renderSignature(strokes: List<Stroke2>, size: IntSize, widthPx: Float): Bitmap {
    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
    var maxX = 0f; var maxY = 0f
    strokes.forEach { s -> s.points.forEach { p ->
        minX = min(minX, p.x); minY = min(minY, p.y); maxX = max(maxX, p.x); maxY = max(maxY, p.y)
    } }
    val pad = widthPx * 2
    val left = max(0f, minX - pad)
    val top = max(0f, minY - pad)
    val w = max(1, (min(size.width.toFloat(), maxX + pad) - left).toInt())
    val h = max(1, (min(size.height.toFloat(), maxY + pad) - top).toInt())
    // render 2x agar tajam
    val scale = 2f
    val bmp = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = widthPx * scale
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { s ->
        paint.color = s.color.toArgb()
        val path = android.graphics.Path()
        path.moveTo((s.points[0].x - left) * scale, (s.points[0].y - top) * scale)
        for (i in 1 until s.points.size) path.lineTo((s.points[i].x - left) * scale, (s.points[i].y - top) * scale)
        canvas.drawPath(path, paint)
    }
    return bmp
}
