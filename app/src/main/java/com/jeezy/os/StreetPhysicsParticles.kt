package com.jeezy.os

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.floor

/** Small decorative spheres in world coordinates, projected onto the street.
 * Fixed time steps keep collisions independent of display refresh rate.
 */
internal class StreetPhysicsParticles {
    private val bodies = ArrayList<ScenePhysics.Body>()
    private var tick = 0
    private val dt = 1f / 60f
    private fun reset() {
        bodies.clear()
        for (i in 0 until 10) {
            val x = 28f + i * 2.4f
            bodies.add(ScenePhysics.Body(
                ScenePhysics.Vec(x, 1.2f + (i % 3) * .25f, (i % 2) * .4f),
                ScenePhysics.Vec((i % 5 - 2) * .8f, 1.4f + (i % 4) * .3f, .2f),
                .12f, 1f, .35f))
        }
        tick = 0
    }
    fun draw(canvas: Canvas, paint: Paint, time: Double) {
        // A short repeating cycle bounds catch-up work after app suspension.
        val target = floor((time % 3.0).coerceAtLeast(0.0) * 60.0).toInt()
        if (bodies.isEmpty() || target < tick) reset()
        while (tick < target) {
            ScenePhysics.step(bodies, dt)
            tick++
        }
        paint.style = Paint.Style.FILL
        for (b in bodies) {
            val x = b.position.x
            val ground = 324f + b.position.z * 2f
            val y = ground - b.position.y * 4f
            paint.color = 0x44070b10
            canvas.drawOval(x-1f,ground-.4f,x+1f,ground+.4f,paint)
            paint.color = 0xffa88a68.toInt()
            canvas.drawCircle(x,y,.65f,paint)
        }
    }
}
