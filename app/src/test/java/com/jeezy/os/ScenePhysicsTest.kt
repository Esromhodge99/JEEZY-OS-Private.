package com.jeezy.os

import org.junit.Assert.*
import org.junit.Test

class ScenePhysicsTest {
    private fun v(x: Float,y: Float,z: Float=0f) = ScenePhysics.Vec(x,y,z)
    @Test fun floorBounce() {
        val b=ScenePhysics.Body(v(0f,.51f),v(0f,-3f),.5f,1f,.5f)
        ScenePhysics.step(listOf(b),.02f,0f)
        assertEquals(.5f,b.position.y,.0001f)
        assertEquals(1.5f,b.velocity.y,.0001f)
    }
    @Test fun staticBodyDoesNotMove() {
        val a=ScenePhysics.Body(v(0f,2f),v(0f,0f),.5f,0f)
        val b=ScenePhysics.Body(v(.8f,2f),v(-1f,0f),.5f,1f)
        ScenePhysics.step(listOf(a,b),.01f,0f)
        assertEquals(0f,a.position.x,.0001f)
        assertTrue(b.position.x>=1f)
        assertTrue(b.velocity.x>0f)
    }
}
