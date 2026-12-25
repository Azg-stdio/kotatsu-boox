package org.koitharu.kotatsu.core.eink

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import java.lang.reflect.Method

/**
 * Whether the app is running in its e-ink mode, for code that has no settings at hand.
 *
 * The value is a copy of [org.koitharu.kotatsu.core.prefs.AppSettings.isEInkModeEnabled], kept up to date by the
 * settings themselves.
 */
object EInkMode {

	@Volatile
	var isActive: Boolean = false
		internal set

	private val setDurationScale: Method? by lazy(LazyThreadSafetyMode.PUBLICATION) { findDurationScaleSetter() }

	/**
	 * Makes every animator of this process finish at once, the same way as "Animator duration scale: off" in the
	 * developer options does for the whole device. One switch covers what the app animates itself as well as what
	 * AppCompat, Material and RecyclerView do.
	 *
	 * The system sets the scale by itself when the first window is added, so this has to be repeated after that.
	 */
	fun applyAnimatorScale(context: Context) {
		val method = setDurationScale ?: return
		val scale = if (isActive) {
			0f
		} else {
			Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
		}
		runCatching {
			method.invoke(null, scale)
		}.onFailure {
			it.printStackTraceDebug()
		}
	}

	// Not a part of the SDK, but on the list of what apps may still use. Without it the app only loses the shortcut:
	// whatever asks Context.isAnimationsEnabled stays still anyway.
	@SuppressLint("SoonBlockedPrivateApi", "DiscouragedPrivateApi", "PrivateApi")
	private fun findDurationScaleSetter(): Method? = runCatching {
		ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType).apply {
			isAccessible = true
		}
	}.onFailure {
		it.printStackTraceDebug()
	}.getOrNull()
}
