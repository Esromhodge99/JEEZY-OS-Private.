package com.jeezy.os

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import kotlin.math.*

/** Cached illustration layers plus lightweight frame-driven scene animation. */
@Composable
fun AnimatedNightBlock(talking: Boolean = false, spyTalking: Boolean = false, reaction: String = "", crowdDensity: String = "Block", sceneEvent: String = "IDLE", crowdLoudness: Float = 0f, reducedMotion: Boolean = false, onNpcTap: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val layers = remember(context) {
        listOf("night_background.svg", "night_body.svg", "night_head.svg",
            "night_blink.svg", "night_talk.svg", "night_spy.svg", "night_spy_bin.svg").map { name ->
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
    val district = remember { DistrictArt() }
    val districtLayer = remember(context) {
        android.graphics.Bitmap.createBitmap(1060, 880, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = NativeCanvas(bitmap)
            canvas.scale(2f, 2f)
            district.draw(canvas, Paint(Paint.ANTI_ALIAS_FLAG), 0.0)
        }
    }
    val crowdDirector = remember { CrowdDirector() }
    var crowdPulse by remember { mutableStateOf("IDLE") }
    LaunchedEffect(Unit) {
        // Hearing, suspicion and peer-alert updates are capped at 12.5 Hz.
        while (true) {
            crowdPulse = crowdDirector.tick(sceneEvent, crowdLoudness)
            kotlinx.coroutines.delay(80L)
        }
    }
    val reactionPath = remember { android.graphics.Path() }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            elapsed = (frame - start) / 1_000_000L
        }
    }
    Canvas(modifier.fillMaxWidth().aspectRatio(530f / 440f).clipToBounds()
        .pointerInput(crowdDensity, onNpcTap) {
            detectTapGestures { tap ->
                val sx = tap.x / size.width * 530f
                val sy = tap.y / size.height * 440f
                if (crowdDensity != "Off") {
                    val hit = when {
                        sx in 0f..530f && sy in 245f..270f -> "stoop and deli watcher"
                        sx in 0f..530f && sy in 300f..330f -> "near-side walker"
                        else -> null
                    }
                    hit?.let(onNpcTap)
                }
            }
        }) {
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            val scaleX = size.width / 530f
            val scaleY = size.height / 440f
            val t = elapsed / 1000.0
            val p = brush
            // Paint is shared by scene layers; reset state before compositing each frame.
            p.reset()
            p.isAntiAlias = true
            p.isFilterBitmap = true
            p.color = -1
            n.save()
            n.scale(scaleX, scaleY)
            n.clipRect(rect)
            // Explicit destination covers the entire shared scene viewport.
            n.drawBitmap(layers[0], null, rect, p)

            val cycle = t % 210.0
            n.drawBitmap(districtLayer, null, rect, p)
            fx.lighting(n,p,cycle)
            fx.ufo(n,p,cycle)
            fx.actors(n,p,cycle,crowdDensity,crowdPulse,crowdLoudness,reducedMotion)
            streetMotion.progress = ((cycle % 2.0) / 2.0).toFloat()
            streetMotion.draw(n)
            fx.atmosphere(n,p,cycle)
            fx.actionEffects(n,p,cycle)
            fx.rain(n,p,cycle)
            fx.screenGrade(n,p,cycle)
            // Spy stays tucked behind the same trash can at the original right edge.
            // The optional speech reaction only lifts his head a few pixels smoothly.
            p.color = -1
            n.save()
            val spyLift = if (spyTalking) 20f + (sin(t * 5.0) * 2f).toFloat() else 0f
            n.translate(0f, -spyLift)
            n.drawBitmap(layers[5], null, rect, p)
            // Keep the original face intact while the spy lifts to speak.
            if (spyTalking) drawSpySpeech(n, p, t)
            n.restore()
            p.color = -1
            n.drawBitmap(layers[6], null, rect, p)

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
            val talkNod = if (talking && !reducedMotion) (sin(t * 2.15) * 1.7).toFloat() else 0f
            n.rotate((sin(t * 0.8) * 1.4).toFloat() + reactionTilt + talkNod, 265f, 325f)
            val frame = if (!talking && elapsed % 4200L in 0L..140L) 3 else 2
            n.drawBitmap(layers[frame], null, rect, p)
            if (talking) drawViseme(n, p, t)
            if (!reducedMotion) drawFaceMotion(n, p, t)
            if (reaction.isNotEmpty() && !talking) drawReaction(n, p, reaction, reactionPath)
            n.restore()
            n.restore() // Frame is drawn in viewport coordinates.
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.4f
            p.color = 0xffd5ad61.toInt()
            n.drawRect(2f, 2f, size.width - 2f, size.height - 2f, p)
            // No decorative corner rivets: keep the portrait frame clean.

        }
    }
}

// Procedural syllable pulse for the current non-streaming TTS interface.
private fun drawViseme(n: NativeCanvas, p: Paint, t: Double) {
    val phase = (t * 5.4) % 5.0
    val widths = floatArrayOf(28f, 25f, 13f, 30f, 32f, 28f)
    val heights = floatArrayOf(2f, 7f, 12f, 15f, 5f, 2f)
    val i = phase.toInt()
    val f = (phase - i).toFloat()
    val smooth = f * f * (3f - 2f * f)
    val w = widths[i] + (widths[i+1] - widths[i]) * smooth
    val h = heights[i] + (heights[i+1] - heights[i]) * smooth
    val jaw = h * .16f
    p.style = Paint.Style.FILL
    // Cover the closed lip in the portrait's coordinate space.
    p.color = 0xff392725.toInt()
    n.drawOval(225f, 264f, 305f, 305f + jaw, p)
    p.color = 0xff864047.toInt()
    n.drawOval(265f-w-2f, 278f-h*.55f, 265f+w+2f, 278f+h+3f, p)
    p.color = 0xff241619.toInt()
    n.drawOval(265f-w, 278f-h*.35f, 265f+w, 278f+h, p)
    if (w > 18f) {
        p.color = 0xffdfb64f.toInt()
        n.drawRoundRect(265f-w+4f, 277f-h*.25f, 265f+w-4f, 280f+h*.12f, 2f, 2f, p)
    }
    p.color = 0xff302221.toInt()
    p.strokeWidth = 1.5f
    n.drawLine(250f, 307f+jaw, 280f, 307f+jaw, p)
}


/** Subtle gaze tracking and natural eyelid blinks layered over the portrait's original eyes. */
private fun drawFaceMotion(n: NativeCanvas, p: Paint, t: Double) {
    val gazeX = (sin(t * 0.57) * 2.1 + sin(t * 1.13) * .65).toFloat()
    val gazeY = (cos(t * 0.43) * 1.0).toFloat()
    p.style = Paint.Style.FILL
    p.color = 0xff211817.toInt()
    n.drawCircle(228f + gazeX, 206f + gazeY, 2.25f, p)
    n.drawCircle(302f + gazeX, 206f + gazeY, 2.25f, p)
    p.color = 0xfff1d9bd.toInt()
    n.drawCircle(227.3f + gazeX, 205.2f + gazeY, .72f, p)
    n.drawCircle(301.3f + gazeX, 205.2f + gazeY, .72f, p)
    val blinkPhase = (t % 4.1)
    val blink = if (blinkPhase < .15) sin((blinkPhase / .15) * Math.PI).toFloat().coerceIn(0f, 1f) else 0f
    if (blink > 0f) {
        p.color = ((blink * 255).toInt().coerceIn(0, 255) shl 24) or 0x0080513e
        n.drawOval(208f, 194f, 249f, 216f, p)
        n.drawOval(281f, 194f, 322f, 216f, p)
        p.color = ((blink * 190).toInt().coerceIn(0, 190) shl 24) or 0x002d1e1b
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f
        n.drawLine(211f, 205f, 247f, 205f, p)
        n.drawLine(284f, 205f, 320f, 205f, p)
    }
    p.style = Paint.Style.FILL
}

private fun drawSpySpeech(canvas: NativeCanvas, paint: Paint, time: Double) {
    // Eyes are already painted into night_spy.svg. Animate only the mouth here.
    val open = 1.5f + abs(sin(time * 16.0).toFloat()) * 5f
    paint.style = Paint.Style.FILL
    paint.color = 0xff321d1c.toInt()
    canvas.drawOval(335f, 261f, 346f, 261f + open, paint)
}

/** Layered, non-graphic background activity. All motion is illustrative. */
/** Subtle character expression accents in the portrait's coordinate space. */
private fun drawReaction(n: NativeCanvas, p: Paint, reaction: String, smile: android.graphics.Path) {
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
        smile.reset(); smile.moveTo(226f, 278f); smile.quadTo(265f, 291f, 304f, 278f)
        p.color = 0xff793b3d.toInt()
        n.drawPath(smile, p)
    }
    p.style = Paint.Style.FILL
}



/** Hearing-cone suspicion model with neighbor alert spread; updated only by the 12.5 Hz director. */
private class CrowdDirector {
    private val suspicion = FloatArray(6)
    private val x = floatArrayOf(128f,154f,210f,318f,244f,390f)
    private val facing = floatArrayOf(1f,-1f,1f,-1f,1f,-1f)
    fun tick(baseEvent: String, loudness: Float): String {
        val scream = baseEvent == "SCREAM"
        val intensity = maxOf(loudness, if (scream) .72f else 0f)
        val heard = BooleanArray(6)
        if (intensity >= .13f) {
            for (i in 0..5) {
                val dx = 265f - x[i]
                // Forward-facing 120-degree cone approximation, with distance falloff.
                val inCone = dx * facing[i] > -34f && abs(dx) < 205f
                heard[i] = inCone
                if (inCone) suspicion[i] = (suspicion[i] + intensity * .34f).coerceAtMost(1f)
            }
            // A nearby pedestrian passes the alert to peers within one short street span.
            for (i in 0..5) if (heard[i] || suspicion[i] > .28f) {
                for (j in 0..5) if (abs(x[i]-x[j]) < 92f) suspicion[j] = (suspicion[j] + .075f).coerceAtMost(1f)
            }
        } else {
            for (i in 0..5) suspicion[i] = (suspicion[i] - .035f).coerceAtLeast(0f)
        }
        val peak = suspicion.maxOrNull() ?: 0f
        return when {
            scream -> "SCATTER"
            intensity >= .16f -> "DUCK"
            peak >= .72f -> "CONFRONT"
            peak >= .36f -> "INVESTIGATE"
            baseEvent == "ERROR" -> "DUCK"
            baseEvent != "IDLE" -> baseEvent
            else -> "IDLE"
        }
    }
}

/** Scene coordinates: far sidewalk y=257..268; road lanes y=278,295;
 * near sidewalk y=308..324. Coordinates are in the shared 530x440 viewport. */
private class StreetFX {
    private val people3d = StreetPeople3D()
    private val path = android.graphics.Path()
    private val glow = android.graphics.RadialGradient(0f,0f,1f,0x99ffd18a.toInt(),0x00ffd18a,android.graphics.Shader.TileMode.CLAMP)
    private val matrix = android.graphics.Matrix()
    private val engine = JeezySceneEngine()
    private val debris = StreetPhysicsParticles()
    private val lanes = floatArrayOf(278f,295f)
    private val feet = floatArrayOf(261f,266f,313f,320f)
    private fun wave(t: Double) = sin(t).toFloat()
    private fun polygon(n: NativeCanvas,p: Paint,vararg xy: Float) {
        path.reset(); path.moveTo(xy[0],xy[1])
        var i=2
        while(i<xy.size){path.lineTo(xy[i],xy[i+1]); i+=2}
        path.close(); n.drawPath(path,p)
    }
    private fun pool(n: NativeCanvas,p: Paint,x: Float,y: Float,w: Float,h: Float) {
        matrix.reset(); matrix.setScale(w,h); matrix.postTranslate(x,y)
        glow.setLocalMatrix(matrix); p.shader=glow
        n.drawOval(x-w,y-h,x+w,y+h,p); p.shader=null
    }
    fun lighting(n: NativeCanvas,p: Paint,t: Double) {
        p.style=Paint.Style.FILL
        for(i in 0..8) {
            val x=20f+i*57f; val y=if(i%2==0) 147f else 190f
            p.color=if(wave(t*2.1+i*2.0)>-.93f) 0x55ffc06b else 0x228e6741
            n.drawRect(x,y,x+12f,y+16f,p)
        }
        p.color=-1; pool(n,p,62f,274f,40f,8f); pool(n,p,435f,299f,54f,10f)
    }
    fun ufo(n: NativeCanvas,p: Paint,t: Double) {
        val x=405f+wave(t*.32)*36f; val y=76f+wave(t*.7)*5f
        p.color=0x1596e5ff
        polygon(n,p,x-12f,y+16f,x+12f,y+16f,x+42f,y+94f,x-42f,y+94f)
        polygon(n,p,x-8f,y+17f,x+8f,y+17f,x+25f,y+84f,x-25f,y+84f)
        p.color=0xff899aa8.toInt(); n.drawOval(x-35f,y,x+35f,y+24f,p)
        p.color=0xffd8e6e8.toInt(); n.drawOval(x-19f,y-13f,x+19f,y+12f,p)
        p.color=0xffb8f3ff.toInt()
        for(i in 0..4) n.drawCircle(x-24f+i*12f,y+11f,2f,p)
    }
    // Ground-contact painter order: far pedestrians, far traffic, near traffic, near pedestrians.
    fun actors(n: NativeCanvas,p: Paint,t: Double,density: String,event: String,loudness: Float,reducedMotion: Boolean) {
        val cap = when (density) { "Off" -> 0; "Packed" -> 6; else -> 3 }
        if (cap == 0) { traffic(n,p,t,false); traffic(n,p,t,true); return }
        people(n,p,t,false,cap,event,reducedMotion)
        traffic(n,p,t,false)
        traffic(n,p,t,true)
        people(n,p,t,true,cap,event,reducedMotion)
        if (loudness >= .08f || event == "SCATTER") drawHearingBillboards(n,p,t,cap,loudness,event,reducedMotion)
    }
    private enum class Mood { WALK, DELI, WAIT, CROSS, TALK, PHONE, REACT }
    private data class Ped(val x: Float, val y: Float, val dir: Float, val mood: Mood, val phase: Double, val visible: Boolean = true)

    // The same traffic positions used by traffic() determine whether a crossing is safe.
    // Check the entire crossing interval, not just the instant of departure.
    private fun crossingClear(start: Double, duration: Double): Boolean {
        for (sample in 0..20) {
            val time = ((start + duration * sample / 20.0) % 210.0 + 210.0) % 210.0
            for (lane in 0..1) for (i in 0..2) {
                val vehicle = engine.vehicle(time, lane, i)
                if (vehicle.x < 292f && vehicle.x + vehicle.width * vehicle.scale > 198f) return false
            }
        }
        return true
    }

    // Cache one crossing reservation per 35-second route in the 210-second loop.
    private val crossingStarts by lazy {
        DoubleArray(7) { slot ->
            val start = slot * 35.0 - 4 * 5.3
            (8..24).map { start + it }.firstOrNull { crossingClear(it, 5.0) } ?: Double.NaN
        }
    }
    private fun pedestrian(i: Int, t: Double): Ped {
        // Six independent 35-second schedules; paired friends share a conversation.
        val phase = (t + when (i) { 0, 1 -> 0.0; 2, 3 -> 11.0; else -> i * 5.3 }) % 35.0
        val dir = if (i % 2 == 0) 1f else -1f
        val far = i < 2 || i == 4
        val y = if (far) 264f else 318f
        fun walk(from: Float, to: Float, u: Double, yy: Float = y) =
            Ped(from + (to-from)*u.coerceIn(0.0,1.0).toFloat(), yy, if(to >= from) 1f else -1f, Mood.WALK, t+i)
        if (i == 0 || i == 1) {
            val offset = if (i == 0) -8f else 8f
            return when {
                phase < 9 -> walk(-20f, 155f+offset, phase/9)
                phase < 15 -> Ped(155f+offset,y,dir,Mood.TALK,t+i)
                phase < 23 -> walk(155f+offset,465f+offset,(phase-15)/8)
                phase < 28 -> Ped(465f+offset,250f,dir,Mood.DELI,t+i,false)
                phase < 31 -> walk(465f+offset,475f+offset,(phase-28)/3, y)
                else -> walk(475f+offset,560f,(phase-31)/4)
            }
        }
        if (i == 4) {
            val routeStart = t - phase
            val slot = ((routeStart / 35.0).roundToInt() % 7 + 7) % 7
            val reserved = crossingStarts[slot]
            // Reservations are relative to the loop; shift to this route's actual start.
            val crossAt = if (reserved.isNaN()) Double.POSITIVE_INFINITY
                else reserved - (slot * 35.0 - 4 * 5.3)
            return when {
                phase < 8 -> walk(-20f,243f,phase/8)
                crossAt.isInfinite() && phase >= 25 -> walk(243f,560f,(phase-25)/10,264f)
                phase < crossAt -> Ped(243f,264f,1f,Mood.WAIT,t+i)
                phase < crossAt + 5 -> Ped(243f,264f+54f*((phase-crossAt)/5).toFloat(),1f,Mood.CROSS,t+i)
                phase < crossAt + 7 -> Ped(243f,318f,1f,Mood.PHONE,t+i)
                else -> walk(243f,560f,(phase-crossAt-7)/(35-crossAt-7),318f)
            }
        }
        val start = if(dir > 0) -20f else 550f
        val end = if(dir > 0) 550f else -20f
        val stop = if(dir > 0) 315f else 215f
        return when {
            phase < 13 -> walk(start,stop,phase/13)
            phase < 19 -> Ped(stop,y,dir,Mood.PHONE,t+i)
            else -> walk(stop,end,(phase-19)/16)
        }
    }

    private fun drawHearingBillboards(n: NativeCanvas,p: Paint,t: Double,cap: Int,loudness: Float,event: String,reducedMotion: Boolean) {
        val heard = (0 until cap).mapNotNull { id ->
            val ped = pedestrian(id,t)
            if (ped.visible && ped.x in 12f..518f) Triple(id,ped,abs(ped.x-265f)) else null
        }.sortedBy { it.third }.take(3)
        heard.forEachIndexed { index, item ->
            val (id,ped,_) = item
            val attack = (loudness.coerceIn(0f,1f) * 1.8f).coerceIn(0f,1f)
            val ease = if (reducedMotion) 1f else (0.82f + 0.18f * (1f - kotlin.math.exp(-t.coerceAtMost(1.0) * 6.0)).toFloat())
            val cx = ped.x.coerceIn(30f,500f)
            val top = ped.y - 61f - index * 2f
            val scale = ease * (1f + if (reducedMotion) 0f else attack * .28f)
            n.save()
            n.scale(scale,scale,cx,top+19f)
            p.style=Paint.Style.FILL
            p.color=0xee101a2a.toInt()
            n.drawRoundRect(cx-22f,top,cx+22f,top+39f,9f,9f,p)
            p.color=0xffe5b85c.toInt()
            p.style=Paint.Style.STROKE
            p.strokeWidth=1.6f
            n.drawRoundRect(cx-22f,top,cx+22f,top+39f,9f,9f,p)
            p.style=Paint.Style.FILL
            p.color=0xffe6bd8c.toInt()
            n.drawOval(cx-15f,top+3f,cx+15f,top+31f,p)
            // Oversized alert eyes with gaze tracking toward the sound source.
            p.color=0xfff8f2e8.toInt()
            n.drawOval(cx-12f,top+10f,cx-2f,top+20f,p)
            n.drawOval(cx+2f,top+10f,cx+12f,top+20f,p)
            p.color=0xff182333.toInt()
            val gaze = ((265f-cx)/180f).coerceIn(-1f,1f)*2.1f
            n.drawCircle(cx-6f+gaze,top+15f,2.7f,p)
            n.drawCircle(cx+7f+gaze,top+15f,2.7f,p)
            p.color=0xff8d584c.toInt()
            n.drawCircle(cx-13f,top+22f,2.1f,p); n.drawCircle(cx+13f,top+22f,2.1f,p)
            p.color=0xff302027.toInt()
            n.drawLine(cx-12f,top+8f,cx-2f,top+7f,p); n.drawLine(cx+2f,top+7f,cx+12f,top+8f,p)
            n.drawOval(cx-3.5f,top+23f,cx+3.5f,top+28f+attack*2f,p)
            p.color=0xffe5b85c.toInt()
            p.textSize=5.2f
            p.typeface=android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD)
            p.textAlign=Paint.Align.CENTER
            n.drawText(if(event=="SCREAM") "WHAT WAS THAT?" else "YOU HEAR THAT?",cx,top+36f,p)
            n.restore()
        }
    }

    fun people(n: NativeCanvas,p: Paint,t: Double, near: Boolean, cap: Int, event: String,reducedMotion: Boolean) {
        p.style=Paint.Style.FILL
        for(i in 0 until cap) {
            var a = pedestrian(i,t)
            if (!a.visible || ((a.y >= 300f) != near) || a.x < -24f || a.x > 554f) continue
            val role = when (i) { 0, 1 -> "STOOP / DELI WATCHER"; 2 -> "LOOKOUT"; else -> "WALKER" }
            val eventReact = event == "THINKING" || event == "VOICE" || event == "SPY" || event == "ERROR" || event == "SCREAM" || event == "LOUD" || event == "DUCK" || event == "SCATTER" || event == "INVESTIGATE" || event == "CONFRONT"
            val reactWindow = eventReact && (t * 12.5 % 2.4) < 1.15
            val reacting = !reducedMotion && ((t % 70.0 in 32.0..40.0) || reactWindow) && a.x in 35f..495f
            val mood = if (reacting) Mood.REACT else if (!reducedMotion && event == "VOICE" && role == "LOOKOUT") Mood.TALK else a.mood
            // Local pedestrian avoidance: keep a personal-space gap without
            // changing the scheduled route or crossing reservation.
            var separation = 0f
            for (j in 0..5) {
                if (j == i) continue
                val other = pedestrian(j,t)
                if (!other.visible || abs(other.y-a.y)>3f) continue
                val dx = a.x-other.x
                if (abs(dx)<13f) {
                    val sign = if (dx == 0f) { if (i<j) -1f else 1f } else if (dx<0f) -1f else 1f
                    separation += sign*(13f-abs(dx))*.35f
                }
            }
            val vehicleNear = (0..1).any { lane -> (0..2).any { idx ->
                val car = engine.vehicle(t, lane, idx)
                abs((car.x + car.width * car.scale * .5f) - a.x) < 27f
            } }
            val yielding = (vehicleNear || event == "DUCK" || event == "SCATTER") && a.y >= 300f
            val exitOffset = if (event == "EXIT" && role == "LOOKOUT") 22f else 0f
            val fleeDirection = if (a.x < 265f) -1f else 1f
            val scatter = if (!reducedMotion && event == "SCATTER") 28f + 18f * abs(sin(t * 1.6 + i)).toFloat() else 0f
            val investigate = if (event == "INVESTIGATE") ((265f - a.x).coerceIn(-40f, 40f) * .16f) else 0f
            val x = a.x + separation.coerceIn(-5f,5f) + (if(reacting || yielding) -a.dir*4f else 0f) + a.dir*exitOffset + fleeDirection*scatter + investigate
            val y = a.y + if (event == "DUCK" && !reducedMotion) 2.5f else 0f
            val scale = .64f+(y-260f)*.008f
            val moving = mood == Mood.WALK || mood == Mood.CROSS || event == "SCATTER" || event == "INVESTIGATE"
            val phase = a.phase * (6.0+i*.43)
            val strideRate = if (event == "SCATTER") 1.75 else if (event == "INVESTIGATE") 1.18 else 1.0
            val stride = if(moving) wave(phase * strideRate)*7f*scale else 0f
            val bob = if(moving) abs(wave(phase))*1.5f*scale else 0f
            p.color=0x66050810; n.drawOval(x-9f*scale,y-2f,x+9f*scale,y+3f*scale,p)
            val springAge = (t % 2.4).coerceIn(0.0, 2.4)
            val yawTarget = when (event) {
                "SCATTER" -> if (a.x < 265f) -.72f else .72f
                "INVESTIGATE", "CONFRONT", "LOUD", "DUCK" -> if (a.x < 265f) .58f else -.58f
                else -> 0f
            }
            val anticipation = if (reducedMotion || !eventReact) 0f else sin(springAge * 7.2 + i * .12).toFloat() * .13f * kotlin.math.exp(-2.5 * springAge).toFloat()
            val springYaw = if (reducedMotion) 0f else yawTarget * (1f - kotlin.math.exp(-3.8 * springAge).toFloat()) + anticipation
            drawPed(n, p, x, y, scale * 1.30f, stride, bob + if (reacting) 0.7f else 0f, if (yielding) Mood.WAIT else mood, i, a.dir, if (reducedMotion) 0 else (t * 16.0).toInt(), springYaw)
            if (!reducedMotion && eventReact && springAge < .42) {
                val alpha = (105f * (1f - springAge / .42)).toInt().coerceIn(0, 105)
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f
                p.color = (alpha shl 24) or 0x00f0c879
                n.drawArc(x - 14f * scale, y - 49f * scale, x + 14f * scale, y - 19f * scale,
                    if (a.x < 265f) 205f else -25f, if (a.x < 265f) 95f else 95f, false, p)
                p.style = Paint.Style.FILL
            }

        }
        if (near) chase(n,p,t)
    }
    // Inked, articulated street characters. Coordinates are relative to the soles.
    private fun drawPed(n: NativeCanvas, p: Paint, x: Float, y: Float, scale: Float,
                        stride: Float, bob: Float, mood: Mood, id: Int, dir: Float,
                        animationFrame: Int = 0, headYaw: Float = 0f) {
        people3d.draw(n, x, y, scale, stride, bob, mood == Mood.WALK || mood == Mood.CROSS,
            mood == Mood.TALK || mood == Mood.PHONE || mood == Mood.REACT, id, dir, animationFrame, headYaw)

    }
    private fun chase(n: NativeCanvas, p: Paint, t: Double) {
        val q = (t % 70.0 - 32.0).toFloat()
        if (q < 0f || q >= 8f) return
        val lead = -30f + q * 77f
        val y = 319f
        p.style = Paint.Style.FILL
        p.color = if (sin(t * 13.0) > 0) 0x44ff3434 else 0x443b75ff
        n.drawOval(0f, 307f, 90f, 325f, p)
        for (j in 2 downTo 0) {
            val x = lead - j * 23f
            val stride = sin(t * 17.0 + j).toFloat() * 7f
            val bob = abs(stride) * .25f
            p.color = 0x770a1017
            n.drawOval(x-8f,y-2f,x+10f,y+2f,p)
            drawPed(n, p, x, y, 1.05f, stride, bob, Mood.CROSS, if (j == 0) 0 else 7, 1f,
                (t * 9.0).toInt() + j * 3)
            p.color = 0x55c2b9aa
            n.drawOval(x-15f,y-2f,x-7f,y+1f,p)
            if(j==2) {
                p.color = 0x44fff1b0
                polygon(n,p,x+9f,y-21f,x+35f,y-7f,x+18f,y-5f)
            }
        }
    }
    fun traffic(n: NativeCanvas,p: Paint,t: Double,foreground: Boolean) {
        val lane=if(foreground) 1 else 0
        val y=lanes[lane]
        // Four vehicle designs, alternating directions in separate lanes.
        for(i in 0..2) {
            val vehicle = engine.vehicle(t, lane, i)
            val kind = vehicle.kind
            val bus=kind==0; val taxi=kind==1; val police=kind==3
            val w=vehicle.width
            val h=vehicle.height
            val x=vehicle.x
            val depthScale=vehicle.scale
            n.save()
            n.translate(x,y+wave(t*5+i)*.65f)
            n.scale(depthScale,depthScale)
            p.style=Paint.Style.FILL
            p.color=0x55070910; n.drawOval(-2f,-2f,w+3f,4f,p)
            p.color=when(kind){0->0xff647c91.toInt();1->0xffdca52e.toInt();3->0xffd2d5d8.toInt();else->0xff514a50.toInt()}
            n.drawRoundRect(0f,-h,w,0f,4f,4f,p)
            p.color=0xff252c35.toInt()
            n.drawRect(1f,-4f,w-1f,-1f,p)
            if(bus) {
                p.color=0xff8b9ba7.toInt(); n.drawRect(3f,-h-3f,w-3f,-h,p)
                n.drawRect(14f,-h-5f,38f,-h-3f,p)
                p.color=0xff172b3b.toInt()
                for(j in 0..6) n.drawRect(5f+j*12f,-h+2f,14f+j*12f,-h+11f,p)
                p.color=0xffe1ad72.toInt(); p.textSize=5f
                n.drawText("BX  /  CITY",22f,-7f,p)
            } else {
                p.color=0xff343c46.toInt(); n.drawRoundRect(11f,-h-7f,39f,-h+2f,4f,4f,p)
                p.color=0xff182c3c.toInt(); n.drawRoundRect(15f,-h-5f,35f,-h+1f,2f,2f,p)
                if(taxi) { p.color=0xffffd579.toInt(); n.drawRect(20f,-h-10f,31f,-h-7f,p) }
                if(police) {
                    p.color=0xff344d70.toInt(); n.drawRect(1f,-8f,w-1f,-4f,p)
                    val red=sin(t*13)>0
                    p.color=if(red) 0xffff4242.toInt() else 0xff613238.toInt()
                    n.drawRect(19f,-h-9f,25f,-h-7f,p)
                    p.color=if(!red) 0xff559dff.toInt() else 0xff344a68.toInt()
                    n.drawRect(25f,-h-9f,31f,-h-7f,p)
                    p.color=if(red) 0x55ff3838 else 0x55478aff
                    n.drawOval(4f,-2f,w+8f,5f,p)
                }
            }
            p.color=0xff8c969e.toInt(); n.drawRect(0f,-3f,4f,-1f,p); n.drawRect(w-4f,-3f,w,-1f,p)
            for(j in 0..1) {
                val wheel=if(j==0) 10f else w-10f
                p.color=0xff10151c.toInt(); n.drawCircle(wheel,0f,4f,p)
                p.color=0xff82909a.toInt(); n.drawCircle(wheel,0f,1.8f,p)
                p.color=0xff343c44.toInt()
                val spin=wave(t*18)*1.5f
                n.drawLine(wheel-spin,-1.4f,wheel+spin,1.4f,p)
            }
            p.color=0xffffdc99.toInt(); n.drawRect(w-3f,-h+3f,w,-h+7f,p)
            p.color=0xffe04c48.toInt(); n.drawRect(0f,-h+3f,3f,-h+7f,p)
            p.color=0x33ffe3a0
            polygon(n,p,w,-h+3f,w+29f,2f,w+13f,4f,w,-h+7f)
            p.color=-1; pool(n,p,w+5f,3f,22f,4f)
            n.restore()
        }
    }
    fun atmosphere(n: NativeCanvas, p: Paint, t: Double) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = .7f
        for (i in 0 until 24) {
            val q = ((t * .65 + i * .173) % 1.0).toFloat()
            val x = ((i * 83 + 29) % 530).toFloat()
            val y = 326f + (i * 17 % 37)
            p.color = ((75f * (1f-q)).toInt() shl 24) or 0x00c0d5e5
            val w = 2f + q * 10f
            n.drawOval(x-w,y-w*.22f,x+w,y+w*.22f,p)
        }
        p.style = Paint.Style.FILL
        for (i in 0 until 8) {
            val q = ((t * .19 + i * .127) % 1.0).toFloat()
            val x = 38f + i * 2f + sin(t + i).toFloat() * 5f
            p.color = ((34f * (1f-q)).toInt() shl 24) or 0x00c6d9e5
            n.drawOval(x-3f-q*7f,325f-q*24f,x+3f+q*7f,329f-q*24f,p)
        }
        p.color = ((22 + 10 * sin(t * 1.7)).toInt() shl 24) or 0x005cecff
        n.drawOval(373f,154f,443f,168f,p)
        p.style = Paint.Style.FILL
    }
    // Fixed-camera screen-space grade and soft light shafts. These are
    // 2D compositing effects, not a physically based volumetric renderer.
    private val grade = android.graphics.LinearGradient(0f,0f,0f,440f,
        intArrayOf(0x18344b76,0x00344b76,0x14362232),floatArrayOf(0f,.55f,1f),
        android.graphics.Shader.TileMode.CLAMP)
    private val shaft = android.graphics.RadialGradient(0f,0f,1f,0x44ffd18a,
        0x00ffd18a,android.graphics.Shader.TileMode.CLAMP)
    fun screenGrade(n: NativeCanvas,p: Paint,t: Double) {
        p.style=Paint.Style.FILL
        p.color=-1; p.shader=grade
        n.drawRect(0f,0f,530f,440f,p); p.shader=null
        // Light scattering around fixed street lamps, clipped to the scene.
        for (i in 0..2) {
            val x=52f+i*207f
            matrix.reset(); matrix.setScale(32f,56f)
            matrix.postTranslate(x,221f+sin(t*.4+i).toFloat()*2f)
            shaft.setLocalMatrix(matrix); p.shader=shaft
            n.drawOval(x-32f,165f,x+32f,277f,p); p.shader=null
        }
        p.color=-1
    }
    // Distant stylized street action: flashes, light streaks and sparks only.
    // No person is struck; no injury or gore is depicted.
    fun actionEffects(n: NativeCanvas, p: Paint, t: Double) {
        val beat = (t % 8.0).toFloat()
        val flash = when {
            beat in 1.10f..1.28f -> 1f - (beat - 1.10f) / .18f
            beat in 4.65f..4.82f -> 1f - (beat - 4.65f) / .17f
            else -> 0f
        }
        if (flash > 0f) {
            val x = if (beat < 3f) 76f else 454f
            val y = if (beat < 3f) 229f else 244f
            p.style = Paint.Style.FILL
            p.color = (0x55 * flash).toInt().shl(24) or 0x00ff9a42
            n.drawCircle(x, y, 15f + flash * 10f, p)
            p.color = (0xff * flash).toInt().shl(24) or 0x00ffd16a
            n.drawCircle(x, y, 4f + flash * 4f, p)
            p.color = (0xff * flash).toInt().shl(24) or 0x00fff0bf
            path.reset()
            path.moveTo(x, y); path.lineTo(x - 7f, y - 3f); path.lineTo(x - 19f, y - 1f)
            path.lineTo(x - 6f, y + 3f); path.close()
            n.drawPath(path, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.4f
            p.color = (0xaa * flash).toInt().shl(24) or 0x00ffc36d
            n.drawLine(x + 3f, y, x + (if (x < 200f) 52f else -48f), y + 19f, p)
            p.style = Paint.Style.FILL
        }
        val sparkPhase = (t * 1.7) % 1.0
        if (sparkPhase < .12) {
            val x = if ((t.toInt() / 5) % 2 == 0) 105f else 420f
            val y = 304f
            val fade = (1f - sparkPhase.toFloat() / .12f).coerceIn(0f, 1f)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1f
            p.color = (0xcc * fade).toInt().shl(24) or 0x00ffb45e
            for (i in 0..3) {
                val dx = (i - 1.5f) * 4f
                n.drawLine(x, y, x + dx, y - (5f + i % 2 * 4f) * fade, p)
            }
            p.style = Paint.Style.FILL
        }
    }

    fun rain(n: NativeCanvas,p: Paint,t: Double) {
        p.style=Paint.Style.STROKE
        val gust=wave(t*.45)*5f
        for(layer in 0..2) {
            p.color=when(layer){0->0x338da6bd;1->0x559fb6c9;else->0x669bb2c8}
            p.strokeWidth=.45f+layer*.25f
            for(i in 0 until 42) {
                val x=((i*79+layer*43+t*(18+layer*8))%570).toFloat()-20f
                val y=((i*47+layer*71+t*(85+layer*24))%450).toFloat()
                n.drawLine(x,y,x-3f-gust,y+7f+layer*3f,p)
            }
        }
        // Live fixed-step rigid spheres, projected onto the street plane.
        debris.draw(n, p, t)
        // Analytic 3D ballistic droplets: gravity, ground contact and damped
        // rebound. Evaluate from scene time so pause/replay never changes the result.
        p.style=Paint.Style.STROKE; p.strokeWidth=.65f
        for (i in 0 until 28) {
            val age=((t*1.8+i*.137)%1.0).toFloat()
            val x=((i*83+31)%530).toFloat()
            val y=315f+(i*17%20)
            p.color=(((100*(1f-age)).toInt()) shl 24) or 0x00c7d9e6
            for (side in -1..1 step 2) {
                val drop = engine.splash(age, side, i)
                val px = x + drop.x + drop.z * .3f
                val py = y - drop.y + drop.z * .15f
                n.drawLine(px,py,px-side*.7f,py+.6f,p)
            }
        }
        p.style=Paint.Style.FILL
    }
}

/** Architectural detail over the bundled illustration; all units are scene units. */
private class DistrictArt {
    private val path = android.graphics.Path()
    private val glow = android.graphics.RadialGradient(0f,0f,1f,0x66ffbb66,0x00ffbb66,android.graphics.Shader.TileMode.CLAMP)
    private val matrix = android.graphics.Matrix()
    private fun halo(n: NativeCanvas,p: Paint,x: Float,y: Float,w: Float,h: Float) {
        matrix.reset(); matrix.setScale(w,h); matrix.postTranslate(x,y)
        glow.setLocalMatrix(matrix); p.color=-1; p.shader=glow
        n.drawOval(x-w,y-h,x+w,y+h,p); p.shader=null
    }
    private fun shape(n: NativeCanvas,p: Paint,x: Float,y: Float,x2: Float,y2: Float,x3: Float,y3: Float) {
        path.reset(); path.moveTo(x,y); path.lineTo(x2,y2); path.lineTo(x3,y3); path.close(); n.drawPath(path,p)
    }
    private fun building(n: NativeCanvas,p: Paint,x: Float,top: Float,w: Float,bottom: Float,t: Double) {
        p.style=Paint.Style.FILL
        p.color=0xff39282b.toInt(); n.drawRect(x,top,x+w,bottom,p)
        p.color=0xff513439.toInt(); n.drawRect(x+3f,top+4f,x+w-3f,bottom,p)
        // Brick courses and mortar, clipped to the facade.
        n.save(); n.clipRect(x,top,x+w,bottom)
        p.color=0xff38292d.toInt(); p.strokeWidth=.65f
        var row=0; var y=top+5f
        while(y<bottom) {
            n.drawLine(x,y,x+w,y,p)
            var bx=x+(if(row%2==0) 0f else 7f)
            while(bx<x+w) { n.drawLine(bx,y,bx,y+5f,p); bx+=14f }
            y+=5f; row++
        }
        var floor=0; y=top+13f
        while(y+19f<bottom-20f) {
            var col=0; var wx=x+7f
            while(wx+12f<x+w-3f) {
                p.color=0xff211e28.toInt(); n.drawRect(wx-2f,y-2f,wx+14f,y+19f,p)
                p.color=if ((floor+col)%3==0 && sin(t*.7+floor*2+col)>-.93) 0xffb37b45.toInt() else 0xff243340.toInt()
                n.drawRect(wx,y,wx+12f,y+16f,p)
                p.color=0xff4c4140.toInt(); n.drawLine(wx+6f,y,wx+6f,y+16f,p); n.drawLine(wx,y+8f,wx+12f,y+8f,p)
                // Window glass, curtains, recessed frames and reflected light.
                p.color=0x667e9bb0.toInt(); n.drawRect(wx+1f,y+1f,wx+3f,y+7f,p)
                p.color=0x553b2929.toInt(); n.drawRect(wx+9f,y+1f,wx+11f,y+15f,p)
                p.color=0x88e6bb85.toInt(); n.drawLine(wx+1f,y+1f,wx+10f,y+1f,p)
                p.color=0xff74605b.toInt(); n.drawRect(wx-2f,y+17f,wx+14f,y+19f,p)
                p.color=0xff26242b.toInt(); n.drawRect(wx-2f,y+19f,wx+14f,y+20f,p)
                wx+=23f; col++
            }
            y+=31f; floor++
        }
        // Fire escape platforms and ladder.
        p.color=0xff171d25.toInt(); p.strokeWidth=1.5f
        var fy=top+43f
        while(fy<bottom-24f) {
            n.drawLine(x+4f,fy,x+w-4f,fy,p); n.drawLine(x+4f,fy-8f,x+w-4f,fy-8f,p)
            var rail=x+4f
            while(rail<x+w-4f) { n.drawLine(rail,fy-8f,rail,fy,p); rail+=6f }
            n.drawLine(x+w-17f,fy,x+w-25f,fy+25f,p)
            n.drawLine(x+w-10f,fy,x+w-18f,fy+25f,p)
            for(k in 1..5) n.drawLine(x+w-17f-k*1.6f,fy+k*5f,x+w-10f-k*1.6f,fy+k*5f,p)
            fy+=31f
        }
        n.restore()
        p.color=0xff26232a.toInt(); n.drawRect(x-2f,top-4f,x+w+2f,top+2f,p)
        n.drawRect(x+w*.25f,top-12f,x+w*.55f,top-4f,p)
        n.drawRect(x+w*.65f,top-18f,x+w*.86f,top-4f,p)
    }
    fun draw(n: NativeCanvas,p: Paint,t: Double) {

        p.style=Paint.Style.FILL
        p.color=0xff111e35.toInt(); n.drawRect(0f,0f,530f,105f,p)
        // Layered star field: deterministic positions with gentle per-star twinkle.
        for (i in 0..57) {
            val x = ((i * 97 + 23) % 520).toFloat() + sin(t * .24 + i * 1.7).toFloat() * .65f
            val y = 7f + ((i * 43) % 91).toFloat()
            val shimmer = (0.42f + 0.58f * ((sin(t * 1.35 + i * 2.17).toFloat() + 1f) * .5f))
            val alpha = (105f + 145f * shimmer).toInt().coerceIn(0, 250)
            p.color = (alpha shl 24) or 0x00dcecff
            n.drawCircle(x, y, if (i % 9 == 0) 1.45f else .72f, p)
            if (i % 13 == 0) {
                p.color = (38 shl 24) or 0x00a8cfff
                n.drawCircle(x, y, 3.2f, p)
            }
        }
        halo(n,p,170f,55f,47f,39f)
        p.color=0xffc8d6df.toInt(); n.drawCircle(170f,55f,17f,p)
        p.color=0x553a4d63
        for(i in 0..5) n.drawOval(15f+i*85f,18f+(i%3)*12f,140f+i*85f,26f+(i%3)*12f,p)
        for(i in 0..13) {
            val x=i*39f; val top=76f+(i%4)*8f
            p.color=0xff202b3a.toInt(); n.drawRect(x,top,x+34f,147f,p)
            p.color=0xff92764f.toInt()
            for(j in 0..2) n.drawRect(x+5f+j*9f,top+8f,x+8f+j*9f,top+11f,p)
        }
        // Edge facades leave the center skyline, original portrait and scene visible.
        building(n,p,0f,105f,77f,246f,t)
        building(n,p,447f,91f,83f,251f,t)
        p.style=Paint.Style.FILL
        // Corner deli, illuminated sign and shutter.
        p.color=0xff20242a.toInt(); n.drawRect(437f,214f,530f,252f,p)
        p.color=0xff68442d.toInt(); n.drawRect(442f,225f,525f,249f,p)
        p.color=0xffc68a4c.toInt(); n.drawRect(447f,228f,484f,247f,p)
        // Recessed deli entrance: pedestrian destination at x=465.
        p.color=0xff24212a.toInt(); n.drawRect(456f,228f,474f,251f,p)
        p.color=0xff735238.toInt(); n.drawRect(459f,230f,471f,249f,p)
        p.color=0xffd7b176.toInt(); n.drawRect(468f,240f,470f,243f,p)
        p.color=0xff29343a.toInt(); n.drawRect(489f,228f,522f,249f,p)
        p.color=0xff647079.toInt()
        for(i in 0..5) n.drawLine(490f,230f+i*3f,521f,230f+i*3f,p)
        p.color=0xff321f24.toInt(); n.drawRect(437f,211f,530f,225f,p)
        p.color=0xffffcc72.toInt(); p.textSize=9f; p.typeface=android.graphics.Typeface.DEFAULT_BOLD
        n.drawText("24 HR  DELI",445f,221f,p)
        p.color=0xffa4e4e8.toInt(); p.textSize=5f; n.drawText("ICE COLD",492f,246f,p)
        halo(n,p,466f,250f,43f,11f)
        // Wires and hanging sneakers.
        p.color=0xff191e29.toInt(); p.strokeWidth=1.4f
        n.drawLine(332f,82f,530f,112f,p); n.drawLine(338f,87f,530f,117f,p)
        n.drawLine(427f,97f,423f,110f,p); n.drawLine(427f,97f,435f,111f,p)
        n.drawRoundRect(416f,109f,428f,114f,2f,2f,p); n.drawRoundRect(432f,110f,444f,115f,2f,2f,p)

        p.style=Paint.Style.FILL
        p.color=0xff303b46.toInt(); n.drawRect(0f,270f,530f,307f,p)
        p.color=0xffb39a60.toInt()
        for(i in 0..9) n.drawRect(i*53f,286f,i*53f+25f,287.5f,p)
        p.color=0xff89949e.toInt()
        for(i in 0..6) n.drawRect(205f+i*13f,301f,212f+i*13f,307f,p)
        p.color=0xff4a4a4f.toInt(); n.drawRect(0f,308f,530f,324f,p)
        p.color=0xff69717a.toInt(); n.drawLine(0f,308f,530f,308f,p)
        // Wet asphalt glints, broken pavement seams and scattered street litter.
        // Deterministic marks keep the illustration stable across the 210-second loop.
        p.style=Paint.Style.FILL
        for(i in 0..72) {
            val x=((i*83+19)%527).toFloat()
            val y=272f+((i*17)%35)
            p.color=if(i%3==0) 0x558ca0ae else 0x44303843
            n.drawLine(x,y,x+3f+(i%6),y-.6f,p)
        }
        for(i in 0..25) {
            val x=((i*71+9)%528).toFloat()
            val y=310f+(i%4)*3f
            p.color=0xff202731.toInt()
            n.drawLine(x,y,x+5f,y+1f,p)
            n.drawLine(x+5f,y+1f,x+8f,y-1f,p)
            if(i%3==0) {
                p.color=0xffb6a38c.toInt()
                n.drawRect(x+2f,y-1f,x+4f,y,p)
            }
        }
        // Curb barrel and fire; rising embers.
        p.color=0xff34343a.toInt(); n.drawRoundRect(503f,289f,522f,310f,3f,3f,p)
        p.color=0xff5e4c42.toInt(); n.drawLine(504f,295f,521f,295f,p); n.drawLine(504f,304f,521f,304f,p)
        val flick=(sin(t*9)*2).toFloat()
        p.color=0xfff28b37.toInt(); shape(n,p,505f,291f,512f,277f+flick,520f,291f)
        p.color=0xffffcb62.toInt(); shape(n,p,509f,291f,514f,282f-flick,517f,291f)
        halo(n,p,513f,289f,22f,15f)
        p.color=0xffefaa5b.toInt()
        for(i in 0..7) {
            val q=((t*0.55+i*.137)%1.0).toFloat()
            n.drawCircle(508f+i*1.4f+sin(t+i).toFloat()*2f,287f-q*23f,1f-q*.7f,p)
        }
        // Manhole, steam wisps and wet pavement ripples.
        p.color=0xff303b46.toInt(); n.drawOval(25f,325f,64f,332f,p)
        p.color=0x667d8e9a; p.strokeWidth=1f
        for(i in 0..4) n.drawLine(31f+i*6f,327f,35f+i*6f,330f,p)
        p.style=Paint.Style.STROKE
        for(i in 0..5) {
            val q=((t*.22+i*.16)%1.0).toFloat()
            val x=37f+i*3f+sin(t+i).toFloat()*4f
            p.color=((65*(1f-q)).toInt() shl 24) or 0x00c6d4df
            path.reset(); path.moveTo(x,326f-q*27f); path.quadTo(x-8f,319f-q*27f,x+2f,312f-q*27f)
            n.drawPath(path,p)
        }
        p.style=Paint.Style.FILL
    }
}


/**
 * Fixed-camera scene simulation. The renderer and crossing planner share
 * vehicle positions and dimensions. This is not a GPU or rigid-body engine.
 */
internal class JeezySceneEngine {
    /** Scene-space 3D position; y is height above the ground. */
    data class Point(val x: Float, val y: Float, val z: Float)

    /** Ballistic flight followed by a damped ground rebound, in scene units. */
    fun splash(age: Float, side: Int, seed: Int): Point {
        val t = age.coerceIn(0f, 1f)
        val vx = side * (2.2f + (seed % 5) * .22f)
        val vz = ((seed % 3) - 1) * .45f
        val vy = 4.8f + (seed % 4) * .2f
        val gravity = 12f
        val impact = 2f * vy / gravity
        val flight = t.coerceAtMost(impact)
        val rebound = (t - impact).coerceAtLeast(0f)
        val height = if (rebound == 0f) {
            vy * flight - .5f * gravity * flight * flight
        } else {
            (.35f * vy * rebound - .5f * gravity * rebound * rebound).coerceAtLeast(0f)
        }
        val slide = flight + rebound * .45f
        return Point(vx * slide, height, vz * slide)
    }

    data class Vehicle(val kind: Int, val x: Float, val width: Float,
                       val height: Float, val scale: Float)

    fun vehicle(time: Double, lane: Int, index: Int): Vehicle {
        require(lane in 0..1 && index in 0..2)
        val kind = (index + lane * 2) % 4
        val bus = kind == 0
        val speed = if (bus) 24.0 else 34.0
        val distance = time * speed + index * 251 + lane * 127
        val wrapped = ((distance % 900.0) + 900.0) % 900.0
        return Vehicle(kind, wrapped.toFloat() - 110f,
            if (bus) 94f else 55f, if (bus) 23f else 13f,
            if (lane == 1) 1f else .88f)
    }
}
