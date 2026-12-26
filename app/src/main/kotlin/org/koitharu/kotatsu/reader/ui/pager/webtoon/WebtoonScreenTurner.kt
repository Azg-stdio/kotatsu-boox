package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.recyclerview.widget.RecyclerView
import org.koitharu.kotatsu.core.util.ext.resolveDp
import org.koitharu.kotatsu.reader.domain.StripScreen
import org.koitharu.kotatsu.reader.ui.pager.webtoon.StripCopy.Companion.SCALE_Y

/**
 * Turns a strip a screen at a time, as if it had pages: each screen ends at a gap between two panels, and the next one
 * starts there. What would have been cut off by the bottom of the screen is covered, as it comes next. See [StripScreen]
 * for how that place is found.
 *
 * If there is no gap, some of the last screen stays and a mark at both sides shows where it ended. The same goes for when
 * the strip was moved by hand, as there is no telling what has been read of it: only turning it ever covers anything.
 *
 * It all comes from what is on the screen, see [StripCopy]. The width of the strip stays as it is: [WebtoonScreenFitter] is for
 * when it can change.
 *
 * @param canTurn whether to do this at all, asked each time as it depends on settings
 */
class WebtoonScreenTurner(
	private val strip: WebtoonRecyclerView,
	private val canTurn: () -> Boolean,
) : RecyclerView.ItemDecoration(), StripTurner {

	/**
	 * @param end where it ends and the next one starts, or null if that is not known yet
	 * @param coverColor what to cover the rest with, or null to leave it as it is
	 * @param mark where the last screen ended, or 0 if there is nothing of it on this one
	 */
	private class Screen(val height: Int, val places: List<PagePlace>, val end: Int?, val coverColor: Int?, val mark: Int)

	/** The screen as it was left. Of no use once anything has moved, see [isInPlace]. */
	private var current: Screen? = null

	/** How far each screen is from the one before, to go back to the very same ones. */
	private val steps = ArrayDeque<Int>()

	private var isTurning = false
	private var isMovedByHand = false

	private val copy = StripCopy(strip)
	private val paint = Paint()
	private val markThickness = strip.resources.resolveDp(2f)
	private val markLength = strip.resources.resolveDp(28f)

	/** Without anything to go by, a part of the last screen stays. */
	private val blindStep: Int
		get() = strip.height * 9 / 10

	override fun turn(isForward: Boolean): Boolean {
		if (!canTurn()) {
			return false
		}
		strip.stopScroll()
		val shown = current?.takeIf { it.isInPlace() }
		if (shown == null) {
			steps.clear()
		}
		isTurning = true
		try {
			if (isForward) {
				goForward(shown)
			} else {
				goBack()
			}
		} finally {
			isTurning = false
		}
		isMovedByHand = false
		strip.invalidate()
		return true
	}

	override fun onScrolled() {
		if (isTurning) {
			return
		}
		isMovedByHand = true
		if (current != null) {
			current = null
			strip.invalidate()
		}
	}

	override fun onPageReady() {
		if (isTurning || isMovedByHand || !canTurn()) {
			return
		}
		val shown = current?.takeIf { it.isInPlace() }
		if (shown?.end != null) {
			return
		}
		val screen = look() ?: return
		current = describe(screen, shown?.mark ?: 0)
		strip.invalidate()
	}

	private fun goForward(shown: Screen?) {
		val end = shown?.end ?: look()?.findEnd()?.toPixels() ?: blindStep
		// With the rest covered, nothing after the end has been read
		val read = if (shown?.coverColor != null) end else strip.height
		var moved = strip.moveBy(end)
		if (moved == 0) {
			return // The end of the strip
		}
		var screen = look()
		for (i in 0 until MAX_BLANK_SCREENS) {
			// Space without anything in it can take several screens, which look as if nothing was loaded
			val blank = when {
				screen == null -> 0
				screen.isBlank() -> blindStep
				else -> screen.blankRowsAtTop() * SCALE_Y
			}
			val skipped = if (blank > 0) strip.moveBy(blank) else 0
			if (skipped == 0) {
				break
			}
			moved += skipped
			screen = look()
		}
		steps.addLast(moved)
		current = describe(screen, read - moved)
	}

	private fun goBack() {
		val step = steps.removeLastOrNull()
		if (step != null) {
			strip.moveBy(-step)
		} else {
			strip.moveBy(-blindStep)
			val start = look()?.findStart() ?: 0
			if (start > 0) {
				strip.moveBy(start * SCALE_Y)
			}
		}
		current = describe(look(), mark = 0)
	}

	private fun describe(screen: StripScreen?, mark: Int): Screen {
		val end = screen?.findEnd()
		return Screen(
			height = strip.height,
			places = strip.findPlaces(),
			end = end?.toPixels(),
			coverColor = if (end != null && end.isGap && end.isCutShort) {
				copy.colorAt(copy.width / 2, end.row)
			} else {
				null
			},
			mark = if (mark > strip.height / MIN_MARK) mark else 0,
		)
	}

	/** @return null if there is a page that is not there yet, as an empty space would be taken for a gap */
	private fun look(): StripScreen? = if (copy.findMissing(0) >= strip.height && copy.take()) {
		StripScreen(copy.width, copy.height, copy.luma)
	} else {
		null
	}

	override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
		val screen = current ?: return
		if (screen.coverColor == null && screen.mark == 0 || !screen.isInPlace()) {
			return
		}
		val width = parent.width.toFloat()
		if (screen.coverColor != null && screen.end != null) {
			paint.color = screen.coverColor
			c.drawRect(0f, screen.end.toFloat(), width, screen.height.toFloat(), paint)
		}
		if (screen.mark != 0) {
			// Black with white around it, to be seen on any picture
			val y = screen.mark.toFloat()
			paint.color = Color.WHITE
			c.drawRect(0f, y - markThickness, markLength + markThickness, y + markThickness, paint)
			c.drawRect(width - markLength - markThickness, y - markThickness, width, y + markThickness, paint)
			paint.color = Color.BLACK
			c.drawRect(0f, y - markThickness / 2, markLength, y + markThickness / 2, paint)
			c.drawRect(width - markLength, y - markThickness / 2, width, y + markThickness / 2, paint)
		}
	}

	private fun Screen.isInPlace() = height == strip.height && places == strip.findPlaces()

	private fun StripScreen.End.toPixels() = row * SCALE_Y

	private companion object {

		const val MAX_BLANK_SCREENS = 4

		/** Parts of the height. Less than this is only the space above a panel. */
		const val MIN_MARK = 25
	}
}
