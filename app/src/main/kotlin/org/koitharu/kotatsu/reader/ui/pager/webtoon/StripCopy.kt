package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.core.graphics.withTranslation
import androidx.core.view.iterator
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug

/**
 * What a strip looks like, drawn once more and small, to find out where its panels are.
 *
 * Like that, pages joined in the middle of a panel, space between pages, erased images and the contrast are as the reader sees
 * them, and no page has to be decoded for it.
 */
class StripCopy(private val strip: WebtoonRecyclerView) {

	private var bitmap: Bitmap? = null
	private var pixels = IntArray(0)

	val width get() = bitmap?.width ?: 0
	val height get() = bitmap?.height ?: 0

	/** One unsigned byte of brightness for each pixel, row by row. */
	var luma = ByteArray(0)
		private set

	/** What is around the strip and between its pages. */
	val paper: Int
		get() = ((strip.parent as? View)?.background as? ColorDrawable)?.color ?: Color.WHITE

	/** @return false if it could not be drawn. Pages that have not loaded are left out, see [findMissing] */
	fun take(): Boolean {
		val width = strip.width / SCALE_X
		val height = strip.height / SCALE_Y
		if (width == 0 || height == 0) {
			return false
		}
		val target = bitmap?.takeIf { it.width == width && it.height == height }
			?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap = it }
		target.eraseColor(paper)
		val canvas = Canvas(target)
		canvas.scale(width / strip.width.toFloat(), height / strip.height.toFloat())
		try {
			for (child in strip) {
				if (strip.isInside(child) && !child.isMissing()) {
					canvas.withTranslation(child.left.toFloat(), child.top.toFloat()) {
						clipRect(0, 0, child.width, child.height)
						child.draw(this)
					}
				}
			}
		} catch (e: IllegalArgumentException) {
			// The preview shown until a page has loaded may be a picture that only the graphics chip can draw
			e.printStackTraceDebug()
			return false
		}
		val size = width * height
		if (pixels.size != size) {
			pixels = IntArray(size)
			luma = ByteArray(size)
		}
		target.getPixels(pixels, 0, width, 0, 0, width, height)
		for (i in 0 until size) {
			val p = pixels[i]
			luma[i] = (((p shr 16 and 0xFF) * 77 + (p shr 8 and 0xFF) * 150 + (p and 0xFF) * 29) shr 8).toByte()
		}
		return true
	}

	/** The brightness of some of the rows of the copy. */
	fun rows(from: Int, to: Int): ByteArray = luma.copyOfRange(from * width, to * width)

	/** The colour of a pixel of the copy. */
	fun colorAt(x: Int, y: Int) = pixels[y * width + x]

	/**
	 * Where the strip is not there yet, as an empty space would be taken for a gap.
	 *
	 * @return the first such row of the strip from [top] on, or its height
	 */
	fun findMissing(top: Int): Int {
		var result = strip.height
		for (child in strip) {
			if (strip.isInside(child) && child.bottom > top && child.isMissing()) {
				result = minOf(result, maxOf(top, child.top))
			}
		}
		return result
	}

	/** @return the row of the strip from which on everything is there down to [bottom] */
	fun findPresent(bottom: Int): Int {
		var result = 0
		for (child in strip) {
			if (strip.isInside(child) && child.top < bottom && child.isMissing()) {
				result = maxOf(result, minOf(bottom, child.bottom))
			}
		}
		return result
	}

	private fun View.isMissing(): Boolean {
		val page = this as? WebtoonFrameLayout ?: return true
		return page.isRepinPending || !page.target.isReady
	}

	companion object {

		// Lines go up and down as much as sideways, but only sideways do they have to be seen
		const val SCALE_X = 3
		const val SCALE_Y = 4
	}
}

/** Where a page is, counting what it has been scrolled inside itself. See [WebtoonRecyclerView]. */
data class PagePlace(val page: View, val top: Int)

fun View.contentTop() = top - ((this as? WebtoonFrameLayout)?.target?.getScroll() ?: 0)

/** A page with nothing left of it takes no space, so it is never on the screen. */
fun WebtoonRecyclerView.isInside(child: View, bottom: Int = height) = child.height > 0 && child.top < bottom && child.bottom > 0

fun WebtoonRecyclerView.findPlaces(bottom: Int = height): List<PagePlace> {
	val result = ArrayList<PagePlace>(childCount)
	for (child in this) {
		if (isInside(child, bottom)) {
			result += PagePlace(child, child.contentTop())
		}
	}
	return result
}

/** @return how far the strip really went, as it may have come to its end */
fun WebtoonRecyclerView.moveBy(distance: Int): Int {
	if (distance == 0) {
		return 0
	}
	val places = findPlaces()
	// The one that stays on the screen the longest
	val before = (if (distance > 0) places.lastOrNull() else places.firstOrNull()) ?: return 0
	nestedScrollBy(0, distance)
	return if (before.page.parent === this) {
		before.top - before.page.contentTop()
	} else {
		distance
	}
}
