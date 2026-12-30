package com.jeezy.os

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.*

/** Local articulated 3D figures, projected into the street's fixed camera.
 * Meshes are generated once; joint transforms and depth sorting animate each figure.
 */
internal class StreetPeople3D {
    private data class V(val x: Float, val y: Float, val z: Float)
    private data class Face(val a: V, val b: V, val c: V, val d: V, val shade: Float)
    private data class Poly(val points: FloatArray, val depth: Float, val color: Int)
    private val sphere = ArrayList<Face>()
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val polys = ArrayList<Poly>(500)
    private val coats = intArrayOf(0xff304b64.toInt(),0xff7a483b.toInt(),0xff343e48.toInt(),0xff556b55.toInt(),0xff9a773d.toInt(),0xff424359.toInt(),0xff633e48.toInt())
    private val skins = intArrayOf(0xff81543b.toInt(),0xffb77c55.toInt(),0xff593a2c.toInt(),0xffc48e68.toInt())
    init {
        fun v(lat: Float, lon: Float): V = V(cos(lat)*sin(lon), sin(lat), cos(lat)*cos(lon))
        for (j in 0 until 6) for (i in 0 until 10) {
            val a = -PI.toFloat()/2 + j*PI.toFloat()/6
            val b = a + PI.toFloat()/6
            val u = i*2*PI.toFloat()/10
            val w = u + 2*PI.toFloat()/10
            val mid = (u+w)/2
            val light = (0.68f + .22f*cos(mid-.6f)*cos((a+b)/2) + .13f*sin((a+b)/2)).coerceIn(.4f,1f)
            sphere.add(Face(v(a,u),v(a,w),v(b,w),v(b,u),light))
        }
    }
    private fun tint(c: Int, light: Float): Int {
        fun ch(shift: Int) = (((c shr shift) and 255)*light).toInt().coerceIn(0,255)
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
    private data class Pose(val id: Int, val direction: Int, val step: Int, val talking: Boolean, val headTurn: Int, val yawStep: Int)
    private val cache = android.util.LruCache<Pose, android.graphics.Bitmap>(96)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55e5b85c; style = Paint.Style.STROKE; strokeWidth = 1.35f }
    private val destination = android.graphics.RectF()
    fun draw(canvas: Canvas, x: Float, y: Float, scale: Float, stride: Float, bob: Float,
             moving: Boolean, talking: Boolean, id: Int, dir: Float, frame: Int, headYaw: Float = 0f) {
        val step = if (moving) ((stride / (7f * scale).coerceAtLeast(1f)) * 3f).roundToInt().coerceIn(-3, 3) else 0
        val yawStep = (headYaw.coerceIn(-0.82f, 0.82f) * 10f).roundToInt()
        val key = Pose(Math.floorMod(id, 14), if (dir < 0) -1 else 1, step, talking, if (talking) Math.floorMod(frame, 5) - 2 else 0, yawStep)
        val bitmap = cache.get(key) ?: android.graphics.Bitmap.createBitmap(128, 192, android.graphics.Bitmap.Config.ARGB_8888).also {
            render(Canvas(it), 64f, 180f, 2.4f, step * 7f * 2.4f / 3f, 0f, step != 0, talking, key.id, key.direction.toFloat(), key.headTurn + 2, key.yawStep / 10f)
            cache.put(key, it)
        }
        val ratio = scale / 2.4f
        val squash = 1f - (abs(stride) / (7f * scale).coerceAtLeast(1f)) * .025f
        destination.set(x - 64f * ratio, y - 180f * ratio - bob, x + 64f * ratio, y + 12f * ratio - bob)
        canvas.save()
        canvas.scale(1f + (1f - squash) * .35f, squash, x, y - 82f * ratio)
        // Warm gold rim edge separates dark coats from the navy street background.
        canvas.drawOval(destination.left + 43f * ratio, destination.top + 9f * ratio,
            destination.right - 43f * ratio, destination.bottom - 6f * ratio, rimPaint)
        canvas.drawBitmap(bitmap, null, destination, bitmapPaint)
        canvas.restore()
    }
    private fun render(canvas: Canvas, x: Float, y: Float, scale: Float, stride: Float, bob: Float,
             moving: Boolean, talking: Boolean, id: Int, dir: Float, frame: Int, headYaw: Float) {
        polys.clear()
        val unit = 58f*scale/1.85f
        val yaw = if (dir < 0) -.72f else .72f
        val cy = cos(yaw); val sy = sin(yaw)
        val skin = skins[Math.floorMod(id, skins.size)]
        val coat = coats[Math.floorMod(id, coats.size)]
        val pants = if (id%2==0) 0xff26323f.toInt() else 0xff353039.toInt()
        val hair = 0xff201b20.toInt()
        val shoe = 0xff191c24.toInt()
        val headTurn = if (talking) Math.floorMod(frame, 5) - 2 else 0
        // Coordinates are in metres; z points toward the camera.
        fun part(cx: Float, h: Float, z: Float, rx: Float, ry: Float, rz: Float, color: Int, tilt: Float = 0f, yaw: Float = 0f) {
            val ct=cos(tilt); val st=sin(tilt)
            fun transform(v: V): V {
                val rawX=v.x*rx
                val yy=v.y*ry
                val rawZ=v.z*rz
                val xx=rawX*cos(yaw)-rawZ*sin(yaw)
                val zz=rawX*sin(yaw)+rawZ*cos(yaw)
                val py=yy*ct-zz*st
                val pz=yy*st+zz*ct
                val rawLx=cx+xx
                val rawLz=z+pz
                val pivotDz=rawLz-lean
                val lx=rawLx*cos(yaw)-pivotDz*sin(yaw)
                val lz=lean+rawLx*sin(yaw)+pivotDz*cos(yaw)
                return V(lx*cy+lz*sy,h+py,lz*cy-lx*sy)
            }
            for (f in sphere) {
                val a=transform(f.a); val b=transform(f.b); val c=transform(f.c); val d=transform(f.d)
                val pts=FloatArray(8)
                val vs=arrayOf(a,b,c,d)
                var depth=0f
                for (i in 0..3) {
                    val v=vs[i]; depth+=v.z
                    pts[i*2]=x+v.x*unit
                    pts[i*2+1]=y-(v.y*0.97f+v.z*.22f)*unit-bob
                }
                polys.add(Poly(pts,depth*.25f,tint(color,f.shade)))
            }
        }
        val step = if (moving) (stride/(7f*scale).coerceAtLeast(1f)).coerceIn(-1f,1f) else 0f
        val lean = if (moving) .07f else 0f
        // Two-bone sagittal IK: solve the knee from hip and planted foot.
        // The bend is clamped to the reachable leg length.
        for (side in intArrayOf(-1,1)) {
            val sx=side*.115f
            val swing=step*side*.20f
            val lift=if (moving) abs(step)*.055f else 0f
            val hipH=.91f; val hipZ=0f
            val footH=.105f+lift; val footZ=swing
            val knee = TwoBoneRig.solve(hipH, hipZ, footH, footZ, .43f, .43f)
            val kneeH = knee.height
            val kneeZ = knee.depth
            fun limb(h1: Float,z1: Float,h2: Float,z2: Float,r: Float) {
                val dy=h2-h1; val zz=z2-z1
                val length=sqrt(dy*dy+zz*zz)
                val tilt=atan2(zz,dy)
                part(sx,(h1+h2)*.5f,(z1+z2)*.5f,r,length*.5f+.045f,r,pants,tilt)
            }
            limb(hipH,hipZ,kneeH,kneeZ,.10f)
            limb(kneeH,kneeZ,footH,footZ,.083f)
            part(sx,.075f+lift,footZ+.065f,.105f,.075f,.18f,shoe)
        }
        part(0f,.91f,0f,.23f,.20f,.15f,pants)
        part(0f,1.22f,lean,.27f,.35f,.17f,coat)
        part(0f,1.52f,lean,.105f,.12f,.10f,skin)
        // Jacket trim and shirt panel.
        part(0f,1.27f,lean+.155f,.052f,.23f,.024f,0xffb4a798.toInt())
        for (side in intArrayOf(-1,1)) {
            val sx=side*.27f
            val swing=if (moving) -step*side*.18f else 0f
            val handUp=if (talking && side==1) .15f else 0f
            part(sx,1.25f,lean+swing,.10f,.23f,.105f,coat,swing*2)
            part(sx,1.04f+handUp,lean+swing+.035f,.085f,.17f,.085f,coat,swing*2)
            part(sx,.89f+handUp,lean+swing+.05f,.072f,.09f,.065f,skin)
        }
        part(headTurn * .018f,1.70f,lean,.155f,.19f,.145f,skin,headTurn * .035f,headYaw)
        part(headTurn * .018f,1.83f,lean-.015f,.17f,.09f,.16f,hair,headTurn * .035f,headYaw)
        part(headTurn * .018f,1.69f,lean+.145f,.045f,.045f,.05f,skin,headTurn * .035f,headYaw)
        for (side in intArrayOf(-1,1)) {
            part(headTurn * .018f + side*.067f,1.73f,lean+.129f,.035f,.019f,.018f,hair,headTurn * .035f,headYaw)
        }
        if (id%3==0) {
            part(0f,1.84f,lean,.18f,.08f,.17f,coat)
            part(0f,1.81f,lean+.15f,.17f,.018f,.12f,coat)
        }
        polys.sortBy { it.depth }
        paint.style=Paint.Style.FILL
        for (poly in polys) {
            val p=poly.points
            path.reset(); path.moveTo(p[0],p[1])
            for (i in 1..3) path.lineTo(p[i*2],p[i*2+1])
            path.close(); paint.color=poly.color
            canvas.drawPath(path,paint)
        }
    }
}


/** Analytic two-link joint solver in the character's sagittal plane.
 * Targets outside the reach of the limb are clamped before solving.
 */
internal object TwoBoneRig {
    data class Joint(val height: Float, val depth: Float)
    fun solve(rootH: Float, rootZ: Float, targetH: Float, targetZ: Float,
              upper: Float, lower: Float): Joint {
        require(upper > 0f && lower > 0f)
        val dh = targetH - rootH
        val dz = targetZ - rootZ
        val raw = sqrt(dh * dh + dz * dz)
        val distance = raw.coerceIn(abs(upper - lower) + .0001f, upper + lower - .0001f)
        val uy = if (raw > .0001f) dh / raw else -1f
        val uz = if (raw > .0001f) dz / raw else 0f
        val along = ((upper * upper - lower * lower + distance * distance) /
            (2f * distance)).coerceIn(-upper, upper)
        val bend = sqrt((upper * upper - along * along).coerceAtLeast(0f))
        return Joint(rootH + uy * along + uz * bend, rootZ + uz * along - uy * bend)
    }
}
