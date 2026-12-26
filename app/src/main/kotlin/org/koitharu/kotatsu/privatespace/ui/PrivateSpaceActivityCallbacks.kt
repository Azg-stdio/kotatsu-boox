package org.koitharu.kotatsu.privatespace.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import org.koitharu.kotatsu.core.ui.DefaultActivityLifecycleCallbacks
import org.koitharu.kotatsu.main.ui.MainActivity
import org.koitharu.kotatsu.privatespace.domain.PrivateSpace
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts the app again from its main screen whenever the private space has been opened or closed since a screen was
 * made, as when a PIN closed it while the app was away. Every screen then shows the side it is on, the way switching
 * profiles does, and none can be left showing what the space holds after it was closed.
 */
@Singleton
class PrivateSpaceActivityCallbacks @Inject constructor(
	private val privateSpace: PrivateSpace,
) : DefaultActivityLifecycleCallbacks {

	private val madeWhileOpen = WeakHashMap<Activity, Boolean>()

	override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
		madeWhileOpen[activity] = privateSpace.isOpen.value
	}

	override fun onActivityResumed(activity: Activity) {
		val wasOpen = madeWhileOpen[activity] ?: return
		if (wasOpen != privateSpace.isOpen.value) {
			restart(activity)
		}
	}

	override fun onActivityDestroyed(activity: Activity) {
		madeWhileOpen.remove(activity)
	}

	companion object {

		fun restart(activity: Activity) {
			activity.startActivity(
				Intent(activity, MainActivity::class.java)
					.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
			)
			activity.overridePendingTransition(0, 0)
		}
	}
}

@Module
@InstallIn(SingletonComponent::class)
interface PrivateSpaceUiModule {

	@Binds
	@IntoSet
	fun bindActivityCallbacks(callbacks: PrivateSpaceActivityCallbacks): Application.ActivityLifecycleCallbacks
}
