package org.koitharu.kotatsu.core.eink

import androidx.annotation.Keep
import androidx.annotation.StringRes
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.reader.domain.ReaderColorFilter

/**
 * Ready-made settings of the reader's colour filter. A bit of extra brightness makes paper that is almost white fully so,
 * which would otherwise show up as a pattern of grey dots.
 */
@Keep
enum class EInkContrast(
	@StringRes val titleResId: Int,
	val filter: ReaderColorFilter?,
) {

	ORIGINAL(R.string.eink_contrast_original, null),
	GRAYSCALE(R.string.eink_contrast_grayscale, grayscale(brightness = 0f, contrast = 0f)),
	CRISP(R.string.eink_contrast_crisp, grayscale(brightness = 0.05f, contrast = 0.2f)),
	STRONG(R.string.eink_contrast_strong, grayscale(brightness = 0.1f, contrast = 0.45f)),
	BRIGHT(R.string.eink_contrast_bright, grayscale(brightness = 0.3f, contrast = 0.15f)),
	;

	companion object {

		val DEFAULT = CRISP
	}
}

private fun grayscale(brightness: Float, contrast: Float) = ReaderColorFilter(
	brightness = brightness,
	contrast = contrast,
	isInverted = false,
	isGrayscale = true,
	isBookBackground = false,
)
