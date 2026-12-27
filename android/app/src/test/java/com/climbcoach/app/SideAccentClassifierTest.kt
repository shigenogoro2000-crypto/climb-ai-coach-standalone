package com.climbcoach.app

import org.junit.Assert.*
import org.junit.Test

class SideAccentClassifierTest {
    @Test fun detectsBlueSideFromDominantBlueAccent() {
        val result = SideAccentClassifier.classify(210, 14)
        assertEquals("blue", result?.first)
        assertTrue((result?.second ?: 0f) >= 0.90f)
    }

    @Test fun detectsRedSideFromDominantRedAccent() {
        val result = SideAccentClassifier.classify(0, 165)
        assertEquals("red", result?.first)
    }

    @Test fun refusesWeakOrMixedColorEvidence() {
        assertNull(SideAccentClassifier.classify(4, 5))
        assertNull(SideAccentClassifier.classify(40, 35))
    }

    @Test fun sideDetectionRequiresTwoConsistentFramesAndRetainsConfirmedSide() {
        val stabilizer = SideDetectionStabilizer(requiredSamples = 2)
        assertNull(stabilizer.observe("blue", 0.94f))
        assertEquals("blue", stabilizer.observe("blue", 0.92f)?.first)
        assertEquals("blue", stabilizer.observe(null, 0f)?.first)
        assertEquals("blue", stabilizer.observe("red", 0.91f)?.first)
        assertEquals("red", stabilizer.observe("red", 0.93f)?.first)
    }
}
