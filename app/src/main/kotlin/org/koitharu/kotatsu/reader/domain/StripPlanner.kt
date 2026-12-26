package org.koitharu.kotatsu.reader.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Decides where each screen of a strip ends and how wide to show it, so that it starts and ends between two panels.
 *
 * At one width for the whole strip, a screen hardly ever has room for just the panels that are there: some of it stays empty
 * or a panel is cut. With the width free to change, it can be made to fit. The screens are chosen the way the lines of a
 * paragraph are broken: what can be seen of the strip should come out well as a whole, and not only the next screen at the
 * cost of the one after it.
 *
 * Works on a small greyscale copy of the strip at its full width, which has to reach further than the screen. No Android
 * types, so that it can be tested by itself. All rows and columns are those of the copy. See [StripScreen] for the simpler
 * way, with a width that does not change.
 *
 * @param height how many rows of the strip there are to see, from the top of the screen on
 * @param screen how many rows fit on the screen at the full width
 * @param luma one unsigned byte of brightness for each pixel, row by row
 */
class StripPlanner(
	private val width: Int,
	val height: Int,
	private val screen: Int,
	private val luma: ByteArray,
	private val limits: Limits,
) {

	/**
	 * @param minZoom the least of its full width that the strip is shown at, where 1 is as wide as the screen
	 * @param textZoom what writing should not be made smaller than
	 * @param canCutSides whether the page can be wider than the screen, so that some of it is lost at the sides
	 */
	enum class Limits(val minZoom: Float, val maxZoom: Float, val textZoom: Float, val canCutSides: Boolean) {

		WHOLE_WIDTH(minZoom = 0.5f, maxZoom = 1f, textZoom = 0.62f, canCutSides = false),

		/** For strips with small writing, which are often those with panels much narrower than the strip. */
		BIGGER_WRITING(minZoom = 1f, maxZoom = 1.6f, textZoom = 1.4f, canCutSides = true),
	}

	enum class End {

		/** At a gap between two panels. */
		GAP,

		/** At a line, such as the border of a panel that touches the next one. */
		LINE,

		/** In the middle of a picture, some of which is shown again on the next screen. */
		PICTURE,

		/** Where the strip ends. */
		STRIP,
	}

	/**
	 * @param start the first row on it
	 * @param next the first row of the screen after it
	 * @param shown the last row on it, exclusive. More than [next] if something is shown again
	 * @param left the first column on it, if the page is wider than the screen
	 */
	class Screen(val start: Int, val next: Int, val shown: Int, val zoom: Float, val left: Int, val end: End)

	/** Somewhere a screen can end. @param cost how bad it is to end one there, whatever its size */
	private class Place(val next: Int, val shown: Int, val end: End, val cost: Float)

	/** How a stretch of rows is shown. @param lost how much of the picture is out of sight at the sides */
	private class Fit(val zoom: Float, val left: Int, val lost: Float)

	/** How much of the blank space of a gap to leave around what comes after it. */
	private val margin = max(1, screen / MARGIN)

	/** For each row, how often the brightness jumps between two pixels next to each other. */
	private val jumps = IntArray(height)

	/** For each row, whether there is nothing on it. */
	private val isEmpty = BooleanArray(height)

	/** For each row, whether a cut there would go through writing or too close to it. */
	private val isWritten = BooleanArray(height)

	/** The same, without the space kept around writing. */
	private val isLineOfText = BooleanArray(height)

	/** Where the writing of each row starts and ends, as the sides may not be cut off beyond that. */
	private val textLeft = IntArray(if (limits.canCutSides) height else 0) { width }
	private val textRight = IntArray(textLeft.size)

	/** How many of the rows before each one are written. */
	private val writtenBefore = IntArray(height + 1)

	/** How much there is to see above and to the left of each pixel. */
	private var detail = IntArray(0)

	private val fits = HashMap<Int, Fit>()
	private var isRead = false

	init {
		readRows()
	}

	/** How many rows at the top have nothing on them and can be left out. */
	fun blankRowsAtTop(): Int {
		val side = width / SIDE
		var y = 0
		while (y < height && isEmpty[y] && abs(this[side, y] - this[side, 0]) <= JUMP) {
			y++
		}
		return max(0, (if (y == height) height else y) - margin)
	}

	/**
	 * The screen that starts at the top.
	 *
	 * @param lastZoom that of the screen before, as it is calmer to read if it does not change without a reason, or 0
	 * @param stripEnd the row where the strip ends, if that is in sight
	 */
	fun findNext(lastZoom: Float, stripEnd: Int = Int.MAX_VALUE): Screen {
		readPictures()
		val places = findPlaces(stripEnd)
		val reach = (screen / limits.minZoom).toInt()
		// The least cost of all that comes after each place
		val costAfter = FloatArray(places.size)
		for (i in places.indices.reversed()) {
			val from = places[i].next
			costAfter[i] = when {
				places[i].end == End.STRIP -> 0f
				// The screen after it goes on out of sight. What is known is whether there is a good end near
				height - from < reach -> min(UNKNOWN, places.leastCostFrom(from, i + 1, reach, costAfter))
				else -> places.leastCostFrom(from, i + 1, reach, costAfter)
			}
		}
		var best: Place? = null
		var least = Float.MAX_VALUE
		for ((i, place) in places.withIndex()) {
			if (place.next < margin * 2 || place.shown > reach) {
				continue
			}
			var cost = costOf(0, place) + costAfter[i]
			if (lastZoom > 0f) {
				cost += CHANGE * abs(fit(0, place.shown).zoom - lastZoom)
			}
			if (cost < least) {
				least = cost
				best = place
			}
		}
		if (best == null) {
			// Nothing to go by, so the width at which nothing is lost
			val zoom = if (limits.canCutSides) limits.minZoom else limits.maxZoom
			return if (stripEnd <= screen) {
				Screen(0, stripEnd, stripEnd, zoom, 0, End.STRIP)
			} else {
				Screen(0, screen * 9 / 10, screen, zoom, 0, End.PICTURE)
			}
		}
		val fit = fit(0, best.shown)
		val isAlmostTheSame = !limits.canCutSides && lastZoom < fit.zoom && lastZoom > fit.zoom * SAME_ZOOM
		return Screen(0, best.next, best.shown, if (isAlmostTheSame) lastZoom else fit.zoom, fit.left, best.end)
	}

	/**
	 * The screen that ends at [end], for going back to one that has not been turned from.
	 *
	 * @param isStripStart whether the strip starts with the first of the rows
	 */
	fun findPrevious(end: Int, lastZoom: Float, isStripStart: Boolean): Screen {
		readPictures()
		val reach = (screen / limits.minZoom).toInt()
		val places = ArrayList<Place>()
		if (isStripStart) {
			places += Place(0, 0, End.STRIP, 0f)
		}
		findPlaces(Int.MAX_VALUE).filterTo(places) { end - it.next >= margin * 2 }
		// The least cost of all that comes before each place, as in the other direction
		val costBefore = FloatArray(places.size)
		for (i in places.indices) {
			val place = places[i]
			var least = if (place.next < reach && !isStripStart) UNKNOWN + place.cost else Float.MAX_VALUE
			for (j in 0 until i) {
				val from = places[j].next
				if (place.shown - from <= reach && place.next - from >= margin * 2) {
					least = min(least, costOf(from, place) + costBefore[j])
				}
			}
			costBefore[i] = if (place.end == End.STRIP) 0f else least
		}
		val start = places.indices
			.filter { end - places[it].next <= reach }
			.minByOrNull {
				val from = places[it].next
				costBefore[it] + misfit(from, end) + strain(from, end) + CHANGE * abs(fit(from, end).zoom - lastZoom)
			}?.let { places[it].next }
			?: max(0, end - screen * 9 / 10)
		val fit = fit(start, end)
		return Screen(start, end, end, fit.zoom, fit.left, if (isEmpty[end - 1]) End.GAP else End.PICTURE)
	}

	/** Whether a row is all black or all white, and what is above it can be made to look the same. */
	fun isPlain(row: Int): Boolean {
		val color = this[PLAIN_COLUMN, row]
		return (color <= BLACK || color >= WHITE) && (0 until width).all { abs(this[it, row] - color) <= PLAIN_RANGE }
	}

	/** Whether the strip is black at its sides, so that it should go on like that beside it. */
	fun isBlackAtSides(from: Int, to: Int): Boolean {
		var count = 0
		for (y in from until to) {
			if (this[1, y] <= NEARLY_BLACK) count++
			if (this[width - 2, y] <= NEARLY_BLACK) count++
		}
		return count > (to - from) * 2 * BLACK_SIDES
	}

	private operator fun get(x: Int, y: Int): Int = luma[y * width + x].toInt() and 0xFF

	// What is on the strip

	private fun readRows() {
		// Scans are not always clean along their sides
		val side = width / SIDE
		for (y in 0 until height) {
			val color = this[side, y]
			var previous = color
			var count = 0
			var darkest = color
			var lightest = color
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
			isEmpty[y] = count <= 1 && lightest - darkest <= EVEN_RANGE || isOnlyDirty(y, color)
		}
	}

	/** Compression leaves faint marks on black and white, which nobody can see. */
	private fun isOnlyDirty(y: Int, color: Int): Boolean {
		if (color < WHITE && color > BLACK) {
			return false
		}
		var count = 0
		for (x in 0 until width) {
			val difference = abs(this[x, y] - color)
			if (difference > PLAIN_RANGE) {
				return false
			}
			if (difference > JUMP) {
				count++
			}
		}
		return count <= width / 5
	}

	/** Not needed to skip blank space, so not done until a screen has to be found. */
	private fun readPictures() {
		if (isRead) {
			return
		}
		isRead = true
		findLinesOfText()
		val visited = BooleanArray(width * height)
		val stack = IntArray(width * height)
		findBubbles(visited, stack)
		visited.fill(false)
		findCaptions(visited, stack)
		for (y in 0 until height) {
			writtenBefore[y + 1] = writtenBefore[y] + if (isWritten[y]) 1 else 0
		}
		if (limits.canCutSides) {
			findSidesOfText()
			measureDetail()
		}
	}

	/** Rows with writing on them have strokes close together on a plain ground. Some space belongs to it. */
	private fun findLinesOfText() {
		val step = width / TEXT_WINDOW / 4
		val near = screen / 45
		var from = -1
		var last = -1
		for (y in 0..height) {
			val isText = y < height && (0..width - width / TEXT_WINDOW step step).any { hasStrokes(it, y) }
			if (from >= 0 && (y == height || isText && y - last > near)) {
				if (last - from >= MIN_TEXT_ROWS) {
					isLineOfText.fill(true, from, last + 1)
					isWritten.fill(true, max(0, from - TEXT_SPACE), min(height, last + TEXT_SPACE + 1))
				}
				from = -1
			}
			if (isText) {
				if (from < 0) from = y
				last = y
			}
		}
	}

	private inline fun hasStrokes(left: Int, y: Int, onStroke: (Int) -> Unit = {}): Boolean {
		val size = width / TEXT_WINDOW
		var strokes = 0
		var light = 0
		var dark = 0
		var state = 0
		for (x in left until left + size) {
			val value = this[x, y]
			if (value > 215) light++ else if (value < 40) dark++
			val newState = if (value > 190) 1 else if (value < 120) -1 else 0
			if (newState != 0 && newState != state) {
				if (state != 0) {
					strokes++
					onStroke(x)
				}
				state = newState
			}
		}
		return strokes >= 7 && (light > size * 0.45f || dark > size * 0.5f) && light + dark > size * 0.6f
	}

	private fun findBubbles(visited: BooleanArray, stack: IntArray) = forEachArea(
		visited = visited,
		stack = stack,
		isPart = { value, _ -> value >= LIGHT },
	) { size, left, top, right, bottom, _ ->
		if (isBubble(size, left, top, right, bottom)) {
			// Its outline is outside of it
			markWritten(left, max(0, top - 2), right, min(height, bottom + 3))
		}
	}

	/** Whether a white area is a bubble: about as full as an ellipse, with something written in the middle. */
	private fun isBubble(size: Int, left: Int, top: Int, right: Int, bottom: Int): Boolean {
		val w = right - left
		val h = bottom - top
		if (w < width / 12 || w > width * 19 / 20 || h < screen / 40 || h > screen * 2 / 3 || size < w * h * 0.4f) {
			return false
		}
		var ink = 0
		var total = 0
		for (y in top + h / 6 until bottom - h / 6) {
			for (x in left + w / 6 until right - w / 6) {
				if (this[x, y] < INK) ink++
				total++
			}
		}
		return total > 0 && ink > total * 0.03f && ink < total * 0.6f
	}

	/** The boxes a story is told in are often grey, or of a colour that is grey here. */
	private fun findCaptions(visited: BooleanArray, stack: IntArray) = forEachArea(
		visited = visited,
		stack = stack,
		isPart = { value, first -> first in CAPTION_COLORS && abs(value - first) <= CAPTION_RANGE },
	) { size, left, top, right, bottom, color ->
		val w = right - left
		val h = bottom - top
		if (w >= width / 14 && w >= h && h in 7..screen / 4) {
			if (w <= width * 2 / 3 && size >= w * h * 0.4f && isBox(left, top, right, bottom, color)) {
				markWritten(left, max(0, top - 3), right, min(height, bottom + 4))
			} else if (limits.canCutSides && color >= 130 && w < width / 2 && size >= w * h * 0.25f) {
				// Bubbles can be grey too, and of any shape. Mistaking a picture for one only leaves the page less wide
				var ink = 0
				for (y in top until bottom) {
					for (x in left until right) {
						if (this[x, y] < color - 40) ink++
					}
				}
				if (ink > w * h * 0.06f && ink < w * h * 0.6f) {
					for (y in top until bottom) {
						markText(y, left, right)
					}
				}
			}
		}
	}

	/** Whether an area has four straight sides and something written in it. Clothes are of one colour as well. */
	private fun isBox(left: Int, top: Int, right: Int, bottom: Int, color: Int): Boolean {
		val w = right - left
		val h = bottom - top
		var level = 0
		for (x in left until right) {
			if ((top..min(bottom - 1, top + 2)).any { abs(this[x, it] - color) <= 20 }) level++
			if ((max(top, bottom - 3) until bottom).any { abs(this[x, it] - color) <= 20 }) level++
		}
		var upright = 0
		for (y in top until bottom) {
			if ((left..min(right - 1, left + 2)).any { abs(this[it, y] - color) <= 20 }) upright++
			if ((max(left, right - 3) until right).any { abs(this[it, y] - color) <= 20 }) upright++
		}
		if (level <= w * 1.75f || upright <= h * 1.6f) {
			return false
		}
		var ink = 0
		for (y in top until bottom) {
			for (x in left until right) {
				if (abs(this[x, y] - color) > 30) ink++
			}
		}
		return ink > w * h * 0.06f && ink < w * h * 0.6f
	}

	/** Goes over the areas of one colour. [isPart] gets the brightness of a pixel and that of the first one of the area. */
	private inline fun forEachArea(
		visited: BooleanArray,
		stack: IntArray,
		isPart: (Int, Int) -> Boolean,
		action: (size: Int, left: Int, top: Int, right: Int, bottom: Int, color: Int) -> Unit,
	) {
		for (start in 0 until width * height) {
			val color = luma[start].toInt() and 0xFF
			if (visited[start] || !isPart(color, color)) {
				continue
			}
			var count = 0
			var size = 0
			var left = width
			var right = 0
			var top = height
			var bottom = 0
			stack[count++] = start
			visited[start] = true
			while (count > 0) {
				val i = stack[--count]
				val x = i % width
				val y = i / width
				size++
				left = min(left, x)
				right = max(right, x)
				top = min(top, y)
				bottom = max(bottom, y)
				for (side in 0 until 4) {
					val next = when (side) {
						0 -> if (x > 0) i - 1 else continue
						1 -> if (x < width - 1) i + 1 else continue
						2 -> if (y > 0) i - width else continue
						else -> if (y < height - 1) i + width else continue
					}
					if (!visited[next] && isPart(luma[next].toInt() and 0xFF, color)) {
						visited[next] = true
						stack[count++] = next
					}
				}
			}
			action(size, left, top, right + 1, bottom + 1, color)
		}
	}

	private fun markWritten(left: Int, top: Int, right: Int, bottom: Int) {
		for (y in top until bottom) {
			isWritten[y] = true
			markText(y, left, right)
		}
	}

	private fun markText(y: Int, left: Int, right: Int) {
		if (limits.canCutSides) {
			textLeft[y] = min(textLeft[y], left)
			textRight[y] = max(textRight[y], right)
		}
	}

	/** Writing that is not in a bubble or a box. */
	private fun findSidesOfText() {
		val size = width / TEXT_WINDOW
		for (y in 0 until height) {
			if (!isLineOfText[y]) {
				continue
			}
			for (x in 0..width - size step size / 4) {
				var first = -1
				var last = -1
				val isText = hasStrokes(x, y) { stroke ->
					if (first < 0) first = stroke
					last = stroke
				}
				if (isText) {
					markText(y, first, last)
				}
			}
		}
	}

	private fun measureDetail() {
		val w = width + 1
		detail = IntArray(w * (height + 1))
		for (y in 0 until height) {
			var row = 0
			for (x in 0 until width) {
				if (x > 0) {
					row += min(40, max(0, abs(this[x, y] - this[x - 1, y]) - 2))
				}
				detail[(y + 1) * w + x + 1] = detail[y * w + x + 1] + row
			}
		}
	}

	private fun detailIn(left: Int, top: Int, right: Int, bottom: Int): Int {
		val w = width + 1
		return detail[bottom * w + right] - detail[top * w + right] - detail[bottom * w + left] + detail[top * w + left]
	}

	// Where a screen can end

	private fun findPlaces(stripEnd: Int): List<Place> {
		val result = ArrayList<Place>()
		val isTaken = BooleanArray(height)
		findGaps(result, isTaken)
		joinGaps(result)
		findCuts(result, isTaken)
		if (stripEnd <= height) {
			result.removeAll { it.next >= stripEnd - margin || it.shown > stripEnd }
			result += Place(stripEnd, stripEnd, End.STRIP, 0f)
		}
		result.sortBy { it.next }
		return result
	}

	private fun findGaps(result: MutableList<Place>, isTaken: BooleanArray) {
		var y = 0
		while (y < height) {
			if (!isEmpty[y]) {
				y++
				continue
			}
			val top = y
			while (y < height && isEmpty[y]) {
				isTaken[y] = true
				y++
			}
			val size = y - top
			if (top == 0 || y == height && size < margin) {
				continue
			}
			val isWide = size >= screen / WIDE_GAP
			if (size >= max(3, screen / MIN_GAP)) {
				// The space between two lines of text is empty as well
				if (isWide || (top until y).count { isLineOfText[it] } * 2 <= size) {
					result += Place(max(top, y - margin), min(y - 1, top + margin), End.GAP, if (isWide) 0f else 0.08f)
				}
			} else if (!isWritten[top + size / 2] && !hasGapNear(top, y)) {
				// The border of a panel is dark. A thin white space can be anything
				result += Place(top + size / 2, y, End.LINE, if (this[width / 2, top] < 90) 0.15f else 0.7f)
			}
		}
	}

	private fun hasGapNear(top: Int, bottom: Int) =
		(max(0, top - NEAR_LINE) until top).count { isEmpty[it] } >= 4 ||
			(bottom until min(height, bottom + NEAR_LINE)).count { isEmpty[it] } >= 4

	/** Two gaps with next to nothing between them, such as a line, are one. */
	private fun joinGaps(places: MutableList<Place>) {
		for (i in places.size - 2 downTo 0) {
			val a = places[i]
			val b = places[i + 1]
			if (a.end == End.GAP && b.end == End.GAP && b.shown - a.shown <= margin * 3 &&
				(a.next until b.shown).count { !isEmpty[it] } <= screen / 50
			) {
				places.removeAt(i)
			}
		}
	}

	/**
	 * Anywhere else is in the middle of a picture, and some of it is shown again on the next screen to go on from. Neither the
	 * end of this screen nor the start of the next may go through writing, and it is better if none has to be read twice.
	 */
	private fun findCuts(result: MutableList<Place>, isTaken: BooleanArray) {
		val step = screen / CUTS
		for (from in screen / 4 until height - step step step) {
			var best = -1
			var least = Int.MAX_VALUE
			for (y in from until from + step) {
				if (isTaken[y] || !isClean(y) || !isClean(y - 1) || !isClean(y + 1)) {
					continue
				}
				var count = 0
				for (i in max(0, y - 3)..min(height - 1, y + 3)) {
					count += jumps[i]
				}
				if (count < least) {
					least = count
					best = y
				}
			}
			if (best < 0) {
				continue
			}
			var shown = -1
			var leastCost = Int.MAX_VALUE
			var repeated = 0
			var written = (best until min(height, best + screen / 25)).count { isWritten[it] }
			for (y in best + screen / 25..min(height - 1, best + screen / 7)) {
				val cost = abs(y - best - screen / 10) + 20 * written
				if (isClean(y) && cost < leastCost) {
					leastCost = cost
					shown = y
					repeated = written
				}
				if (isWritten[y]) written++
			}
			if (shown >= 0) {
				val cost = 1f + least.toFloat() / (7 * width) + if (repeated > 0) 0.6f else 0f
				result += Place(best, shown, End.PICTURE, cost)
			}
		}
	}

	private fun isClean(y: Int) = y in 0 until height && !isWritten[y]

	// How well a stretch of the strip does as a screen

	private fun List<Place>.leastCostFrom(from: Int, first: Int, reach: Int, costAfter: FloatArray): Float {
		var least = Float.MAX_VALUE
		for (i in first until size) {
			val place = this[i]
			if (place.shown - from <= reach && place.next - from >= margin * 2) {
				least = min(least, costOf(from, place) + costAfter[i])
			}
		}
		return least
	}

	private fun costOf(from: Int, place: Place) =
		SCREEN + misfit(from, place.shown) + strain(from, place.shown) + place.cost

	/** From 0 if it fills the screen at the greatest width, up to 2 if most of the screen stays empty. */
	private fun misfit(from: Int, to: Int): Float {
		val zoom = fit(from, to).zoom
		val empty = 1f - min(1f, (to - from) * zoom / screen) * (zoom / limits.maxZoom)
		return 2f * empty * empty
	}

	/** Pictures can be small, but writing has to stay readable. */
	private fun strain(from: Int, to: Int): Float {
		val fit = fit(from, to)
		var result = if (limits.canCutSides) LOST * max(0f, fit.lost - 0.03f) else 0f
		if (fit.zoom < limits.textZoom && writtenBefore[min(height, to)] - writtenBefore[from] > screen / 20) {
			result += (if (limits.canCutSides) SMALLER_TEXT else SMALL_TEXT) * (limits.textZoom - fit.zoom)
		}
		return result
	}

	private fun fit(from: Int, to: Int): Fit = fits.getOrPut(from * (height + 1) + to) {
		val zoom = screen.toFloat() / (to - from)
		if (limits.canCutSides) {
			fitText(from, to, zoom)
		} else {
			Fit(zoom.coerceIn(limits.minZoom, limits.maxZoom), 0, 0f)
		}
	}

	/** All of the writing has to be in sight, and as much of the picture as fits beside it. */
	private fun fitText(from: Int, to: Int, zoomOfHeight: Float): Fit {
		var left = width
		var right = 0
		for (y in from until to) {
			if (textRight[y] > textLeft[y]) {
				left = min(left, textLeft[y])
				right = max(right, textRight[y])
			}
		}
		left = max(0, left - width / SIDE)
		right = min(width, right + width / SIDE)
		if (right <= left) {
			left = width / 2
			right = left
		}
		val zoom = min(zoomOfHeight, min(limits.maxZoom, width.toFloat() / max(1, right - left)))
			.coerceAtLeast(limits.minZoom)
		val columns = min(width, (width / zoom).toInt())
		var best = (width - columns) / 2
		var most = Int.MIN_VALUE
		for (x in max(0, right - columns)..min(left, width - columns)) {
			// The middle, if it is all the same
			val seen = detailIn(x, from, x + columns, to) * 8 - abs(x + columns / 2 - width / 2)
			if (seen > most) {
				most = seen
				best = x
			}
		}
		val all = detailIn(0, from, width, to)
		val lost = if (all == 0) 0f else 1f - detailIn(best, from, best + columns, to).toFloat() / all
		return Fit(zoom, best, lost)
	}

	private companion object {

		// Differences and levels of brightness. See StripScreen for the first two
		const val JUMP = 12
		const val EVEN_RANGE = 24
		const val PLAIN_RANGE = 40
		const val WHITE = 235
		const val BLACK = 20
		const val NEARLY_BLACK = 24
		const val LIGHT = 225
		const val INK = 130
		const val CAPTION_RANGE = 16
		val CAPTION_COLORS = 61..224

		// Parts of the width or of a screen
		const val SIDE = 50
		const val MARGIN = 50
		const val MIN_GAP = 100
		const val WIDE_GAP = 40
		const val TEXT_WINDOW = 9
		const val CUTS = 21

		// Rows and columns
		const val MIN_TEXT_ROWS = 5
		const val TEXT_SPACE = 8
		const val NEAR_LINE = 14
		const val PLAIN_COLUMN = 8

		const val BLACK_SIDES = 0.95f

		// Costs, to be compared with that of ending a screen in the middle of a picture, which is a little more than 1

		/** Of every screen, so that there are not more of them than needed. */
		const val SCREEN = 0.1f

		/** Of what is out of sight. */
		const val UNKNOWN = 0.2f

		/** Of a zoom other than that of the screen before, for each whole width. */
		const val CHANGE = 0.15f
		const val SMALL_TEXT = 25f
		const val SMALLER_TEXT = 6f

		/** Of losing the whole picture at the sides. */
		const val LOST = 4f

		/** A zoom so near to the one before is not worth changing it. */
		const val SAME_ZOOM = 0.92f
	}
}
