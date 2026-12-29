package com.jeezy.os

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Cached raster layers keep SVG parsing and rendering off the animation loop. */
@Composable
fun AnimatedNightBlock(talking: Boolean = false) {
    val context = LocalContext.current
    val layers = remember(context) {
        listOf("night_background.svg", "night_body.svg", "night_head.svg",
            "night_blink.svg", "night_talk.svg").map { name ->
            val svg = context.assets.open(name).use { com.caverock.androidsvg.SVG.getFromInputStream(it) }
            svg.setDocumentWidth(530f)
            svg.setDocumentHeight(440f)
            Bitmap.createBitmap(1060, 880, Bitmap.Config.ARGB_8888).also {
                svg.renderToCanvas(NativeCanvas(it), RectF(0f, 0f, 1060f, 880f))
            }
        }
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = it - start }
    }
    Canvas(Modifier.fillMaxWidth().height(210.dp)) {
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            val scale = min(size.width / 530f, size.height / 440f)
            val dx = (size.width - 530f * scale) / 2
            val dy = (size.height - 440f * scale) / 2
            val t = elapsed / 1000.0
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val rect = RectF(0f, 0f, 530f, 440f)
            n.save()
            n.translate(dx, dy)
            n.scale(scale, scale)
            n.clipRect(rect)
            n.drawBitmap(layers[0], null, rect, p)
            p.color = 0xffb8c9df.toInt()
            p.alpha = 85
            p.strokeWidth = 0.7f
            for (i in 0 until 42) {
                val x = ((i * 79 + t * 23) % 560).toFloat() - 15f
                val y = ((i * 47 + t * 105) % 440).toFloat()
                n.drawLine(x, y, x - 3f, y + 9f, p)
            }
            p.alpha = 255
            p.color = -1
            // Passing traffic stays on the roadway, behind the character.
            for (i in 0..1) {
                val x = (((t * (32 + i * 11) + i * 290) % 690) - 100).toFloat()
                val y = 278f - i * 14f
                p.color = 0xff252e3b.toInt()
                n.drawRoundRect(x, y, x + 53f, y + 13f, 5f, 5f, p)
                n.drawRoundRect(x + 12f, y - 7f, x + 38f, y + 4f, 4f, 4f, p)
                p.color = 0xffeacb91.toInt()
                n.drawRect(x + 48f, y + 4f, x + 53f, y + 8f, p)
                p.color = 0xff12151c.toInt()
                n.drawCircle(x + 11f, y + 13f, 4f, p)
                n.drawCircle(x + 42f, y + 13f, 4f, p)
            }
            p.color = -1
            n.save()
            n.translate(0f, (sin(t * 1.8) * 1.4).toFloat())
            n.drawBitmap(layers[1], null, rect, p)
            n.restore()
            n.save()
            n.translate(0f, (sin(t * 1.8) * 1.4).toFloat())
            n.rotate((sin(t * 0.8) * 1.4).toFloat(), 265f, 325f)
            val frame = if (elapsed % 4200L in 0L..140L) 3 else if (talking && elapsed % 340L < 170L) 4 else 2
            n.drawBitmap(layers[frame], null, rect, p)
            n.restore()
            n.restore()
        }
    }
}
