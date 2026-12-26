package org.koitharu.kotatsu.reader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.reader.domain.StripPlanner.End
import org.koitharu.kotatsu.reader.domain.StripPlanner.Limits

class StripPlannerTest {

	/** Two screens of a strip. Everything is drawn over what was there before. */
	private class Drawing(private val background: Int = 255) {

		val luma = ByteArray(WIDTH * HEIGHT) { background.toByte() }

		operator fun set(x: Int, y: Int, value: Int) {
			if (x in 0 until WIDTH && y in 0 until HEIGHT) {
				luma[y * WIDTH + x] = value.toByte()
			}
		}

		/** Something busy, as any picture is, but not like writing. */
		fun panel(top: Int, bottom: Int, left: Int = 0, right: Int = WIDTH) = apply {
			for (y in top until bottom) {
				for (x in left until right) {
					this[x, y] = 70 + (x / 3 * 7 + y / 3 * 3) % 5 * 25
				}
			}
		}

		fun fill(top: Int, bottom: Int, value: Int) = apply {
			for (y in top until bottom) {
				for (x in 0 until WIDTH) {
					this[x, y] = value
				}
			}
		}

		fun bubble(centerY: Int, radius: Int = 30, centerX: Int = WIDTH / 2) = apply {
			for (y in centerY - radius..centerY + radius) {
				for (x in centerX - radius * 2..centerX + radius * 2) {
					val dx = (x - centerX) / 2f
					val distance = dx * dx + (y - centerY) * (y - centerY)
					if (distance <= radius * radius) {
						val isOutline = distance > (radius - 2) * (radius - 2)
						val isText = (y - centerY) / 4 % 2 == 0 && x % 4 < 2 && distance < radius * radius / 3
						this[x, y] = if (isOutline || isText) 0 else 255
					}
				}
			}
		}

		fun plan(limits: Limits = Limits.WHOLE_WIDTH) = StripPlanner(WIDTH, HEIGHT, SCREEN, luma, limits)
	}

	@Test
	fun `panels that fit are shown as wide as the screen`() {
		val screen = Drawing().panel(0, 190).panel(210, 400).panel(430, HEIGHT).plan().findNext(0f)
		assertEquals(End.GAP, screen.end)
		assertEquals(430 - MARGIN, screen.next)
		assertEquals(400 + MARGIN, screen.shown)
		assertEquals(1f, screen.zoom, 0f)
	}

	@Test
	fun `a panel that would be cut makes the strip less wide`() {
		val screen = Drawing().panel(0, 150).panel(170, 590).panel(620, HEIGHT).plan().findNext(0f)
		assertEquals(End.GAP, screen.end)
		assertEquals(620 - MARGIN, screen.next)
		assertEquals(SCREEN / (590f + MARGIN), screen.zoom, 0.001f)
	}

	@Test
	fun `two panels that nearly fill a screen get one each`() {
		val screen = Drawing().panel(0, 380).panel(410, 790).plan().findNext(0f)
		assertEquals(410 - MARGIN, screen.next)
		assertEquals(1f, screen.zoom, 0f)
	}

	@Test
	fun `writing stays readable`() {
		val silent = Drawing().panel(0, 750).panel(780, HEIGHT).plan().findNext(0f)
		assertEquals("a picture can be small", 780 - MARGIN, silent.next)
		assertTrue("${silent.zoom}", silent.zoom < 0.6f)
		val screen = Drawing().panel(0, 750).bubble(100).panel(780, HEIGHT).plan().findNext(0f)
		assertEquals("rather two screens", End.PICTURE, screen.end)
		assertTrue("${screen.zoom}", screen.zoom >= Limits.WHOLE_WIDTH.textZoom)
	}

	@Test
	fun `a panel taller than any screen goes on on the next one`() {
		for (center in 330..450 step 20) {
			val screen = Drawing().panel(0, HEIGHT).bubble(center).plan().findNext(0f)
			assertEquals(End.PICTURE, screen.end)
			assertTrue("some of it is shown again", screen.shown - screen.next in SCREEN / 25..SCREEN / 7)
			for (row in intArrayOf(screen.next, screen.shown)) {
				assertFalse("$row goes through the bubble at $center", row in center - 30..center + 30)
			}
		}
	}

	@Test
	fun `a line between two panels will do if there is no gap`() {
		val screen = Drawing().panel(0, 400).fill(400, 402, 0).panel(402, HEIGHT).plan().findNext(0f)
		assertEquals(End.LINE, screen.end)
		assertEquals(401, screen.next)
	}

	@Test
	fun `ends with the strip`() {
		val screen = Drawing().panel(0, 280).plan().findNext(0f, stripEnd = 300)
		assertEquals(End.STRIP, screen.end)
		assertEquals(300, screen.next)
		assertEquals(1f, screen.zoom, 0f)
		val rest = Drawing().panel(0, 10).plan().findNext(0f, stripEnd = 10)
		assertEquals("however little there is", End.STRIP, rest.end)
	}

	@Test
	fun `the width does not change for next to nothing`() {
		val planner = Drawing().panel(0, 150).panel(170, 590).panel(620, HEIGHT).plan()
		val zoom = planner.findNext(0f).zoom
		assertEquals(zoom * 0.95f, planner.findNext(zoom * 0.95f).zoom, 0f)
		assertEquals("this would not fit", zoom, planner.findNext(zoom * 1.05f).zoom, 0f)
	}

	@Test
	fun `faint marks on white are nothing`() {
		val drawing = Drawing().panel(200, HEIGHT)
		for (y in 40 until 60) {
			for (x in 100 until 120 step 2) {
				drawing[x, y] = 230
			}
		}
		assertEquals(200 - MARGIN, drawing.plan().blankRowsAtTop())
		assertEquals(0, Drawing().panel(5, HEIGHT).plan().blankRowsAtTop())
		assertEquals(HEIGHT - MARGIN, Drawing(0).plan().blankRowsAtTop())
	}

	@Test
	fun `goes back to the screen it came from`() {
		val planner = Drawing().panel(0, 150).panel(170, 590).panel(620, HEIGHT).plan()
		val next = planner.findNext(0f)
		val back = planner.findPrevious(next.next, next.zoom, isStripStart = true)
		assertEquals(0, back.start)
		assertEquals(next.next, back.shown)
		assertEquals(End.GAP, back.end)
	}

	@Test
	fun `going back starts at a gap`() {
		val planner = Drawing().panel(0, 400).panel(430, 800).plan()
		assertEquals(430 - MARGIN, planner.findPrevious(805, 1f, isStripStart = false).start)
	}

	@Test
	fun `small writing is made bigger by leaving out the sides`() {
		val drawing = Drawing(0).panel(0, 200, 80, 340).bubble(60, centerX = 150).panel(210, 400, 80, 340).panel(410, HEIGHT, 80, 340)
		assertEquals(1f, drawing.plan().findNext(0f).zoom, 0.05f)
		val screen = drawing.plan(Limits.BIGGER_WRITING).findNext(0f)
		assertTrue("${screen.zoom}", screen.zoom > 1.35f)
		val columns = WIDTH / screen.zoom
		assertTrue("the panels are whole: ${screen.left}", screen.left <= 80 && screen.left + columns >= 340)
	}

	@Test
	fun `writing is never left out at the sides`() {
		val drawing = Drawing(0).panel(0, HEIGHT, 80, 340).bubble(100, centerX = 70).bubble(300, centerX = 350)
		val screen = drawing.plan(Limits.BIGGER_WRITING).findNext(0f)
		val columns = WIDTH / screen.zoom
		if (screen.next > 270) {
			assertTrue("${screen.left} to ${screen.left + columns}", screen.left <= 10 && screen.left + columns >= 410)
		} else {
			assertTrue("${screen.left}", screen.left <= 10)
		}
	}

	@Test
	fun `knows what to put beside a strip and above it`() {
		val black = Drawing(0).panel(100, 300, 50, 370).plan()
		assertTrue(black.isBlackAtSides(0, SCREEN))
		assertTrue(black.isPlain(0))
		assertFalse(black.isPlain(200))
		assertFalse(Drawing().panel(100, 300).plan().isBlackAtSides(0, SCREEN))
	}

	private companion object {

		const val WIDTH = 420
		const val SCREEN = 420
		const val HEIGHT = 840
		const val MARGIN = SCREEN / 50
	}
}
