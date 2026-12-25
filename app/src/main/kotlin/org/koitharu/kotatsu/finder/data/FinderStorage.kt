package org.koitharu.kotatsu.finder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.koitharu.kotatsu.core.util.ext.observeChanges
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SavedSearch(val name: String, val query: FinderQuery)

/** What the reader has told the Finder: their tastes, and the searches worth repeating. Kept on this device alone. */
@Singleton
class FinderStorage @Inject constructor(
	@ApplicationContext context: Context,
) {

	private val prefs = context.getSharedPreferences("finder", Context.MODE_PRIVATE)

	var profile: FinderProfile
		get() = read(KEY_PROFILE, FinderProfile.serializer()) ?: FinderProfile()
		set(value) = prefs.edit { putString(KEY_PROFILE, json.encodeToString(FinderProfile.serializer(), value)) }

	/** The latest first. */
	val searches: List<SavedSearch>
		get() = read(KEY_SEARCHES, searchesSerializer).orEmpty()

	fun observeProfile(): Flow<FinderProfile> = prefs.observe { profile }

	fun observeSearches(): Flow<List<SavedSearch>> = prefs.observe { searches }

	/** Takes the place of the one that has the same name. */
	fun save(search: SavedSearch) = write(listOf(search) + searches.without(search.name))

	fun delete(name: String) = write(searches.without(name))

	private fun List<SavedSearch>.without(name: String) = filterNot { it.name.equals(name, ignoreCase = true) }

	private fun write(searches: List<SavedSearch>) = prefs.edit {
		putString(KEY_SEARCHES, json.encodeToString(searchesSerializer, searches))
	}

	private fun <T> read(key: String, serializer: KSerializer<T>): T? = prefs.getString(key, null)?.let {
		runCatching { json.decodeFromString(serializer, it) }.onFailure { e -> e.printStackTraceDebug() }.getOrNull()
	}

	private fun <T> SharedPreferences.observe(read: () -> T): Flow<T> = observeChanges()
		.onStart { emit(null) }
		.map { read() }
		.distinctUntilChanged()
		.flowOn(Dispatchers.Default)

	companion object {

		private const val KEY_PROFILE = "profile"
		private const val KEY_SEARCHES = "searches"

		private val searchesSerializer = ListSerializer(SavedSearch.serializer())

		/** Everything is written down, so that a saved search goes on being the same if a default changes. */
		val json = Json {
			encodeDefaults = true
			ignoreUnknownKeys = true
			coerceInputValues = true
		}
	}
}
