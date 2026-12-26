package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.view.OneShotPreDrawListener
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE
import org.koitharu.kotatsu.core.util.ext.resolveDp
import org.koitharu.kotatsu.reader.domain.StripPlanner
import org.koitharu.kotatsu.reader.domain.StripScreen
import org.koitharu.kotatsu.reader.ui.pager.webtoon.StripCopy.Companion.SCALE_Y
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns a strip like [WebtoonScreenTurner], but gives each screen the width at which it starts and ends between two panels.
 * See [StripPlanner] for how those are found.
 *
 * To see far enough ahead, the strip is laid out taller than the screen, and then only moved and scaled to show a part of it.
 * That way nothing has to be laid out to turn a screen, and what comes next has been loaded by then. What is on the screen but
 * does not belong to it is covered.
 *
 * Moving or zooming by hand gives back an ordinary strip, at the same place and width, until the next turn.
 *
 * @param plain turns the strip when its width should stay as it is
 * @param limits how wide the strip can be, or null to leave it to [plain]. Asked each time as it depends on settings
 * @param usualZoom the zoom while there is nothing to go by, such as until a page has loaded
 */
class WebtoonScreenFitter(
	private val frame: WebtoonScalingFrame,
	private val strip: WebtoonRecyclerView,
	private val plain: WebtoonScreenTurner,
	private val limits: () -> StripPlanner.Limits?,
	private val usualZoom: () -> Float,
) : StripTurner {

	/**
	 * All rows are pixels of the strip at its full width, counted from the start of the screen.
	 *
	 * @param next where the next screen starts
	 * @param shown the last row that belongs to this one, exclusive
	 * @param column the one at the left side, if the strip is wider than the screen
	 * @param mark where the last screen ended, or 0 if there is nothing of it on this one
	 * @param above what to cover the space above it with, and the same for [below] and [beside]
	 */
	private class Screen(
		val next: Int,
		val shown: Int,
		val zoom: Float,
		val column: Int,
		val mark: Int,
		val above: Int,
		val below: Int,
		val beside: Int?,
	)

	/** @param distance how far a screen was from the one before, which was [from] if that had been fitted */
	private class Step(val distance: Int, val from: Screen?)

	private val copy = StripCopy(strip)
	private val cover = Cover()

	private var current: Screen? = null
	private var places: List<PagePlace> = emptyList()

	/** The row of the strip where the screen starts. More than 0 only near the end of the strip, which stops there. */
	private var top = 0

	/** To go back to the very same screens. */
	private val steps = ArrayDeque<Step>()

	private var lastZoom = 0f
	private var isMovedByHand = false

	/** Where the last screen ended, for one that could not be shown yet. */
	private var pendingMark = 0

	private val settle = Runnable {
		// Moving the strip under a finger would be taken for more scrolling. See the listener for when that is over
		if (strip.scrollState == SCROLL_STATE_IDLE || frame.rowAtTop == 0) {
			interrupt()
		}
	}

	private val stripHeight: Int
		get() = frame.height * SCREENS_LAID_OUT

	private val start: Int
		get() = if (frame.isFitted) top else max(0, frame.rowAtTop)

	private val rowsOnScreen: Int
		get() = frame.height / SCALE_Y

	init {
		frame.overlay.add(cover)
		frame.onFitInterrupted = ::interrupt
		frame.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
			if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
				cover.setBounds(0, 0, right - left, bottom - top)
				if (frame.isFitted) {
					frame.post(::refit)
				}
			}
		}
		strip.addOnScrollListener(
			object : RecyclerView.OnScrollListener() {
				override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
					if (newState == SCROLL_STATE_IDLE && isMovedByHand) {
						interrupt()
					}
				}
			},
		)
	}

	override fun turn(isForward: Boolean): Boolean {
		val limits = limits()
		if (limits == null) {
			stop()
			return plain.turn(isForward)
		}
		if (!isLaidOut()) {
			return false
		}
		strip.stopScroll()
		val shown = current?.takeIf { isInPlace() }
		if (shown == null) {
			steps.clear()
			lastZoom = 0f
		}
		val moved = place {
			if (isForward) goForward(shown, limits) else goBack(limits)
		}
		isMovedByHand = false
		strip.onPlaced(moved)
		return true
	}

	override fun onScrolled() {
		plain.onScrolled()
		isMovedByHand = true
		if (frame.isFitted) {
			current = null
			cover.invalidateSelf()
			strip.removeCallbacks(settle)
			strip.post(settle)
		}
	}

	override fun onPageReady() {
		val limits = limits()
		if (limits == null) {
			plain.onPageReady()
			return
		}
		if (isMovedByHand || strip.isBeingPlaced || !isLaidOut() || current != null && isInPlace()) {
			return
		}
		val start = start
		if (!frame.isFitted && !isEnoughAfter(start)) {
			return
		}
		place {
			layOut(start)
			plan(look(limits), pendingMark)
		}
		strip.onPlaced(0)
	}

	override fun onJumped() {
		if (limits() == null) {
			return
		}
		forget()
		top = 0
		if (frame.isFitted) {
			frame.fit(frame.zoom, column = 0, row = 0, y = 0)
			cover.invalidateSelf()
		}
		// Pages that had loaded before do not tell again that they are ready. Once laid out, but before it can be seen
		OneShotPreDrawListener.add(strip) { onPageReady() }
		strip.invalidate()
	}

	/** Shows what is on the screen once more, as the settings have changed or the screen has. */
	fun refit() {
		if (limits() == null) {
			stop()
			return
		}
		if (isLaidOut()) {
			forget()
			onPageReady()
		}
	}

	private fun forget() {
		steps.clear()
		current = null
		lastZoom = 0f
		pendingMark = 0
		isMovedByHand = false
	}

	private fun stop() {
		if (frame.isFitted) {
			forget()
			place { release(usualZoom(), top) }
		}
	}

	private fun interrupt() {
		if (frame.isFitted) {
			isMovedByHand = true
			// Without zooming by hand, there is no way to see the sides
			val zoom = if (frame.isZoomEnable) frame.zoom else min(frame.zoom, 1f)
			place { release(zoom, frame.rowAtTop) }
		}
	}

	private inline fun <T> place(block: () -> T): T {
		strip.isBeingPlaced = true
		try {
			return block()
		} finally {
			strip.isBeingPlaced = false
		}
	}

	// Turning

	private fun goForward(shown: Screen?, limits: StripPlanner.Limits): Int {
		val start = start
		val seen = shown?.shown ?: min(strip.height - start, (frame.height / frame.zoom).toInt())
		if (start + seen + SCALE_Y > findStripEnd()) {
			return 0
		}
		val next = shown?.next ?: findEndInSight(start, seen)
		layOut(start)
		var moved = advance(next)
		var planner = look(limits)
		for (i in 0 until MAX_BLANK_SCREENS) {
			// Space without anything in it can take several screens, which look as if nothing was loaded
			val blank = (planner ?: break).blankRowsAtTop() * SCALE_Y
			if (blank == 0) {
				break
			}
			moved += advance(blank)
			planner = look(limits)
		}
		if (planner != null && findStripEnd() - top < frame.height / MIN_SCREEN) {
			// Nothing but blank space was left
			advance(-moved)
			if (shown != null) show(shown) else plan(look(limits), mark = 0)
			return 0
		}
		steps.addLast(Step(moved, shown))
		plan(planner, mark = seen - moved)
		return moved
	}

	/** Where to go on after a screen that was not fitted: at a gap that is on it, or with some of it staying. */
	private fun findEndInSight(start: Int, seen: Int): Int {
		if (copy.findMissing(start) < start + seen || !copy.take()) {
			return seen * 9 / 10
		}
		val from = start / SCALE_Y
		val to = min(copy.height, (start + seen) / SCALE_Y)
		return StripScreen(copy.width, to - from, copy.rows(from, to)).findEnd().row * SCALE_Y
	}

	private fun goBack(limits: StripPlanner.Limits): Int {
		val step = steps.removeLastOrNull()
		layOut(start)
		if (step != null) {
			val moved = advance(-step.distance)
			if (step.from != null) show(step.from) else plan(look(limits), mark = 0)
			return moved
		}
		// As far as can be laid out, to see all that could be on the screen before this one
		val back = -advance(-strip.height)
		val present = copy.findPresent(back)
		val isStripStart = present == 0 && back < strip.height
		if (back - present < frame.height && !isStripStart || back < SCALE_Y || !copy.take()) {
			val blindStep = min(back, frame.stripHeightAt(usualZoom()) * 9 / 10)
			advance(back - blindStep)
			plan(look(limits), mark = 0)
			return -blindStep
		}
		val from = present / SCALE_Y
		val planner = StripPlanner(
			width = copy.width,
			height = back / SCALE_Y - from,
			screen = rowsOnScreen,
			luma = copy.rows(from, back / SCALE_Y),
			limits = limits,
		)
		val screen = planner.findPrevious(planner.height, lastZoom, isStripStart)
		val start = (from + screen.start) * SCALE_Y
		val result = describe(planner, screen, from, mark = 0)
		advance(start)
		show(result)
		return start - back
	}

	/** Finds out how to show what comes from [top] on. If too little of it has loaded, it is shown as usual until then. */
	private fun plan(planner: StripPlanner?, mark: Int) {
		if (planner == null || !isEnoughAfter(top)) {
			release(usualZoom(), top)
			pendingMark = mark
			return
		}
		pendingMark = 0
		val stripEnd = (findStripEnd() - top) / SCALE_Y
		val screen = planner.findNext(lastZoom, if (stripEnd <= planner.height) stripEnd else Int.MAX_VALUE)
		show(describe(planner, screen, top / SCALE_Y, mark))
	}

	/** Needs [layOut] before it. */
	private fun look(limits: StripPlanner.Limits): StripPlanner? {
		val from = top / SCALE_Y
		val to = copy.findMissing(top) / SCALE_Y
		if (from >= to || !copy.take()) {
			return null
		}
		return StripPlanner(copy.width, to - from, rowsOnScreen, copy.rows(from, to), limits)
	}

	/** @param from the row of the [copy] that is the first one of the [planner] */
	private fun describe(planner: StripPlanner, screen: StripPlanner.Screen, from: Int, mark: Int): Screen {
		val last = min(planner.height, screen.start + (rowsOnScreen / screen.zoom).toInt())
		// A black strip goes on beside it, but a white one ends where the paper starts
		val beside = if (planner.isBlackAtSides(screen.start, last)) Color.BLACK else null
		val around = beside ?: copy.paper
		return Screen(
			next = (screen.next - screen.start) * SCALE_Y,
			shown = (screen.shown - screen.start) * SCALE_Y,
			zoom = screen.zoom,
			column = screen.left * strip.width / copy.width,
			mark = if (mark > frame.height / MIN_MARK) mark else 0,
			above = if (planner.isPlain(screen.start)) copy.colorAt(PLAIN_COLUMN, from + screen.start) else around,
			below = if (screen.end == StripPlanner.End.GAP) {
				copy.colorAt(copy.width / 2, from + screen.shown - 1)
			} else {
				around
			},
			beside = beside,
		)
	}

	private fun show(screen: Screen) {
		frame.fit(screen.zoom, screen.column, top, screen.spaceAbove())
		strip.heightOnScreen = top + screen.shown
		current = screen
		places = strip.findPlaces(top + screen.shown)
		lastZoom = frame.zoom
		cover.invalidateSelf()
	}

	/** What does not fill the screen is in the middle of it. A few pixels are only from rounding. */
	private fun Screen.spaceAbove(): Int {
		val space = frame.height - shown * zoom
		return if (space < frame.height / MIN_SPACE) 0 else (space / 2f).roundToInt()
	}

	private fun isInPlace() = frame.isFitted && strip.height == stripHeight &&
		places == strip.findPlaces(strip.heightOnScreen)

	// Moving the strip

	/** Makes the strip tall enough to look ahead, with the screen starting at its row [start]. */
	private fun layOut(start: Int) {
		top = start + resize(stripHeight)
		advance(0)
	}

	/** Makes it a strip that is as tall as the screen again and starts with [row]. */
	private fun release(zoom: Float, row: Int) {
		strip.moveBy(row + resize(frame.stripHeightAt(frame.alignSides(zoom))))
		frame.release(zoom)
		strip.heightOnScreen = 0
		top = 0
		lastZoom = 0f
		current = null
		cover.invalidateSelf()
	}

	/** @return how much further down everything is now, as a tall page can scroll less inside itself in a taller strip */
	private fun resize(height: Int): Int {
		val first = strip.findPlaces().firstOrNull()
		frame.layOutStrip(height)
		return if (first != null && first.page.parent === strip) first.page.contentTop() - first.top else 0
	}

	/** Moves the start of the screen, with the strip as far as that goes. @return how far it went */
	private fun advance(distance: Int): Int {
		val target = top + distance
		val moved = strip.moveBy(target)
		val newTop = max(0, target - moved)
		val result = moved + newTop - top
		top = newTop
		return result
	}

	private fun isLaidOut() = strip.childCount > 0 && strip.height > 0 && frame.height > 0

	/** Whether what comes after a row is known for as long as it takes to fill the screen. */
	private fun isEnoughAfter(row: Int): Boolean {
		val missing = copy.findMissing(row)
		return missing - row >= rowsOnScreen * SCALE_Y || missing >= findStripEnd()
	}

	/** The row of the strip where it ends, or a very large number if that is out of sight. */
	private fun findStripEnd(): Int {
		val last = strip.layoutManager?.run { getChildAt(childCount - 1) } ?: return Int.MAX_VALUE
		val isLast = strip.getChildAdapterPosition(last) == (strip.adapter?.itemCount ?: 0) - 1
		return if (isLast && last.bottom <= strip.height) last.bottom else Int.MAX_VALUE
	}

	/** Above the strip, as it reaches beyond the screen and is not as wide. */
	private inner class Cover : Drawable() {

		private val paint = Paint()
		private val markThickness = strip.resources.resolveDp(2f)
		private val markLength = strip.resources.resolveDp(28f)

		override fun draw(canvas: Canvas) {
			val screen = this@WebtoonScreenFitter.current ?: return
			if (!frame.isFitted) {
				return
			}
			val width = frame.width.toFloat()
			val height = frame.height.toFloat()
			val zoom = frame.zoom
			val left = max(0f, width * (1f - zoom) / 2f)
			val right = width - left
			val start = screen.spaceAbove().toFloat()
			if (screen.beside != null && left > 0f) {
				canvas.fill(0f, 0f, left, height, screen.beside)
				canvas.fill(right, 0f, width, height, screen.beside)
			}
			if (start > 0f) {
				canvas.fill(left, 0f, right, start, screen.above)
				canvas.fill(left, start + screen.shown * zoom, right, height, screen.below)
			}
			if (screen.mark > 0) {
				// Black with white around it, to be seen on any picture
				val y = (start + screen.mark * zoom).roundToInt().toFloat()
				canvas.fill(left, y - markThickness, left + markLength + markThickness, y + markThickness, Color.WHITE)
				canvas.fill(right - markLength - markThickness, y - markThickness, right, y + markThickness, Color.WHITE)
				canvas.fill(left, y - markThickness / 2, left + markLength, y + markThickness / 2, Color.BLACK)
				canvas.fill(right - markLength, y - markThickness / 2, right, y + markThickness / 2, Color.BLACK)
			}
		}

		private fun Canvas.fill(left: Float, top: Float, right: Float, bottom: Float, color: Int) {
			paint.color = color
			drawRect(left, top, right, bottom, paint)
		}

		override fun setAlpha(alpha: Int) = Unit

		override fun setColorFilter(colorFilter: ColorFilter?) = Unit

		@Deprecated("Deprecated in Java")
		override fun getOpacity() = PixelFormat.TRANSLUCENT
	}

	private companion object {

		/** One screen at half the width. Any more hardly makes a difference to what is found. */
		const val SCREENS_LAID_OUT = 2

		const val MAX_BLANK_SCREENS = 4

		const val PLAIN_COLUMN = 8

		// Parts of the height

		/** Less than this is not worth a screen of its own. */
		const val MIN_SCREEN = 35

		/** Less than this is only the space above a panel. */
		const val MIN_MARK = 25
		const val MIN_SPACE = 100
	}
}
