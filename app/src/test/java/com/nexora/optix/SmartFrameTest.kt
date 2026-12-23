package com.nexora.optix

import org.junit.Assert.*
import org.junit.Test

class SmartFrameTest {
    @Test fun noSubjectGivesNoAdvice() = assertNull(compose(emptyList(), null))

    @Test fun centredSubjectIsGood() =
        assertTrue(compose(listOf(Area("cat", 0.25f, 0.25f, 0.75f, 0.75f)), null)!!.good)

    @Test fun subjectFarRightAsksToMoveRight() =
        assertTrue("Move right" in compose(listOf(Area("cup", 0.7f, 0.3f, 1f, 0.7f)), null)!!.tips)

    @Test fun smallSubjectAsksToZoomIn() =
        assertTrue("Zoom in" in compose(listOf(Area("cup", 0.45f, 0.45f, 0.55f, 0.55f)), null)!!.tips)

    @Test fun peopleAreFramedAsGroup() {
        val advice = compose(listOf(
            Area("person", 0.1f, 0.2f, 0.3f, 0.9f), Area("person", 0.6f, 0.2f, 0.8f, 0.9f)), null)!!
        assertEquals("group", advice.subject.label)
    }
}
