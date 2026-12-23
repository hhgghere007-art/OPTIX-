package com.nexora.optix

import org.junit.Assert.*
import org.junit.Test

class PoseMatchTest {
    @Test fun everyReferenceMatchesItself() {
        for (pose in POSES) for (target in pose.people) {
            val result = match(target, target)
            assertEquals(result.total, result.aligned)
            assertNull(result.tip)
        }
    }

    @Test fun hiddenJointsAreNotScored() =
        assertEquals(0, match(List(12) { null }, POSES.first().people.first()).compared)

    @Test fun loweredArmAsksToRaise() {
        val target = POSES.first { it.name == "Arms raised" }.people.first()
        val live = POSES.first { it.name == "Relaxed stand" }.people.first()
        assertTrue(match(live, target).tip!!.startsWith("Raise"))
    }
}
