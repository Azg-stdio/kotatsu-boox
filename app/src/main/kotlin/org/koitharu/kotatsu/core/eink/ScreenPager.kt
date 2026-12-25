package org.koitharu.kotatsu.core.eink

import android.content.Context
import android.graphics.Rect
import android.media.AudioManager
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.core.content.getSystemService
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.min

/**
 * Turns lists over a screen at a time with the page buttons of an e-reader, without scrolling through what is between.
 */
object ScreenPager {

	private const val STEP_FACTOR = 0.9f

	/**
	 * @param useVolumeKeys whether the volume keys count as page buttons too: some readers send those for theirs
	 * @return true if the key was meant for a list under [root], even one that has nowhere further to go
	 */
	fun dispatchKeyEvent(root: View, event: KeyEvent, useVolumeKeys: Boolean): Boolean {
		val isForward = when (event.keyCode) {
			KeyEvent.KEYCODE_PAGE_DOWN -> true
			KeyEvent.KEYCODE_PAGE_UP -> false
			KeyEvent.KEYCODE_VOLUME_DOWN -> if (useVolumeKeys && !root.context.isAudioPlaying()) true else return false
			KeyEvent.KEYCODE_VOLUME_UP -> if (useVolumeKeys && !root.context.isAudioPlaying()) false else return false
			else -> return false
		}
		val target = findTarget(root) ?: return false
		if (event.action == KeyEvent.ACTION_DOWN) {
			turn(target, isForward)
		}
		return true
	}

	/** The scrolling view that takes the most of the screen. */
	fun findTarget(root: View): View? {
		var result: View? = null
		var maxArea = 0
		val rect = Rect()
		val queue = ArrayDeque<View>()
		queue.add(root)
		while (queue.isNotEmpty()) {
			val view = queue.removeFirst()
			if (!view.isVisible) {
				continue
			}
			if (view.isPageable() && view.getGlobalVisibleRect(rect)) {
				val area = rect.width() * rect.height()
				if (area > maxArea) {
					maxArea = area
					result = view
				}
				// Whatever is inside goes with it, except for the pages of a pager
			} else if (view is ViewGroup) {
				queue.addAll(view.children)
			}
		}
		return result
	}

	fun turn(view: View, isForward: Boolean) {
		when (view) {
			is RecyclerView -> turnList(view, isForward)
			is NestedScrollView -> {
				val step = view.visibleStep(isForward)
				val consumed = IntArray(2)
				view.startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL)
				view.dispatchNestedPreScroll(0, step, consumed, null)
				view.scrollBy(0, step - consumed[1])
				view.stopNestedScroll()
			}

			else -> view.scrollBy(0, view.visibleStep(isForward))
		}
	}

	private fun turnList(view: RecyclerView, isForward: Boolean) {
		view.stopScroll()
		val lm = view.layoutManager as? LinearLayoutManager
		if (lm == null || lm.reverseLayout) {
			view.nestedScrollBy(0, view.visibleStep(isForward))
			return
		}
		val top = view.paddingTop
		val bottom = view.visibleBottom()
		if (isForward) {
			view.nestedScrollBy(0, forwardDistance(lm, top, bottom) ?: view.visibleStep(isForward = true))
		} else {
			view.nestedScrollBy(0, backwardDistance(lm, top, bottom) ?: view.visibleStep(isForward = false))
			// A row cut in half at the top goes, it is the first one of the next step back
			val first = lm.findFirstVisibleItemPosition()
			val firstView = lm.findViewByPosition(first) ?: return
			val overlap = lm.getDecoratedTop(firstView) - top
			val rowBottom = lm.getDecoratedBottom(firstView)
			if (first > 0 && overlap < 0 && rowBottom - top < (bottom - top) / 2) {
				view.nestedScrollBy(0, rowBottom - top)
			}
		}
	}

	/** Up to where the first row not shown in full gets to the top, or null if there is no such row to go by. */
	private fun forwardDistance(lm: LinearLayoutManager, top: Int, bottom: Int): Int? {
		val lastView = lm.findViewByPosition(lm.findLastVisibleItemPosition()) ?: return null
		var target = Int.MAX_VALUE
		for (i in 0 until lm.childCount) {
			val child = lm.getChildAt(i) ?: continue
			if (lm.getDecoratedBottom(child) > bottom && lm.getDecoratedTop(child) < bottom) {
				target = min(target, lm.getDecoratedTop(child))
			}
		}
		if (target == Int.MAX_VALUE) {
			target = lm.getDecoratedBottom(lastView)
		}
		// Less than half a screen means that one row is taller than what is left of it
		return (target - top).takeIf { it > (bottom - top) / 2 }
	}

	private fun backwardDistance(lm: LinearLayoutManager, top: Int, bottom: Int): Int? {
		var target = Int.MIN_VALUE
		for (i in 0 until lm.childCount) {
			val child = lm.getChildAt(i) ?: continue
			if (lm.getDecoratedTop(child) < top && lm.getDecoratedBottom(child) > top) {
				target = max(target, lm.getDecoratedBottom(child))
			}
		}
		if (target == Int.MIN_VALUE) {
			target = top
		}
		return (target - bottom).takeIf { -it > (bottom - top) / 2 }
	}

	private fun View.isPageable(): Boolean = when (this) {
		is RecyclerView -> layoutManager?.canScrollVertically() == true && isScrollable()
		is NestedScrollView, is ScrollView -> isScrollable()
		else -> false
	}

	private fun View.isScrollable() = canScrollVertically(1) || canScrollVertically(-1)

	private fun View.visibleStep(isForward: Boolean): Int {
		val step = max(1, ((visibleBottom() - paddingTop) * STEP_FACTOR).toInt())
		return if (isForward) step else -step
	}

	/** Below a collapsing toolbar the end of the list is under the edge of the screen. */
	private fun View.visibleBottom(): Int {
		val rect = Rect()
		val end = height - paddingBottom
		return if (getLocalVisibleRect(rect)) min(end, rect.bottom - scrollY) else end
	}

	private fun Context.isAudioPlaying(): Boolean = getSystemService<AudioManager>()?.isMusicActive == true
}
