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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Cached illustration layers plus lightweight frame-driven scene animation. */
@Composable
fun AnimatedNightBlock(talking: Boolean = false, spyTalking: Boolean = false) {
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
    val sceneHeight = (LocalConfiguration.current.screenHeightDp * 0.42f).coerceIn(150f, 340f).dp
    Canvas(Modifier.fillMaxWidth().height(sceneHeight)) {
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

            // Moving saucer, soft engine glow and a short volumetric beam.
            drawUfo(n, p, t)

            // Three pedestrians at different sidewalk depths. Their proportions,
            // stride and shadow size vary to create a continuous perspective loop.
            for (i in 0..2) {
                val cycle = ((t * (18.0 + i * 3.0) + i * 177.0) % 650.0)
                val x = (cycle - 65.0).toFloat()
                val depth = .60f + i * .16f
                val ground = 303f - i * 19f
                drawPedestrian(n, p, x, ground, depth, t * (2.8 + i * .25) + i)
            }

            // Fine rain remains behind the foreground character.
            p.color = 0xffb8c9df.toInt()
            p.alpha = 75
            p.strokeWidth = .7f
            for (i in 0 until 42) {
                val x = ((i * 79 + t * 23) % 560).toFloat() - 15f
                val y = ((i * 47 + t * 105) % 440).toFloat()
                n.drawLine(x, y, x - 3f, y + 9f, p)
            }
            p.alpha = 255

            // Traffic moves along the roadway behind Jeezy.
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

            // Spy stays tucked behind the same trash can at the original right edge.
            // The optional speech reaction only lifts his head a few pixels smoothly.
            if (spyTalking) drawSpySpeech(n, p, t)

            p.color = -1
            n.save()
            n.translate(0f, (sin(t * 1.8) * 1.4).toFloat())
            n.scale(1.08f, 1.08f, 265f, 440f)
            n.drawBitmap(layers[1], null, rect, p)
            n.restore()
            n.save()
            n.translate(0f, (sin(t * 1.8) * 1.4).toFloat())
            n.rotate((sin(t * 0.8) * 1.4).toFloat(), 265f, 325f)
            val frame = if (elapsed % 4200L in 0L..140L) 3 else if (talking && elapsed % 300L < 150L) 4 else 2
            n.drawBitmap(layers[frame], null, rect, p)
            n.restore()
            // Fine animated gold frame and corner engravings.
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.4f
            p.color = 0xffd5ad61.toInt()
            n.drawRect(2f, 2f, 528f, 438f, p)
            for (cx in listOf(8f, 522f)) {
                for (cy in listOf(8f, 432f)) {
                    n.drawCircle(cx, cy, 3f + (sin(t * 1.5) + 1).toFloat(), p)
                }
            }
            n.restore()
        }
    }
}

private fun drawUfo(canvas: NativeCanvas, paint: Paint, time: Double) {
    val x = 405f + (sin(time * .32) * 36f).toFloat()
    val y = 76f + (sin(time * .7) * 5f).toFloat()
    paint.style = Paint.Style.FILL
    paint.color = 0x243de4ff
    canvas.drawOval(x - 44f, y + 8f, x + 44f, y + 39f, paint)
    paint.color = 0x1c9ce8f4
    val beam = android.graphics.Path().apply {
        moveTo(x - 17f, y + 24f); lineTo(x + 17f, y + 24f)
        lineTo(x + 38f, y + 91f); lineTo(x - 38f, y + 91f); close()
    }
    canvas.drawPath(beam, paint)
    paint.color = 0xff899aa8.toInt()
    canvas.drawOval(x - 35f, y, x + 35f, y + 24f, paint)
    paint.color = 0xffd8e6e8.toInt()
    canvas.drawOval(x - 19f, y - 13f, x + 19f, y + 12f, paint)
    paint.color = 0xffb8f3ff.toInt()
    for (i in 0..4) canvas.drawCircle(x - 24f + i * 12f, y + 11f, 2.1f, paint)
    paint.color = 0x88f5d995.toInt().toInt()
    canvas.drawOval(x - 27f, y + 18f, x + 27f, y + 25f, paint)
}

private fun drawPedestrian(
    canvas: NativeCanvas,
    paint: Paint,
    x: Float,
    ground: Float,
    depth: Float,
    phase: Double
) {
    val s = depth.coerceIn(.55f, 1.05f)
    val stride = sin(phase).toFloat()
    val armSwing = -stride * 7f * s
    val legSwing = stride * 9f * s
    val head = 7.2f * s
    paint.style = Paint.Style.FILL
    paint.color = 0x65050810
    canvas.drawOval(x - 11f * s, ground - 1f, x + 11f * s, ground + 3f * s, paint)

    // Legs and shoes, with opposing gait.
    paint.color = 0xff171d28.toInt()
    canvas.drawRoundRect(x - 5f*s, ground - 24f*s, x - 1f*s, ground - 4f*s + legSwing, 2f*s, 2f*s, paint)
    canvas.drawRoundRect(x + 1f*s, ground - 24f*s, x + 5f*s, ground - 4f*s - legSwing, 2f*s, 2f*s, paint)
    paint.color = 0xff090d14.toInt()
    canvas.drawRoundRect(x - 8f*s, ground - 6f*s + legSwing, x - 1f*s, ground - 2f*s + legSwing, 2f*s, 2f*s, paint)
    canvas.drawRoundRect(x + 1f*s, ground - 6f*s - legSwing, x + 8f*s, ground - 2f*s - legSwing, 2f*s, 2f*s, paint)

    // Coat, shoulders, collar, arms and hands.
    paint.color = if (depth > .8f) 0xff344353.toInt() else 0xff4a3b3b.toInt()
    canvas.drawRoundRect(x - 8f*s, ground - 38f*s, x + 8f*s, ground - 20f*s, 4f*s, 4f*s, paint)
    paint.color = 0xff202b38.toInt()
    canvas.drawRoundRect(x - 11f*s, ground - 37f*s, x - 7f*s, ground - 23f*s + armSwing, 2f*s, 2f*s, paint)
    canvas.drawRoundRect(x + 7f*s, ground - 37f*s, x + 11f*s, ground - 23f*s - armSwing, 2f*s, 2f*s, paint)
    paint.color = 0xff94694f.toInt()
    canvas.drawCircle(x - 9f*s, ground - 22f*s + armSwing, 2.2f*s, paint)
    canvas.drawCircle(x + 9f*s, ground - 22f*s - armSwing, 2.2f*s, paint)
    paint.color = 0xff80543f.toInt()
    canvas.drawCircle(x, ground - 44f*s, head, paint)
    paint.color = 0xff17171a.toInt()
    canvas.drawArc(x - head - 1f, ground - 52f*s, x + head + 1f, ground - 37f*s, 180f, 180f, true, paint)
    paint.color = 0xffd9c3a8.toInt()
    canvas.drawLine(x - 3f*s, ground - 44f*s, x + 3f*s, ground - 44f*s, paint)
}

private fun drawSpySpeech(canvas: NativeCanvas, paint: Paint, time: Double) {
    // Keep the original lookout artwork and trash-can occlusion intact. Only animate
    // the visible eyes/mouth area, with a small upward chin lift during his line.
    val lift = (1f - cos((time * 4.2).toFloat())) * 5.5f
    val cx = 482f
    val faceY = 355f - lift
    paint.style = Paint.Style.FILL
    paint.color = 0xfff4e9d7.toInt()
    canvas.drawOval(cx - 10f, faceY - 5f, cx - 1f, faceY + 4f, paint)
    canvas.drawOval(cx + 1f, faceY - 5f, cx + 10f, faceY + 4f, paint)
    paint.color = 0xff17191c.toInt()
    canvas.drawCircle(cx - 5f, faceY, 2.5f, paint)
    canvas.drawCircle(cx + 5f, faceY, 2.5f, paint)
    paint.color = 0xff2a1215.toInt()
    val mouthOpen = 1.5f + (sin(time * 17.0).toFloat().absoluteValue * 4f)
    canvas.drawOval(cx - 4f, faceY + 5f, cx + 4f, faceY + 5f + mouthOpen, paint)
    paint.color = 0xffd7a66b.toInt()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    canvas.drawArc(cx - 12f, faceY - 12f, cx + 12f, faceY + 13f, 205f, 130f, false, paint)
}
