package org.koitharu.kotatsu.core.eink

import android.graphics.RectF
import android.view.View
import com.google.android.material.shape.CornerSize
import com.google.android.material.shape.EdgeTreatment
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.shape.Shapeable
import kotlin.math.min

/**
 * Keeps the colours of buttons on Boox readers.
 *
 * Their system has an "app optimisation", on by default, that puts its own colour filter in the paint of every rounded
 * rectangle wider or taller than an eighth of the screen. The background of a Material button is black with its real
 * colour as a filter, so it comes out black, with black text on it in most cases. Shapes drawn as a path are left alone,
 * and a shape is drawn as one if any of its edges is of a class of its own, even one that is just as straight.
 */
object EInkShapes {

	fun protect(view: View) {
		if (EInkMode.isActive && view is Shapeable) {
			view.shapeAppearanceModel = drawnAsPath(view.shapeAppearanceModel)
		}
	}

	private fun drawnAsPath(shape: ShapeAppearanceModel) = shape.toBuilder()
		.setTopEdge(StraightEdge())
		.setTopLeftCornerSize(LimitedCornerSize(shape.topLeftCornerSize))
		.setTopRightCornerSize(LimitedCornerSize(shape.topRightCornerSize))
		.setBottomLeftCornerSize(LimitedCornerSize(shape.bottomLeftCornerSize))
		.setBottomRightCornerSize(LimitedCornerSize(shape.bottomRightCornerSize))
		.build()

	private class StraightEdge : EdgeTreatment()

	/** Corners larger than half of the shape are cut to fit in a rounded rectangle, but would cross over in a path. */
	private class LimitedCornerSize(private val size: CornerSize) : CornerSize {

		override fun getCornerSize(bounds: RectF): Float =
			min(size.getCornerSize(bounds), min(bounds.width(), bounds.height()) / 2f)
	}
}
