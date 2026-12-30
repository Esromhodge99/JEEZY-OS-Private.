package com.jeezy.os

import kotlin.math.sqrt

/** Lightweight deterministic sphere physics in scene units. */
internal object ScenePhysics {
    data class Vec(val x: Float, val y: Float, val z: Float) {
        operator fun plus(b: Vec) = Vec(x+b.x,y+b.y,z+b.z)
        operator fun minus(b: Vec) = Vec(x-b.x,y-b.y,z-b.z)
        operator fun times(s: Float) = Vec(x*s,y*s,z*s)
        fun dot(b: Vec) = x*b.x+y*b.y+z*b.z
    }
    data class Body(var position: Vec, var velocity: Vec, val radius: Float,
                    val inverseMass: Float, val restitution: Float = .3f) {
        init { require(radius > 0f && inverseMass >= 0f && restitution in 0f..1f) }
    }
    fun step(bodies: List<Body>, dt: Float, gravity: Float = 9.81f, floor: Float = 0f) {
        require(dt > 0f && dt <= .05f)
        for (b in bodies) {
            if (b.inverseMass == 0f) continue
            b.velocity = b.velocity + Vec(0f,-gravity*dt,0f)
            b.position = b.position + b.velocity*dt
            if (b.position.y < floor+b.radius) {
                b.position = b.position.copy(y=floor+b.radius)
                if (b.velocity.y < 0f) b.velocity = b.velocity.copy(y=-b.velocity.y*b.restitution)
            }
        }
        for (i in bodies.indices) for (j in i+1 until bodies.size) {
            val a=bodies[i]; val b=bodies[j]
            val mass=a.inverseMass+b.inverseMass
            if (mass == 0f) continue
            val delta=b.position-a.position
            val distance=sqrt(delta.dot(delta))
            val penetration=a.radius+b.radius-distance
            if (penetration <= 0f) continue
            val normal=if(distance > .0001f) delta*(1f/distance) else Vec(1f,0f,0f)
            val correction=normal*(penetration/mass)
            a.position=a.position-correction*a.inverseMass
            b.position=b.position+correction*b.inverseMass
            val speed=(b.velocity-a.velocity).dot(normal)
            if (speed < 0f) {
                val impulse=normal*(-(1f+minOf(a.restitution,b.restitution))*speed/mass)
                a.velocity=a.velocity-impulse*a.inverseMass
                b.velocity=b.velocity+impulse*b.inverseMass
            }
        }
    }
}
