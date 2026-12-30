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
    val reactionPath = remember { android.graphics.Path() }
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
            district.draw(n,p,cycle)
            fx.lighting(n,p,cycle)
            fx.ufo(n,p,cycle)
            fx.actors(n,p,cycle)
            streetMotion.progress = ((cycle % 2.0) / 2.0).toFloat()
            streetMotion.draw(n)
            fx.atmosphere(n,p,cycle)
            fx.rain(n,p,cycle)
            // Spy stays tucked behind the same trash can at the original right edge.
            // The optional speech reaction only lifts his head a few pixels smoothly.
            p.color = -1
            n.save()
            val spyLift = if (spyTalking) 20f + (sin(t * 5.0) * 2f).toFloat() else 0f
            n.translate(0f, -spyLift)
            n.drawBitmap(layers[5], null, rect, p)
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
            n.rotate((sin(t * 0.8) * 1.4).toFloat() + reactionTilt, 265f, 325f)
            val frame = if (elapsed % 4200L in 0L..140L) 3 else if (talking && elapsed % 300L < 150L) 4 else 2
            n.drawBitmap(layers[frame], null, rect, p)
            if (reaction.isNotEmpty() && !talking) drawReaction(n, p, reaction, reactionPath)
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
    val cx = 482f
    val eyeY = 359f
    val glance = (sin(time * 2.1) * 1.5).toFloat()
    paint.style = Paint.Style.FILL
    paint.color = 0xfff4e9d7.toInt()
    canvas.drawOval(cx - 11f, eyeY - 7f, cx + 1f, eyeY + 8f, paint)
    canvas.drawOval(cx + 2f, eyeY - 7f, cx + 14f, eyeY + 8f, paint)
    paint.color = 0xff19191c.toInt()
    canvas.drawOval(cx - 9f + glance, eyeY - 1f, cx - 4f + glance, eyeY + 6f, paint)
    canvas.drawOval(cx + 4f + glance, eyeY - 1f, cx + 9f + glance, eyeY + 6f, paint)
    paint.color = 0xff321d1c.toInt()
    val open = 2f + abs(sin(time * 16.0).toFloat()) * 5f
    canvas.drawOval(cx - 2f, 370f, cx + 9f, 370f + open, paint)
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



/** Scene coordinates: far sidewalk y=257..268; road lanes y=278,295;
 * near sidewalk y=308..324. Coordinates are in the shared 530x440 viewport. */
private class StreetFX {
    private val path = android.graphics.Path()
    private val glow = android.graphics.RadialGradient(0f,0f,1f,0x99ffd18a.toInt(),0x00ffd18a,android.graphics.Shader.TileMode.CLAMP)
    private val matrix = android.graphics.Matrix()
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
    fun actors(n: NativeCanvas,p: Paint,t: Double) {
        people(n,p,t,false)
        traffic(n,p,t,false)
        traffic(n,p,t,true)
        people(n,p,t,true)
    }
    fun people(n: NativeCanvas,p: Paint,t: Double, near: Boolean) {
        p.style=Paint.Style.FILL
        for(i in feet.indices) {
            if ((i>=2) != near) continue
            val y=feet[i]; val scale=.55f+(y-260f)*.007f
            val routeTime = (t + i * 8.3) % 35.0
            val direction = if (i % 2 == 0) 1f else -1f
            val progress = when {
                routeTime < 14.0 -> (routeTime / 14.0).toFloat() * .82f
                routeTime < 19.0 -> .82f
                else -> .82f + ((routeTime - 19.0) / 16.0).toFloat() * .18f
            }
            val baseX = if (direction > 0) -18f + progress * 566f else 548f - progress * 566f
            val idle = routeTime >= 14.0 && routeTime < 19.0
            val phase=t*(6.0+i*.55)+i
            val bob=if(idle) 0f else abs(wave(phase))*1.5f*scale; val stride=if(idle) 0f else wave(phase)*7f*scale
            p.color=0x66050810; n.drawOval(x-9f*scale,y-2f,x+9f*scale,y+3f*scale,p)
            p.color=0xff18212d.toInt()
            n.drawRoundRect(x-5f*scale+stride,y-19f*scale,x-1f*scale+stride,y,2f,2f,p)
            n.drawRoundRect(x+1f*scale-stride,y-19f*scale,x+5f*scale-stride,y,2f,2f,p)
            p.color=if(i%2==0) 0xff46566b.toInt() else 0xff694b43.toInt()
            n.drawRoundRect(x-7f*scale,y-35f*scale-bob,x+7f*scale,y-17f*scale-bob,3f,3f,p)
            p.color=0xff303847.toInt()
            n.drawRoundRect(x-10f*scale-stride*.5f,y-33f*scale-bob,x-6f*scale-stride*.5f,y-19f*scale-bob,2f,2f,p)
            n.drawRoundRect(x+6f*scale+stride*.5f,y-33f*scale-bob,x+10f*scale+stride*.5f,y-19f*scale-bob,2f,2f,p)
            p.color=0xffa4785b.toInt(); n.drawCircle(x,y-41f*scale-bob,6f*scale,p)
            p.color=0xff191b22.toInt(); n.drawArc(x-7f*scale,y-48f*scale-bob,x+7f*scale,y-35f*scale-bob,180f,180f,true,p)
        }
        if (near) chase(n,p,t)
        val a=(t%42.0).toFloat()-18f
        if(near && a in 0f..2.2f) {
            val wind=if(a<.7f) a/.7f else 0f
            val hit=if(a>=.7f && a<1f) 1f else 0f
            val recoil=if(a>=1f) ((a-1f)/1.2f).coerceIn(0f,1f) else 0f
            val x=110f; val y=318f
            p.color=0xff34303a.toInt()
            n.drawRoundRect(x-7f-wind*3f,y-27f,x+4f-wind*3f,y-9f,3f,3f,p)
            n.drawCircle(x-2f-wind*3f,y-32f,5f,p)
            n.drawRoundRect(x+12f+recoil*9f,y-27f,x+23f+recoil*9f,y-9f,3f,3f,p)
            n.drawCircle(x+17f+recoil*9f,y-32f,5f,p)
            p.strokeWidth=3f; n.drawLine(x+1f,y-23f,x+7f+hit*9f-wind*7f,y-26f,p)
            n.drawLine(x-4f,y-10f,x-7f,y,p); n.drawLine(x+2f,y-10f,x+5f,y,p)
            n.drawLine(x+15f+recoil*9f,y-10f,x+13f+recoil*12f,y,p)
            n.drawLine(x+21f+recoil*9f,y-10f,x+25f+recoil*12f,y,p)
            if(hit>0f) { p.color=0xaaffcf88.toInt(); n.drawCircle(x+13f,y-25f,4f,p) }
            if(recoil>0f) { p.color=0x66c5b6a0; n.drawOval(x+16f,y-4f,x+29f+recoil*8f,y+2f,p) }
        }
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
            p.color = 0xff202b39.toInt()
            p.strokeWidth = 3f
            n.drawLine(x,y-14f,x+stride,y,p)
            n.drawLine(x+2f,y-14f,x-stride,y,p)
            p.color = if(j==0) 0xff765347.toInt() else 0xff263e59.toInt()
            n.drawRoundRect(x-4f,y-31f-bob,x+6f,y-13f-bob,3f,3f,p)
            n.drawLine(x+3f,y-26f-bob,x+9f+stride,y-19f-bob,p)
            p.color = 0xffb78b6b.toInt()
            n.drawCircle(x+3f,y-36f-bob,5f,p)
            if(j>0) {
                p.color = 0xff24354b.toInt()
                n.drawRect(x-3f,y-42f-bob,x+9f,y-38f-bob,p)
            }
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
            val kind=(i+lane*2)%4
            val bus=kind==0; val taxi=kind==1; val police=kind==3
            val w=if(bus) 94f else 55f
            val h=if(bus) 23f else 13f
            val travel=((t*(if(bus) 24 else 34)+i*251+lane*127)%900).toFloat()
            val x=travel-110f
            val depthScale=if(foreground) 1f else .88f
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
                p.color=0xff74605b.toInt(); n.drawRect(wx-2f,y+17f,wx+14f,y+19f,p)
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
