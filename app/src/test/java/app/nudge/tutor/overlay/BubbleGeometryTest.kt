package app.nudge.tutor.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class BubbleGeometryTest {
    private val portrait = Area(left = 0, top = 50, right = 1000, bottom = 1650) // 1000 x 1600
    private val size = 100
    private val margin = 10

    @Test
    fun rightEdgeTopAndBottom() {
        assertEquals(890 to 60, BubbleGeometry.position(portrait, size, margin, BubblePlacement(Edge.RIGHT, 0f)))
        assertEquals(890 to 1540, BubbleGeometry.position(portrait, size, margin, BubblePlacement(Edge.RIGHT, 1f)))
    }

    @Test
    fun leftEdgeMiddle() {
        assertEquals(10 to 800, BubbleGeometry.position(portrait, size, margin, BubblePlacement(Edge.LEFT, 0.5f)))
    }

    @Test
    fun fractionOutOfRangeIsClamped() {
        assertEquals(890 to 1540, BubbleGeometry.position(portrait, size, margin, BubblePlacement(Edge.RIGHT, 7f)))
    }

    @Test
    fun snapPicksNearestSide() {
        assertEquals(Edge.LEFT, BubbleGeometry.snap(portrait, size, margin, x = 300, y = 500).edge)
        assertEquals(Edge.RIGHT, BubbleGeometry.snap(portrait, size, margin, x = 600, y = 500).edge)
    }

    @Test
    fun snapClampsWhenDraggedOffScreen() {
        assertEquals(BubblePlacement(Edge.RIGHT, 1f), BubbleGeometry.snap(portrait, size, margin, x = 2000, y = 5000))
        assertEquals(BubblePlacement(Edge.LEFT, 0f), BubbleGeometry.snap(portrait, size, margin, x = -500, y = -500))
    }

    @Test
    fun placementSurvivesRotation() {
        val placement = BubbleGeometry.snap(portrait, size, margin, x = 890, y = 800) // halfway down
        val landscape = Area(left = 0, top = 50, right = 1600, bottom = 1050)
        assertEquals(1490 to 500, BubbleGeometry.position(landscape, size, margin, placement))
    }

    @Test
    fun tinyAreaDoesNotDivideByZero() {
        val tiny = Area(0, 0, 50, 50)
        assertEquals(BubblePlacement(Edge.LEFT, 0f), BubbleGeometry.snap(tiny, size, margin, x = -100, y = 0))
    }
}
