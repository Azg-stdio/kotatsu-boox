package org.koitharu.kotatsu.core.eink

import android.app.Activity
import android.os.Bundle
import org.koitharu.kotatsu.core.ui.DefaultActivityLifecycleCallbacks
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EInkActivityCallbacks @Inject constructor() : DefaultActivityLifecycleCallbacks {

	override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
		EInkMode.applyAnimatorScale(activity)
	}

	override fun onActivityResumed(activity: Activity) {
		EInkMode.applyAnimatorScale(activity)
		// The window is added only after this returns, and that is when the system puts its own scale back
		activity.window?.decorView?.post { EInkMode.applyAnimatorScale(activity) }
	}
}
