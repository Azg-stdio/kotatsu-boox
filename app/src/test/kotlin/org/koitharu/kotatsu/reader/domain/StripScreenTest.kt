package org.koitharu.kotatsu.reader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StripScreenTest {

	/** A screen of [HEIGHT] rows. Everything is drawn over what was there before. */
	private class Drawing(private val background: Int = 255) {

		val luma = ByteArray(WIDTH * HEIGHT) { background.toByte() }

		operator fun set(x: Int, y: Int, value: Int) {
			if (x in 0 until WIDTH && y in 0 until HEIGHT) {
				luma[y * WIDTH + x] = value.toByte()
			}
		}

		/** Something busy, as any picture is. */
		fun panel(top: Int, bottom: Int) = apply {
			for (y in top until bottom) {
				for (x in 0 until WIDTH) {
					this[x, y] = 60 + (x * 7 + y * 3) % 5 * 25
				}
			}
		}

		fun bubble(centerY: Int, radius: Int, centerX: Int = WIDTH / 2, fill: Int = 255) = apply {
			val ink = 255 - fill
			for (y in centerY - radius..centerY + radius) {
				for (x in centerX - radius * 2..centerX + radius * 2) {
					val dx = (x - centerX) / 2f
					val distance = dx * dx + (y - centerY) * (y - centerY)
					if (distance <= radius * radius) {
						val isOutline = distance > (radius - 2) * (radius - 2)
						val isText = (y - centerY) / 4 % 2 == 0 && x % 4 < 2 && distance < radius * radius / 3
						this[x, y] = if (isOutline || isText) ink else fill
					}
				}
			}
		}

		fun look() = StripScreen(WIDTH, HEIGHT, luma)
	}

	@Test
	fun `ends at the gap before a panel that does not fit`() {
		val end = Drawing().panel(0, 250).panel(280, HEIGHT).look().findEnd()
		assertEquals(StripScreen.End(280 - MARGIN, isGap = true, isCutShort = true), end)
	}

	@Test
	fun `gaps may be of any colour`() {
		for (color in intArrayOf(0, 40, 128, 230)) {
			val end = Drawing(color).panel(0, 250).panel(280, HEIGHT).look().findEnd()
			assertEquals("colour $color", StripScreen.End(280 - MARGIN, isGap = true, isCutShort = true), end)
		}
	}

	@Test
	fun `goes as far as the last gap`() {
		val end = Drawing().panel(0, 100).panel(130, 220).panel(250, 330).panel(360, HEIGHT).look().findEnd()
		assertEquals(360 - MARGIN, end.row)
	}

	@Test
	fun `ends in the space at the bottom if there is any`() {
		val end = Drawing().panel(0, 250).panel(280, 380).look().findEnd()
		assertEquals(StripScreen.End(HEIGHT - MARGIN, isGap = true, isCutShort = false), end)
	}

	@Test
	fun `a gap near the top would leave the screen empty`() {
		val end = Drawing().panel(0, 60).panel(90, HEIGHT).look().findEnd()
		assertFalse(end.isGap)
		assertTrue("$end", end.row in HEIGHT / 2..HEIGHT * 9 / 10)
	}

	@Test
	fun `a panel is preferred over a line of text`() {
		// Text without a bubble, with little space between its lines
		val drawing = Drawing().panel(0, 280)
		for (line in 0 until 6) {
			drawing.panel(320 + line * 18, 330 + line * 18)
		}
		assertEquals(320 - MARGIN, drawing.look().findEnd().row)
	}

	@Test
	fun `the side of a panel is not a gap`() {
		val drawing = Drawing()
		for (y in 0 until HEIGHT) {
			for (x in 0 until WIDTH / 2) {
				drawing[x, y] = 90
			}
		}
		assertFalse(drawing.look().findEnd().isGap)
	}

	@Test
	fun `a clear sky is not a gap`() {
		val drawing = Drawing()
		for (y in 0 until HEIGHT) {
			for (x in 0 until WIDTH) {
				drawing[x, y] = 100 + x / 4
			}
		}
		assertFalse(drawing.look().findEnd().isGap)
	}

	@Test
	fun `a bubble cut by the bottom is left for the next screen`() {
		for (fill in intArrayOf(255, 0)) {
			val end = Drawing().panel(0, HEIGHT).bubble(HEIGHT - 20, 40, fill = fill).look().findEnd()
			assertFalse(end.isGap)
			assertTrue("$end with $fill", end.row <= HEIGHT - 60)
			assertTrue("$end with $fill", end.row > HEIGHT * 7 / 10)
		}
	}

	@Test
	fun `the next screen does not start in the middle of a bubble`() {
		val end = Drawing().panel(0, HEIGHT).bubble(HEIGHT * 9 / 10, 30).look().findEnd()
		assertTrue("$end", end.row <= HEIGHT * 9 / 10 - 30)
	}

	@Test
	fun `without a gap or a bubble some of the screen stays`() {
		val end = Drawing().panel(0, HEIGHT).look().findEnd()
		assertEquals(StripScreen.End(HEIGHT * 9 / 10, isGap = false, isCutShort = false), end)
	}

	@Test
	fun `going back starts at the first gap`() {
		assertEquals(130 - MARGIN, Drawing().panel(0, 100).panel(130, 250).panel(280, HEIGHT).look().findStart())
		assertEquals("too far down", 0, Drawing().panel(0, 300).panel(330, HEIGHT).look().findStart())
	}

	@Test
	fun `space at the top can be left out`() {
		assertEquals(200 - MARGIN, Drawing().panel(200, HEIGHT).look().blankRowsAtTop())
		assertEquals(0, Drawing().panel(5, HEIGHT).look().blankRowsAtTop())
		val empty = Drawing(0).look()
		assertTrue(empty.isBlank())
		assertEquals(0, empty.blankRowsAtTop())
		assertFalse(Drawing().panel(400, 410).look().isBlank())
	}

	private companion object {

		const val WIDTH = 420
		const val HEIGHT = 420
		const val MARGIN = HEIGHT / 50
	}
}
