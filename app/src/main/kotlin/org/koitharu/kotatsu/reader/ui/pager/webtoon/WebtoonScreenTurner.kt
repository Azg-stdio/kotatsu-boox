package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.core.graphics.withTranslation
import androidx.core.view.iterator
import androidx.recyclerview.widget.RecyclerView
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.core.util.ext.resolveDp
import org.koitharu.kotatsu.reader.domain.StripScreen

/**
 * Turns a strip a screen at a time, as if it had pages: each screen ends at a gap between two panels, and the next one
 * starts there. What would have been cut off by the bottom of the screen is covered, as it comes next. See [StripScreen]
 * for how that place is found.
 *
 * If there is no gap, some of the last screen stays and a mark at both sides shows where it ended. The same goes for when
 * the strip was moved by hand, as there is no telling what has been read of it: only turning it ever covers anything.
 *
 * It all comes from what is on the screen, drawn once more and small. That way pages joined in the middle of a panel, space
 * between pages, erased images and the contrast are as the reader sees them, and no page has to be decoded for it.
 *
 * @param canTurn whether to do this at all, asked each time as it depends on settings
 */
class WebtoonScreenTurner(
	private val strip: WebtoonRecyclerView,
	private val canTurn: () -> Boolean,
) : RecyclerView.ItemDecoration() {

	/** Where a page is, counting what it has been scrolled inside itself. See [WebtoonRecyclerView]. */
	private data class Place(val page: View, val top: Int)

	/**
	 * @param end where it ends and the next one starts, or null if that is not known yet
	 * @param coverColor what to cover the rest with, or null to leave it as it is
	 * @param mark where the last screen ended, or 0 if there is nothing of it on this one
	 */
	private class Screen(val height: Int, val places: List<Place>, val end: Int?, val coverColor: Int?, val mark: Int)

	/** The screen as it was left. Of no use once anything has moved, see [isInPlace]. */
	private var current: Screen? = null

	/** How far each screen is from the one before, to go back to the very same ones. */
	private val steps = ArrayDeque<Int>()

	private var isTurning = false
	private var isMovedByHand = false

	private var copy: Bitmap? = null
	private var pixels = IntArray(0)
	private var luma = ByteArray(0)

	private val paint = Paint()
	private val markThickness = strip.resources.resolveDp(2f)
	private val markLength = strip.resources.resolveDp(28f)

	/** Without anything to go by, a part of the last screen stays. */
	private val blindStep: Int
		get() = strip.height * 9 / 10

	fun turn(isForward: Boolean) {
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
	}

	/** To be called for every scroll, whoever made it. */
	fun onScrolled() {
		if (isTurning) {
			return
		}
		isMovedByHand = true
		if (current != null) {
			current = null
			strip.invalidate()
		}
	}

	/** To be called when a page has been loaded and put in its place, which may be after its screen was turned to. */
	fun onPageReady() {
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
		var moved = move(end)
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
			val skipped = if (blank > 0) move(blank) else 0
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
			move(-step)
		} else {
			move(-blindStep)
			val start = look()?.findStart() ?: 0
			if (start > 0) {
				move(start * SCALE_Y)
			}
		}
		current = describe(look(), mark = 0)
	}

	/** @return how far the strip really went, as it may have come to its end */
	private fun move(distance: Int): Int {
		val places = findPlaces()
		// The one that stays on the screen the longest
		val before = (if (distance > 0) places.lastOrNull() else places.firstOrNull()) ?: return 0
		strip.nestedScrollBy(0, distance)
		return if (before.page.parent === strip) {
			before.top - before.page.contentTop()
		} else {
			distance
		}
	}

	private fun describe(screen: StripScreen?, mark: Int): Screen {
		val end = screen?.findEnd()
		return Screen(
			height = strip.height,
			places = findPlaces(),
			end = end?.toPixels(),
			coverColor = if (end != null && end.isGap && end.isCutShort) {
				copy?.run { getPixel(width / 2, end.row) }
			} else {
				null
			},
			mark = if (mark > strip.height / MIN_MARK) mark else 0,
		)
	}

	/** @return null if there is a page that is not there yet, as an empty space would be taken for a gap */
	private fun look(): StripScreen? {
		val width = strip.width / SCALE_X
		val height = strip.height / SCALE_Y
		if (width == 0 || height == 0) {
			return null
		}
		for (child in strip) {
			val page = child as? WebtoonFrameLayout ?: return null
			if (page.isOnScreen() && (page.isRepinPending || !page.target.isReady)) {
				return null
			}
		}
		val bitmap = copy?.takeIf { it.width == width && it.height == height }
			?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { copy = it }
		bitmap.eraseColor(((strip.parent as? View)?.background as? ColorDrawable)?.color ?: Color.WHITE)
		val canvas = Canvas(bitmap)
		canvas.scale(width / strip.width.toFloat(), height / strip.height.toFloat())
		try {
			for (child in strip) {
				if (child.isOnScreen()) {
					canvas.withTranslation(child.left.toFloat(), child.top.toFloat()) {
						clipRect(0, 0, child.width, child.height)
						child.draw(this)
					}
				}
			}
		} catch (e: IllegalArgumentException) {
			// The preview shown until a page has loaded may be a picture that only the graphics chip can draw
			e.printStackTraceDebug()
			return null
		}
		val size = width * height
		if (pixels.size != size) {
			pixels = IntArray(size)
			luma = ByteArray(size)
		}
		bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
		for (i in 0 until size) {
			val p = pixels[i]
			luma[i] = (((p shr 16 and 0xFF) * 77 + (p shr 8 and 0xFF) * 150 + (p and 0xFF) * 29) shr 8).toByte()
		}
		return StripScreen(width, height, luma)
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

	private fun Screen.isInPlace() = height == strip.height && places == findPlaces()

	private fun findPlaces(): List<Place> {
		val result = ArrayList<Place>(strip.childCount)
		for (child in strip) {
			if (child.isOnScreen()) {
				result += Place(child, child.contentTop())
			}
		}
		return result
	}

	private fun View.contentTop() = top - ((this as? WebtoonFrameLayout)?.target?.getScroll() ?: 0)

	/** A page with nothing left of it takes no space, so it is never on the screen. */
	private fun View.isOnScreen() = height > 0 && top < strip.height && bottom > 0

	private fun StripScreen.End.toPixels() = row * SCALE_Y

	private companion object {

		// Lines go up and down as much as sideways, but only sideways do they have to be seen
		const val SCALE_X = 3
		const val SCALE_Y = 4

		const val MAX_BLANK_SCREENS = 4

		/** Parts of the height. Less than this is only the space above a panel. */
		const val MIN_MARK = 25
	}
}
