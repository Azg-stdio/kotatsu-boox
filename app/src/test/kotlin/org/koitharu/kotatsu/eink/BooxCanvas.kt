package org.koitharu.kotatsu.eink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF

/**
 * Draws the way Boox readers do with their "app optimisation" on: a rectangle that is wider or taller than an eighth of
 * the screen loses the colour filter of its paint, and with it the colour of a tint. Seen on a Go 7 with Android 13.
 */
class BooxCanvas(bitmap: Bitmap, private val screenWidth: Int, private val screenHeight: Int) : Canvas(bitmap) {

	override fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) =
		super.drawRoundRect(rect, rx, ry, paint.without(rect.width(), rect.height()))

	override fun drawRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, paint: Paint) =
		super.drawRoundRect(l, t, r, b, rx, ry, paint.without(r - l, b - t))

	override fun drawRect(rect: RectF, paint: Paint) =
		super.drawRect(rect, paint.without(rect.width(), rect.height()))

	override fun drawRect(rect: Rect, paint: Paint) =
		super.drawRect(rect, paint.without(rect.width().toFloat(), rect.height().toFloat()))

	override fun drawRect(l: Float, t: Float, r: Float, b: Float, paint: Paint) =
		super.drawRect(l, t, r, b, paint.without(r - l, b - t))

	private fun Paint.without(width: Float, height: Float): Paint {
		val isLarge = width >= screenWidth / 8 || height >= screenHeight / 8
		return if (isLarge && style == Paint.Style.FILL && colorFilter != null) {
			Paint(this).also { it.colorFilter = null }
		} else {
			this
		}
	}
}
