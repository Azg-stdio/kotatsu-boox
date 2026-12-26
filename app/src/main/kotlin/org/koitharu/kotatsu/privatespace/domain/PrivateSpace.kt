package org.koitharu.kotatsu.privatespace.domain

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.db.TABLE_FAVOURITES
import org.koitharu.kotatsu.core.db.TABLE_HISTORY
import org.koitharu.kotatsu.core.os.AppShortcutManager
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.observeAsFlow
import org.koitharu.kotatsu.list.domain.LibraryScope
import org.koitharu.kotatsu.privatespace.data.PrivateMangaEntity
import org.koitharu.kotatsu.privatespace.data.PrivateSpaceDatabase
import org.koitharu.kotatsu.widget.WidgetUpdater
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * A library of its own, for titles the reader wants kept apart. While it is open, the lists of the library show only its
 * titles; while it is closed, they show all but those. What goes in is up to the reader: whatever is first read, added
 * to favourites or bookmarked while it is open, and any title moved in from its menu. Nothing is put in for being adult.
 *
 * Its titles stay on the device: the sync neither sends them nor takes the server's copy of them.
 */
@Singleton
class PrivateSpace @Inject constructor(
	private val settings: AppSettings,
	private val database: PrivateSpaceDatabase,
	private val mangaDatabase: Provider<MangaDatabase>,
	private val shortcuts: Provider<AppShortcutManager>,
	private val widgets: Provider<WidgetUpdater>,
) {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

	val isOpen: StateFlow<Boolean> = settings.observeAsFlow(AppSettings.KEY_PRIVATE_SPACE_OPEN) { isPrivateSpaceOpen }
		.stateIn(scope, SharingStarted.Eagerly, settings.isPrivateSpaceOpen)

	/** Null until read from the database. */
	private val ids: StateFlow<Set<Long>?> = database.getPrivateMangaDao().observeIds()
		.map { it.toSet() }
		.stateIn(scope, SharingStarted.Eagerly, null)

	/** What the lists of the library show now. */
	val libraryScope: Flow<LibraryScope> = combine(isOpen, ids.filterNotNull()) { open, ids ->
		LibraryScope(ids, isPrivate = open)
	}.distinctUntilChanged()

	/** What is seen outside the app, such as widgets, shortcuts and notifications, which never show the space. */
	val outsideScope: Flow<LibraryScope> = ids.filterNotNull().map { LibraryScope.outside(it) }.distinctUntilChanged()

	val hasPin: Boolean
		get() = settings.privateSpacePinHash != null

	init {
		// With a PIN, leaving the app closes the space, as anyone could pick up the device after that
		scope.launch(Dispatchers.Main) {
			ProcessLifecycleOwner.get().lifecycle.addObserver(
				object : DefaultLifecycleObserver {
					override fun onStop(owner: LifecycleOwner) {
						if (hasPin) {
							close()
						}
					}
				},
			)
		}
	}

	suspend fun currentScope(): LibraryScope = libraryScope.first()

	suspend fun currentOutsideScope(): LibraryScope = outsideScope.first()

	suspend fun isPrivate(mangaId: Long): Boolean = mangaId in ids.filterNotNull().first()

	/** Without waiting for the database to be read, for a menu: false until it is. */
	fun isPrivateNow(mangaId: Long): Boolean = ids.value?.contains(mangaId) == true

	fun observeIsPrivate(mangaId: Long): Flow<Boolean> = ids.filterNotNull().map { mangaId in it }.distinctUntilChanged()

	/** @return false if [pin] is not the one that was set */
	fun open(pin: String?): Boolean {
		val hash = settings.privateSpacePinHash
		if (hash != null && (pin == null || hash(pin) != hash)) {
			return false
		}
		settings.setPrivateSpaceOpen(true)
		return true
	}

	fun close() {
		settings.setPrivateSpaceOpen(false)
	}

	/** @param pin null to open without one */
	fun setPin(pin: String?) {
		settings.privateSpacePinHash = pin?.let(::hash)
	}

	suspend fun moveIn(mangaId: Long) {
		withContext(Dispatchers.IO) {
			database.getPrivateMangaDao().upsert(PrivateMangaEntity(mangaId, System.currentTimeMillis()))
		}
		awaitKnown(mangaId, isPrivate = true)
		onOutsideChanged()
	}

	suspend fun moveOut(mangaId: Long) {
		withContext(Dispatchers.IO) {
			database.getPrivateMangaDao().delete(mangaId)
		}
		awaitKnown(mangaId, isPrivate = false)
		onOutsideChanged()
	}

	/** The ids are read again after the database says it has changed, which is not at once. */
	private suspend fun awaitKnown(mangaId: Long, isPrivate: Boolean) {
		withTimeoutOrNull(AWAIT_TIMEOUT) {
			ids.filterNotNull().first { (mangaId in it) == isPrivate }
		}
	}

	/** Shortcuts and widgets are only made again when the main database changes, which moving a title does not do. */
	private fun onOutsideChanged() {
		val tables = setOf(TABLE_HISTORY, TABLE_FAVOURITES)
		shortcuts.get().onInvalidated(tables)
		widgets.get().onInvalidated(tables)
	}

	/**
	 * Called before a title is read, added to favourites or bookmarked. While the space is open, a title the library
	 * does not have yet goes into it; one it has already stays where it is.
	 *
	 * While it is closed, a title of the space that has been taken out of the library entirely comes back out, or
	 * reading it again would hide it.
	 */
	suspend fun onAddedToLibrary(mangaId: Long) {
		val isPrivate = isPrivate(mangaId)
		if (isOpen.value == isPrivate) {
			return
		}
		val db = mangaDatabase.get()
		val isInLibrary = db.getHistoryDao().find(mangaId) != null || db.getFavouritesDao().findCategoriesCount(mangaId) > 0
		when {
			isOpen.value && !isInLibrary && !isPrivate -> moveIn(mangaId)
			!isOpen.value && !isInLibrary && isPrivate -> moveOut(mangaId)
		}
	}

	/** For the sync, which works on a thread of its own. */
	fun findIdsBlocking(): Set<Long> = database.getPrivateMangaDao().findIdsBlocking().toSet()

	private fun hash(pin: String): String = MessageDigest.getInstance("SHA-256")
		.digest(("kotatsu-private-space:$pin").toByteArray())
		.joinToString("") { "%02x".format(it) }

	private companion object {

		const val AWAIT_TIMEOUT = 2_000L
	}
}
