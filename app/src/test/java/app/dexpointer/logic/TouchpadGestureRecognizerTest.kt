package app.dexpointer.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadGestureRecognizerTest {
    private fun recognizer() = TouchpadGestureRecognizer(
        touchSlopPx = 10f,
        dragHoldMs = 320L,
        rightClickHoldMs = 900L,
    )

    private fun imeRecognizer() = recognizer().also { it.setDragArmEnabled(false) }

    private fun sample(
        count: Int = 1,
        x: Float = 100f,
        y: Float = 100f,
        span: Float = 0f,
        time: Long = 0L,
    ) = PadSample(count, x, y, span, time)

    @Test
    fun singleTapIsLeftClick() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        val actions = pad.onUp(sample(time = 80))
        assertEquals(listOf(PadActionType.LEFT_CLICK), actions.map { it.type })
    }

    @Test
    fun doubleTapIsDoubleClick() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        pad.onUp(sample(time = 60))
        pad.onDown(sample(time = 140))
        val actions = pad.onUp(sample(time = 190))
        assertEquals(listOf(PadActionType.DOUBLE_CLICK), actions.map { it.type })
    }

    @Test
    fun holdArmsDragBeforeRightClick() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        assertTrue(pad.onHoldTick(200).isEmpty())
        assertEquals(listOf(PadActionType.DRAG_READY), pad.onHoldTick(320).map { it.type })
        assertTrue(pad.onHoldTick(500).isEmpty())
        assertEquals(listOf(PadActionType.RIGHT_CLICK), pad.onHoldTick(900).map { it.type })
        assertTrue(pad.onUp(sample(time = 960)).isEmpty())
    }

    @Test
    fun longHoldDragKeepsEmittingMovesForManySeconds() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        pad.onHoldTick(320)
        val start = pad.onMove(sample(x = 120f, y = 100f, time = 360))
        assertEquals(PadActionType.DRAG_START, start.first().type)
        var time = 360L
        var x = 120f
        repeat(30) {
            time += 400L
            x += 4f
            val moved = pad.onMove(sample(x = x, y = 108f, time = time))
            assertEquals(listOf(PadActionType.DRAG_MOVE), moved.map { it.type })
        }
        assertTrue(time - 360L >= 12_000L)
        val end = pad.onUp(sample(x = x, y = 108f, time = time + 20L))
        assertEquals(listOf(PadActionType.DRAG_END), end.map { it.type })
    }

    @Test
    fun verticalReversalKeepsDraggingAndDoesNotEndNearTheStart() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        pad.onHoldTick(320)
        val start = pad.onMove(sample(x = 100f, y = 140f, time = 360))
        assertEquals(PadActionType.DRAG_START, start.first().type)
        val up = pad.onMove(sample(x = 100f, y = 90f, time = 400))
        assertEquals(listOf(PadActionType.DRAG_MOVE), up.map { it.type })
        assertTrue(up.single().dy < 0f)
        val turn = pad.onMove(sample(x = 100f, y = 90f, time = 416))
        assertEquals(listOf(PadActionType.DRAG_MOVE), turn.map { it.type })
        assertEquals(0f, turn.single().dy, 0f)
        val down = pad.onMove(sample(x = 100f, y = 130f, time = 450))
        assertEquals(listOf(PadActionType.DRAG_MOVE), down.map { it.type })
        assertTrue(down.single().dy > 0f)
        val backNearStart = pad.onMove(sample(x = 100f, y = 104f, time = 490))
        assertEquals(listOf(PadActionType.DRAG_MOVE), backNearStart.map { it.type })
        val end = pad.onUp(sample(x = 100f, y = 104f, time = 520))
        assertEquals(listOf(PadActionType.DRAG_END), end.map { it.type })
    }

    @Test
    fun slightlyLongKeyHoldReleasesAsOneClick() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        assertEquals(listOf(PadActionType.DRAG_READY), pad.onHoldTick(320).map { it.type })
        val release = pad.onUp(sample(time = 360))
        assertEquals(listOf(PadActionType.LEFT_CLICK), release.map { it.type })
        assertTrue(release.none { it.type == PadActionType.DRAG_START || it.type == PadActionType.DRAG_END })
    }

    @Test
    fun imeTouchDownThenImmediateMoveMovesTheCursor() {
        val pad = imeRecognizer()
        pad.onDown(sample(time = 0))
        val actions = pad.onMove(sample(x = 140f, y = 110f, time = 40))
        assertEquals(listOf(PadActionType.MOVE), actions.map { it.type })
        assertTrue(pad.onUp(sample(x = 140f, y = 110f, time = 70)).isEmpty())
    }

    @Test
    fun imeTouchDownThenQuickLiftIsOneClick() {
        val pad = imeRecognizer()
        pad.onDown(sample(time = 0))
        val actions = pad.onUp(sample(time = 80))
        assertEquals(listOf(PadActionType.LEFT_CLICK), actions.map { it.type })
        assertTrue(actions.none { it.type == PadActionType.DRAG_START || it.type == PadActionType.DRAG_END })
    }

    @Test
    fun imeHoldPastDragArmThenLiftIsOneClick() {
        val pad = imeRecognizer()
        pad.onDown(sample(time = 0))
        assertTrue(pad.onHoldTick(320).isEmpty())
        val release = pad.onUp(sample(time = 360))
        assertEquals(listOf(PadActionType.LEFT_CLICK), release.map { it.type })
        assertTrue(release.none { it.type == PadActionType.DRAG_START || it.type == PadActionType.DRAG_END })
        assertTrue(release.none { it.type == PadActionType.DOUBLE_CLICK })
    }

    @Test
    fun imeHoldPastDragArmThenMoveAwayMovesTheCursorWithoutDragOrClick() {
        val pad = imeRecognizer()
        pad.onDown(sample(time = 0))
        assertTrue(pad.onHoldTick(320).isEmpty())
        val moved = pad.onMove(sample(x = 140f, y = 100f, time = 350))
        assertEquals(listOf(PadActionType.MOVE), moved.map { it.type })
        assertTrue(moved.none { it.type == PadActionType.DRAG_START || it.type == PadActionType.DRAG_MOVE })
        val release = pad.onUp(sample(x = 140f, y = 100f, time = 390))
        assertTrue(release.isEmpty())
        assertTrue(release.none { it.type == PadActionType.LEFT_CLICK || it.type == PadActionType.DOUBLE_CLICK })
        assertTrue(release.none { it.type == PadActionType.DRAG_END })
    }

    @Test
    fun imeMoveAfterAKeyClickStillMovesTheCursor() {
        val pad = imeRecognizer()
        pad.onDown(sample(time = 0))
        pad.onUp(sample(time = 60))
        pad.onDown(sample(time = 140))
        val moved = pad.onMove(sample(x = 140f, y = 100f, time = 170))
        assertEquals(listOf(PadActionType.MOVE), moved.map { it.type })
        assertTrue(pad.onUp(sample(x = 140f, y = 100f, time = 200)).isEmpty())
    }

    @Test
    fun holdThenDragStartsClickAndDrag() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        pad.onHoldTick(320)
        val actions = pad.onMove(sample(x = 130f, y = 100f, time = 360))
        assertEquals(PadActionType.DRAG_START, actions.first().type)
        assertEquals(PadActionType.DRAG_MOVE, actions[1].type)
        val end = pad.onUp(sample(x = 140f, time = 420))
        assertEquals(listOf(PadActionType.DRAG_END), end.map { it.type })
    }

    @Test
    fun quickMoveMovesCursorWithoutClicking() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        val actions = pad.onMove(sample(x = 140f, y = 110f, time = 40))
        assertEquals(listOf(PadActionType.MOVE), actions.map { it.type })
        assertTrue(pad.onUp(sample(x = 140f, y = 110f, time = 70)).isEmpty())
    }

    @Test
    fun twoFingerTapIsRightClickAndTwoFingerDragScrolls() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        pad.onPointerDown(sample(count = 2, span = 80f, time = 20))
        val tap = pad.onUp(sample(count = 2, span = 80f, time = 90))
        assertEquals(listOf(PadActionType.RIGHT_CLICK), tap.map { it.type })

        pad.onDown(sample(time = 200))
        pad.onPointerDown(sample(count = 2, y = 100f, span = 80f, time = 210))
        val scroll = pad.onMove(sample(count = 2, y = 150f, span = 80f, time = 260))
        assertEquals(PadActionType.SCROLL, scroll.single().type)
    }

    @Test
    fun threeFingerTapGoesBack() {
        val pad = recognizer()
        pad.onDown(sample(time = 0))
        pad.onPointerDown(sample(count = 3, time = 10))
        val actions = pad.onUp(sample(count = 3, time = 80))
        assertEquals(listOf(PadActionType.BACK), actions.map { it.type })
    }
}
