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
fun AnimatedNightBlock(talking: Boolean = false, spyTalking: Boolean = false, reaction: String = "", modifier: Modifier = Modifier) {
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
    val brush = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val rect = remember { RectF(0f, 0f, 530f, 440f) }
    val fx = remember { StreetFX() }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        var last = start
        while (true) withFrameMillis { if (it-last >= 33L) { elapsed = it-start; last=it } }
    }
    Canvas(modifier.fillMaxWidth().aspectRatio(1f).clipToBounds()) {
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            val scaleX = size.width / 530f
            val scaleY = size.height / 440f
            val t = elapsed / 1000.0
            val p = brush
            n.save()
            n.scale(scaleX, scaleY)
            n.clipRect(rect)
            // Explicit destination covers the entire shared scene viewport.
            n.drawBitmap(layers[0], null, rect, p)

            val cycle = t % 210.0
            fx.lighting(n,p,cycle)
            fx.ufo(n,p,cycle)
            fx.traffic(n,p,cycle,false)
            fx.people(n,p,cycle)
            fx.traffic(n,p,cycle,true)
            streetMotion.progress = ((cycle % 2.0) / 2.0).toFloat()
            streetMotion.draw(n)
            fx.rain(n,p,cycle)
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


