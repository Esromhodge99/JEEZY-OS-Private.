package com.jeezy.os

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import kotlin.math.*

/** Cached illustration layers plus lightweight frame-driven scene animation. */
@Composable
fun AnimatedNightBlock(talking: Boolean = false, spyTalking: Boolean = false, reaction: String = "") {
    val context = LocalContext.current
    val layers = remember(context) {
        listOf("night_background.svg", "night_body.svg", "night_head.svg",
            "night_blink.svg", "night_talk.svg").map { name ->
            val svg = context.assets.open(name).use { com.caverock.androidsvg.SVG.getFromInputStream(it) }
            svg.setDocumentWidth(530f)
            svg.setDocumentHeight(440f)
            // AndroidSVG's document size is 530 x 440. Render in that
            // coordinate space, explicitly scaling the raster canvas to 2x.
            // A larger bitmap alone does not scale the SVG document.
            Bitmap.createBitmap(1060, 880, Bitmap.Config.ARGB_8888).also { bitmap ->
                val raster = NativeCanvas(bitmap)
                raster.save()
                raster.scale(bitmap.width / 530f, bitmap.height / 440f)
                svg.renderToCanvas(raster, RectF(0f, 0f, 530f, 440f))
                raster.restore()
            }
        }
    }
    val streetMotion = remember(context) {
        val composition = com.airbnb.lottie.LottieCompositionFactory.fromAssetSync(context, "jeezy_street_motion.json").value
        com.airbnb.lottie.LottieDrawable().apply {
            if (composition != null) setComposition(composition)
            setBounds(0, 0, 530, 440)
        }
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = it - start }
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clipToBounds()) {
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            val scaleX = size.width / 530f
            val scaleY = size.height / 440f
            val t = elapsed / 1000.0
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val rect = RectF(0f, 0f, 530f, 440f)
            n.save()
            n.scale(scaleX, scaleY)
            n.clipRect(rect)
            // Explicit destination covers the entire shared scene viewport.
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

            // Wind-driven street debris and a fictional, non-graphic police pursuit.
            streetMotion.progress = ((t % 2.0) / 2.0).toFloat()
            streetMotion.draw(n)
            drawStreetMotion(n, p, t)
            drawNeighborhoodCycle(n, p, t)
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
            val reactionTilt = when (reaction) {
                "curious" -> 2.8f
                "serious" -> -1.5f
                "warm" -> 1.8f
                "attentive" -> 0.8f
                else -> 0f
            }
            n.rotate((sin(t * 0.8) * 1.4).toFloat() + reactionTilt, 265f, 325f)
            val frame = if (elapsed % 4200L in 0L..140L) 3 else if (talking && elapsed % 300L < 150L) 4 else 2
            n.drawBitmap(layers[frame], null, rect, p)
            if (reaction.isNotEmpty() && !talking) drawReaction(n, p, reaction)
            n.restore()
            n.restore() // Frame is drawn in viewport coordinates.
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.4f
            p.color = 0xffd5ad61.toInt()
            n.drawRect(2f, 2f, size.width - 2f, size.height - 2f, p)
            for (cx in listOf(8f, size.width - 8f)) {
                for (cy in listOf(8f, size.height - 8f)) {
                    n.drawCircle(cx, cy, 3f + (sin(t * 1.5) + 1).toFloat(), p)
                }
            }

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

/** Layered, non-graphic background activity. All motion is illustrative. */
private fun drawStreetMotion(n: NativeCanvas, p: Paint, t: Double) {
    p.style = Paint.Style.FILL
    // Wind pushes paper and rain diagonally across the roadway.
    for (i in 0..5) {
        val x = ((t * (19 + i * 2) + i * 91) % 590).toFloat() - 30f
        val y = 310f + i * 7f + (sin(t * 1.3 + i) * 4).toFloat()
        p.color = 0x88b8a98e.toInt()
        n.save(); n.rotate((sin(t * 2 + i) * 25).toFloat(), x, y)
        n.drawRect(x, y, x + 8f, y + 3f, p); n.restore()
    }
    // Distant silhouettes: a runner and two pursuing officers.
    val cycle = ((t * 26) % 650).toFloat() - 75f
    for (i in 0..2) {
        val x = cycle - i * 24f
        val y = 267f + i * 2f
        val stride = (sin(t * 7 + i) * 4).toFloat()
        p.color = if (i == 0) 0xff28232b.toInt() else 0xff263d59.toInt()
        n.drawCircle(x, y - 21f, 3.6f, p)
        n.drawRoundRect(x - 4f, y - 17f, x + 4f, y - 6f, 2f, 2f, p)
        p.strokeWidth = 2.5f
        n.drawLine(x - 2f, y - 7f, x - 5f + stride, y + 1f, p)
        n.drawLine(x + 2f, y - 7f, x + 5f - stride, y + 1f, p)
        n.drawLine(x - 3f, y - 15f, x - 7f - stride, y - 9f, p)
        n.drawLine(x + 3f, y - 15f, x + 7f + stride, y - 10f, p)
    }
    // Emergency light reflections, not gunfire.
    val flash = (sin(t * 7) > 0)
    p.color = if (flash) 0x55e54b51 else 0x554e83ff
    n.drawOval(cycle - 75f, 278f, cycle - 25f, 285f, p)
    // Two distant figures gesturing during a street argument.
    val ax = 58f + (sin(t * .3) * 12).toFloat()
    for (i in 0..1) {
        val x = ax + i * 15f
        val y = 289f
        p.color = if (i == 0) 0xff40313a.toInt() else 0xff343b43.toInt()
        n.drawCircle(x, y - 19f, 3.5f, p)
        n.drawRoundRect(x - 4f, y - 15f, x + 4f, y - 4f, 2f, 2f, p)
        p.strokeWidth = 2f
        n.drawLine(x - 2f, y - 5f, x - 4f, y + 2f, p)
        n.drawLine(x + 2f, y - 5f, x + 4f, y + 2f, p)
        n.drawLine(x, y - 12f, x + (if (i == 0) 8f else -8f), y - 14f + (sin(t * 3 + i) * 3).toFloat(), p)
    }
}

/** Subtle character expression accents in the portrait's coordinate space. */
private fun drawReaction(n: NativeCanvas, p: Paint, reaction: String) {
    p.style = Paint.Style.STROKE
    p.strokeCap = Paint.Cap.ROUND
    p.strokeWidth = 2.4f
    p.color = 0xff30201c.toInt()
    val lift = if (reaction == "curious") 5f else if (reaction == "attentive") 2f else 0f
    val brow = when (reaction) { "serious" -> 6f; "warm" -> -2f; else -> 0f }
    n.drawLine(200f, 185f - lift, 226f, 190f - lift + brow, p)
    n.drawLine(277f, 190f + brow, 302f, 185f - lift, p)
    if (reaction == "curious" || reaction == "attentive") {
        p.strokeWidth = 1.5f
        n.drawArc(204f, 195f, 230f, 210f, 200f, 130f, false, p)
        n.drawArc(274f, 195f, 300f, 210f, 200f, 130f, false, p)
    }
    if (reaction == "serious") n.drawLine(233f, 280f, 292f, 280f, p)
    if (reaction == "warm") {
        val smile = android.graphics.Path().apply {
            moveTo(226f, 278f); quadTo(265f, 291f, 304f, 278f)
        }
        p.color = 0xff793b3d.toInt()
        n.drawPath(smile, p)
    }
    p.style = Paint.Style.FILL
}


/** A 210-second fictional neighborhood cycle. Events stay distant and non-graphic.
 * The scene clock pauses naturally when the composable leaves composition.
 */
private fun drawNeighborhoodCycle(n: NativeCanvas, p: Paint, t: Double) {
    val phase = (t % 210.0).toFloat()
    p.style = Paint.Style.FILL
    // Slow flickering storefront lights and an overhead lamp.
    val lamp = (120 + 35 * sin(t * 1.7)).toInt().coerceIn(0, 255)
    p.color = (lamp shl 24) or 0x00e8ba68
    n.drawOval(24f, 262f, 94f, 275f, p)
    // A passing group of hooded figures; faces are deliberately indistinct.
    if (phase in 12f..30f || phase in 72f..88f) {
        val local = if (phase < 40f) phase - 12f else phase - 72f
        val x = 35f + local * 4f
        for (i in 0..2) {
            val xx = x + i * 12f
            val yy = 286f + i * 2f
            val bob = (sin(t * 3.1 + i) * 1.2).toFloat()
            p.color = 0xff20232b.toInt()
            n.drawRoundRect(xx-4f, yy-15f+bob, xx+4f, yy-3f, 2f, 2f, p)
            n.drawCircle(xx, yy-18f+bob, 4f, p)
            p.color = 0xff8a929c.toInt()
            n.drawRect(xx-2f, yy-19f+bob, xx+2f, yy-18f+bob, p)
            p.color = 0xff171a22.toInt()
            p.strokeWidth = 2f
            val stride = (sin(t*4+i)*2).toFloat()
            n.drawLine(xx-2f, yy-4f, xx-3f+stride, yy+1f, p)
            n.drawLine(xx+2f, yy-4f, xx+3f-stride, yy+1f, p)
        }
    }
    // Storefront disturbance: silhouettes separate as bystanders retreat.
    if (phase in 34f..49f) {
        val progress = (phase - 34f) / 15f
        for (i in 0..2) {
            val x = 40f + i*12f - progress*30f
            val y = 280f + i*2f
            p.color = 0xff302a32.toInt()
            n.drawCircle(x, y-17f, 3.5f, p)
            n.drawRoundRect(x-4f, y-13f, x+4f, y-3f, 2f, 2f, p)
            p.strokeWidth = 2f
            val stride = (sin(t*7+i)*3).toFloat()
            n.drawLine(x-2f,y-4f,x-4f+stride,y+2f,p)
            n.drawLine(x+2f,y-4f,x+4f-stride,y+2f,p)
        }
    }
    // Emergency response: colored light pools and a passing patrol vehicle.
    if (phase in 50f..70f || phase in 94f..110f) {
        val local = if (phase < 80f) phase-50f else phase-94f
        val x = -55f + local*31f
        val y = 275f
        p.color = 0xff263341.toInt()
        n.drawRoundRect(x,y,x+48f,y+12f,4f,4f,p)
        n.drawRoundRect(x+10f,y-6f,x+33f,y+3f,3f,3f,p)
        p.color = 0xff9ba6af.toInt()
        n.drawRect(x+14f,y-4f,x+28f,y,p)
        p.color = 0xff151a21.toInt()
        n.drawCircle(x+9f,y+12f,3.5f,p); n.drawCircle(x+39f,y+12f,3.5f,p)
        p.color = if (sin(t*9)>0) 0xffd75b5b.toInt() else 0xff5989df.toInt()
        n.drawRect(x+18f,y-8f,x+26f,y-5f,p)
        p.alpha = 70
        n.drawOval(x-15f,y+11f,x+55f,y+18f,p)
        p.alpha = 255
    }
    // Aftermath: distant flashing response lights, no injuries depicted.
    if (phase in 110f..118f) {
        p.color = if (sin(t*6)>0) 0x669d4452 else 0x66536fbc
        n.drawOval(65f,272f,125f,284f,p)
    }
    p.style = Paint.Style.FILL
}
