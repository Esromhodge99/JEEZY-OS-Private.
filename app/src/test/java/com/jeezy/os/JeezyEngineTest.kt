package com.jeezy.os

import org.junit.Assert.*
import org.junit.Test

class JeezyEngineTest {
    @Test fun rigKeepsBothBoneLengthsForReachableTarget() {
        val k = TwoBoneRig.solve(.91f, 0f, .15f, .1f, .43f, .43f)
        fun length(y: Float, z: Float) = kotlin.math.sqrt(y*y+z*z)
        assertEquals(.43f, length(k.height-.91f, k.depth), .001f)
        assertEquals(.43f, length(k.height-.15f, k.depth-.1f), .001f)
    }
    @Test fun rigHandlesCoincidentAndUnreachableTargets() {
        val same = TwoBoneRig.solve(0f, 0f, 0f, 0f, .43f, .43f)
        assertTrue(same.height.isFinite() && same.depth.isFinite())
        val far = TwoBoneRig.solve(0f, 0f, -10f, 0f, .43f, .43f)
        assertTrue(kotlin.math.abs(far.height) <= .43f)
    }
    @Test fun trafficIsDeterministicAndWraps() {
        val engine = JeezySceneEngine()
        assertEquals(engine.vehicle(0.0, 0, 0), engine.vehicle(37.5, 0, 0))
        assertEquals(engine.vehicle(12.0, 1, 2), engine.vehicle(12.0, 1, 2))
    }
    @Test fun splashStaysAboveGround() {
        val engine = JeezySceneEngine()
        for (i in 0..100) {
            val p = engine.splash(i / 100f, 1, 3)
            assertTrue(p.y >= 0f)
            assertTrue(p.x >= 0f)
        }
    }
}
