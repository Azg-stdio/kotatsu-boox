package org.koitharu.kotatsu.reader.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.koitharu.kotatsu.core.util.ext.observeChanges
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The strips whose writing is too small to read at the width of the screen, as the reader said so. How small it looks depends
 * on the screen, so this stays on the device.
 */
@Singleton
class BiggerWritingStorage @Inject constructor(
	@ApplicationContext context: Context,
) {

	private val prefs = context.getSharedPreferences("bigger_writing", Context.MODE_PRIVATE)

	fun isEnabledFor(mangaId: Long): Boolean = prefs.getBoolean(mangaId.toString(), false)

	fun setEnabledFor(mangaId: Long, isEnabled: Boolean) = prefs.edit {
		if (isEnabled) putBoolean(mangaId.toString(), true) else remove(mangaId.toString())
	}

	/** Once at the start and then for every change. */
	fun observe(): Flow<Unit> = flow {
		emit(Unit)
		prefs.observeChanges().collect { emit(Unit) }
	}
}
