package org.koitharu.kotatsu.reader.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * What is on the screen while reading a strip, as a small greyscale copy, and where that screen had better end.
 *
 * A strip has no pages, so turning it by the height of the screen cuts through whatever is there, speech bubbles included.
 * But the screen itself shows where it could be cut instead: at a gap between two panels, which is a row with nothing on it
 * from side to side, of whatever colour. A panel taller than the screen has no gap, and then it is a matter of finding the
 * row where a cut does the least harm.
 *
 * No Android types, so that it can be tested by itself. All rows are rows of the copy.
 *
 * @param luma one unsigned byte of brightness for each pixel, row by row
 */
class StripScreen(
	private val width: Int,
	private val height: Int,
	private val luma: ByteArray,
) {

	/**
	 * @param row the first row of the next screen
	 * @param isGap whether nothing is cut there
	 * @param isCutShort whether there is something after the gap, which belongs to the next screen
	 */
	data class End(
		val row: Int,
		val isGap: Boolean,
		val isCutShort: Boolean,
	)

	private class Gap(val top: Int, val bottom: Int) {
		val size get() = bottom - top
	}

	/** How much of the blank space of a gap to leave above what comes after it. */
	private val margin = max(1, height / MARGIN)

	/** For each row, how often the brightness jumps between two pixels next to each other. */
	private val jumps = IntArray(height)

	/** For each row, whether it is one colour from side to side. A clear sky has no jumps either, but it is a picture. */
	private val isEven = BooleanArray(height)

	init {
		readRows()
	}

	private val gaps = findGaps()

	/** Where this screen should end, for the next one to start there. */
	fun findEnd(): End {
		val lowest = (height * MIN_SCREEN).toInt()
		val gap = gaps
			.filter { startAfter(it) >= lowest }
			.maxByOrNull { startAfter(it) - penaltyOf(it) }
		return if (gap != null) {
			End(startAfter(gap), isGap = true, isCutShort = gap.bottom < height)
		} else {
			End(findQuietRow(lowest), isGap = false, isCutShort = false)
		}
	}

	/** Where this screen should start, having gone back to it from below: at a gap near its top, or as it is. */
	fun findStart(): Int {
		val highest = (height * (1f - MIN_SCREEN)).toInt()
		return gaps
			.filter { startAfter(it) <= highest }
			.minByOrNull { startAfter(it) + penaltyOf(it) }
			?.let(::startAfter) ?: 0
	}

	/** How many rows at the top have nothing in them and can be left out, or 0 if nothing at all is on the screen. */
	fun blankRowsAtTop(): Int {
		val color = this[0, 0]
		for (y in 0 until height) {
			for (x in 0 until width) {
				if (abs(this[x, y] - color) > BLANK_TOLERANCE) {
					return max(0, y - margin)
				}
			}
		}
		return 0
	}

	/** Whether there is nothing at all on the screen. */
	fun isBlank(): Boolean {
		val color = this[0, 0]
		return (0 until width * height).all { abs((luma[it].toInt() and 0xFF) - color) <= BLANK_TOLERANCE }
	}

	private operator fun get(x: Int, y: Int): Int = luma[y * width + x].toInt() and 0xFF

	private fun startAfter(gap: Gap) = max(gap.top, gap.bottom - margin)

	/** The space between two lines of text is a gap as well, so a wider one is worth ending the screen a little earlier. */
	private fun penaltyOf(gap: Gap) = if (gap.size < height / WIDE_GAP) (height * NARROW_PENALTY).toInt() else 0

	private fun readRows() {
		// Scans are not always clean along their sides
		val side = width / SIDE
		for (y in 0 until height) {
			var previous = this[side, y]
			var count = 0
			var darkest = previous
			var lightest = previous
			for (x in side + 1 until width - side) {
				val value = this[x, y]
				if (abs(value - previous) > JUMP) {
					count++
				} else {
					darkest = min(darkest, value)
					lightest = max(lightest, value)
				}
				previous = value
			}
			jumps[y] = count
			isEven[y] = count <= MAX_SPECKS && lightest - darkest <= EVEN_RANGE
		}
	}

	private fun findGaps(): List<Gap> {
		val result = ArrayList<Gap>()
		var top = -1
		for (y in 0..height) {
			val isEmpty = y < height && isEven[y]
			if (isEmpty && top == -1) {
				top = y
			} else if (!isEmpty && top != -1) {
				// One that goes on past the edge of the screen is wider than it looks
				val isAtEdge = top == 0 || y == height
				if (y - top >= if (isAtEdge) MIN_ROWS_AT_EDGE else max(MIN_ROWS_AT_EDGE, height / MIN_GAP)) {
					result += Gap(top, y)
				}
				top = -1
			}
		}
		return result
	}

	/**
	 * The row to start the next screen at when a panel is taller than the screen. Some of this screen always stays on the
	 * next one. A bubble cut by the bottom of the screen should be whole on the next, and no other cut by its top.
	 */
	private fun findQuietRow(lowest: Int): Int {
		val highest = (height * MAX_WITHOUT_GAP).toInt()
		val bubbles = findBubbleRows()
		var best = highest
		var bestCost = Float.MAX_VALUE
		for (y in highest downTo lowest) {
			var detail = 0
			val from = max(0, y - QUIET_ROWS)
			val to = min(height, y + QUIET_ROWS + 1)
			for (i in from until to) {
				detail += jumps[i]
			}
			val cost = detail.toFloat() / ((to - from) * width) + bubbles[y] + (highest - y).toFloat() / height
			if (cost < bestCost) {
				bestCost = cost
				best = y
			}
		}
		return best
	}

	/** For each row, how bad it is to cut there because of the speech bubbles it goes through. */
	private fun findBubbleRows(): FloatArray {
		val result = FloatArray(height)
		val visited = BooleanArray(width * height)
		val stack = IntArray(width * height)
		for (start in 0 until width * height) {
			if (visited[start]) {
				continue
			}
			val value = luma[start].toInt() and 0xFF
			val isLight = value >= LIGHT
			if (!isLight && value > DARK) {
				continue
			}
			var size = 0
			var area = 0
			var left = width
			var right = 0
			var top = height
			var bottom = 0
			stack[size++] = start
			visited[start] = true
			while (size > 0) {
				val i = stack[--size]
				val x = i % width
				val y = i / width
				area++
				left = min(left, x)
				right = max(right, x)
				top = min(top, y)
				bottom = max(bottom, y)
				if (x > 0) size = push(i - 1, isLight, visited, stack, size)
				if (x < width - 1) size = push(i + 1, isLight, visited, stack, size)
				if (y > 0) size = push(i - width, isLight, visited, stack, size)
				if (y < height - 1) size = push(i + width, isLight, visited, stack, size)
			}
			if (isBubble(isLight, area, left, top, right + 1, bottom + 1)) {
				// Hair and night skies are dark too, so that is a weaker sign
				val cost = if (isLight) 1f else 0.4f
				// Its outline is outside of it
				for (y in max(0, top - OUTLINE)..min(height - 1, bottom + OUTLINE)) {
					result[y] = max(result[y], cost)
				}
			}
		}
		return result
	}

	private fun push(i: Int, isLight: Boolean, visited: BooleanArray, stack: IntArray, size: Int): Int {
		if (visited[i]) {
			return size
		}
		val value = luma[i].toInt() and 0xFF
		if (if (isLight) value < LIGHT else value > DARK) {
			return size
		}
		visited[i] = true
		stack[size] = i
		return size + 1
	}

	/** Whether an area of one colour is a bubble: about as full as an ellipse, with lines of text in the middle. */
	private fun isBubble(isLight: Boolean, area: Int, left: Int, top: Int, right: Int, bottom: Int): Boolean {
		val w = right - left
		val h = bottom - top
		if (w < width / 12 || w > width * 19 / 20 || h < height / 40 || h > height * 2 / 3 || area < w * h * 0.4f) {
			return false
		}
		var text = 0
		var total = 0
		for (y in top + h / 6 until bottom - h / 6) {
			for (x in left + w / 6 until right - w / 6) {
				val value = this[x, y]
				if (if (isLight) value < TEXT_ON_LIGHT else value > TEXT_ON_DARK) {
					text++
				}
				total++
			}
		}
		return total > 0 && text > total * 0.03f && text < total * 0.6f
	}

	private companion object {

		/** The difference between two pixels that makes for a line, and not for a shade or the noise of compression. */
		const val JUMP = 12

		/** One speck in a row does not make it part of a panel. Even the thinnest outline makes four. */
		const val MAX_SPECKS = 1

		/** How much the colour of a gap may change from side to side. */
		const val EVEN_RANGE = 24

		const val BLANK_TOLERANCE = 6

		// Parts of the width or height
		const val SIDE = 50
		const val MARGIN = 50
		const val MIN_GAP = 100
		const val WIDE_GAP = 40

		const val MIN_ROWS_AT_EDGE = 3
		const val QUIET_ROWS = 3
		const val OUTLINE = 2

		/** The least of a screen to fill before ending it at a gap. */
		const val MIN_SCREEN = 0.5f

		/** The most to go on when there is no gap, so that there is something to go on reading from. */
		const val MAX_WITHOUT_GAP = 0.9f

		const val NARROW_PENALTY = 0.25f

		const val LIGHT = 225
		const val DARK = 30
		const val TEXT_ON_LIGHT = 130
		const val TEXT_ON_DARK = 170
	}
}
