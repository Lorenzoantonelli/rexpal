package com.rexpal.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeBackDecisionTest {
    @Test
    fun commitsWhenDraggedPastThreshold() {
        assertTrue(
            shouldCommitSwipeBack(
                offsetPx = 300f,
                widthPx = 1000f,
                velocityPxPerSec = 0f,
                minFlingOffsetPx = 60f,
                flingVelocityThresholdPx = 2200f,
            ),
        )
        assertFalse(
            shouldCommitSwipeBack(
                offsetPx = 200f,
                widthPx = 1000f,
                velocityPxPerSec = 500f,
                minFlingOffsetPx = 60f,
                flingVelocityThresholdPx = 2200f,
            ),
        )
    }

    @Test
    fun commitsOnRightwardFlingAfterMinimumDistance() {
        assertTrue(
            shouldCommitSwipeBack(
                offsetPx = 80f,
                widthPx = 1000f,
                velocityPxPerSec = 2600f,
                minFlingOffsetPx = 60f,
                flingVelocityThresholdPx = 2200f,
            ),
        )
        assertFalse(
            shouldCommitSwipeBack(
                offsetPx = 20f,
                widthPx = 1000f,
                velocityPxPerSec = 3000f,
                minFlingOffsetPx = 60f,
                flingVelocityThresholdPx = 2200f,
            ),
        )
        assertFalse(
            shouldCommitSwipeBack(
                offsetPx = 0f,
                widthPx = 1000f,
                velocityPxPerSec = 3000f,
                minFlingOffsetPx = 60f,
                flingVelocityThresholdPx = 2200f,
            ),
        )
    }
}
