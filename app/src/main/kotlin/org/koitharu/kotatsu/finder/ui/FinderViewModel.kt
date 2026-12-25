package org.koitharu.kotatsu.finder.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.finder.data.FinderStorage
import org.koitharu.kotatsu.finder.data.SavedSearch
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderQueryParser
import org.koitharu.kotatsu.finder.domain.FinderResult
import org.koitharu.kotatsu.finder.domain.FinderSearch
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.TitleLocator
import org.koitharu.kotatsu.list.ui.model.ButtonFooter
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingFooter
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.toErrorFooter
import org.koitharu.kotatsu.list.ui.model.toErrorState
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import javax.inject.Inject

@HiltViewModel
class FinderViewModel @Inject constructor(
	private val savedStateHandle: SavedStateHandle,
	private val searchFactory: FinderSearch.Factory,
	private val locator: TitleLocator,
	private val storage: FinderStorage,
	private val settings: AppSettings,
) : BaseViewModel() {

	/** What is being shown, or null for the screen to choose from. */
	val query = MutableStateFlow(savedStateHandle.get<String>(AppRouter.KEY_QUERY)?.let(::decode))

	/** The one in the filters, which is only searched for once they are closed. */
	val draft = MutableStateFlow(query.value ?: newQuery())

	val profile: StateFlow<FinderProfile> = storage.observeProfile()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, storage.profile)

	val isExplicitAvailable: Boolean
		get() = !settings.contentFilter.isAdultBlocked

	val onOpenManga = MutableEventFlow<Manga>()
	val onSearchByName = MutableEventFlow<String>()

	/** There is a screen to go back to, as opposed to a search that was opened from somewhere else. */
	private val hasStart: Boolean = savedStateHandle.get<Boolean>(KEY_HAS_START)
		?: (query.value == null).also { savedStateHandle[KEY_HAS_START] = it }

	private val results = MutableStateFlow(Results())

	val isBusy: StateFlow<Boolean> = combine(query, results, isLoading) { query, results, isLoading ->
		(query != null && results.isLoading) || isLoading
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, false)

	private var search: FinderSearch? = null
	private var searchJob: Job? = null
	private var openJob: Job? = null

	/** The end of the list came up while still looking, and nothing will tell again once it is done. */
	@Volatile
	private var isMoreWanted = false

	val content: StateFlow<List<ListModel>> = combine(
		query,
		results,
		storage.observeSearches(),
		profile,
	) { query, results, searches, profile ->
		if (query == null) buildStart(searches, profile) else results.toList(query)
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, listOf(LoadingState()))

	init {
		query.value?.let(::search)
		settings.observeContentFilter()
			.drop(1)
			.onEach { query.value?.let(::search) }
			.launchIn(viewModelScope + Dispatchers.Default)
	}

	fun search(value: FinderQuery) {
		searchJob?.cancel()
		openJob?.cancel()
		results.value = Results(isLoading = true)
		setQuery(value)
		search = searchFactory.create(value)
		loadMore()
	}

	/** Words that all are filters are taken for those, and anything else for a title. */
	fun searchText(text: String) {
		val parsed = FinderQueryParser.parse(text)
		search(parsed?.with(profile.value) ?: (query.value ?: FinderQuery()).copy(text = text.trim()))
	}

	fun loadMore() {
		val current = search ?: return
		if (searchJob?.isActive == true || current.isFinished) {
			return
		}
		results.update { it.copy(isLoading = true, error = null) }
		searchJob = launchJob(Dispatchers.Default) {
			var found = 0
			val error = runCatchingCancellable {
				if (query.value?.isReadableOnly == true && !locator.hasSources()) {
					update(current) { it.copy(isLoading = false, isWithoutSources = true) }
					return@launchJob
				}
				do {
					isMoreWanted = false
					val before = found
					current.findMore { batch ->
						found += batch.size
						update(current) { it.copy(items = it.items + batch.map { r -> r.toModel() }) }
					}
				} while (isMoreWanted && found > before && !current.isFinished)
			}.onFailure { it.printStackTraceDebug() }.exceptionOrNull()
			update(current) {
				it.copy(
					isLoading = false,
					error = error,
					isFinished = current.isFinished,
					// Goes on by itself for as long as it finds something, and otherwise asks
					isStalled = error == null && found == 0,
					missing = current.missing,
				)
			}
		}
	}

	/** Another search may have been started in the meantime. */
	private inline fun update(source: FinderSearch, transform: (Results) -> Results) {
		if (search === source) {
			results.update(transform)
		}
	}

	/** Some may have been turned on in the meantime. */
	fun checkSources() {
		if (results.value.isWithoutSources) {
			query.value?.let(::search)
		}
	}

	/** Called when the end of the list comes up, which it also does with nothing left to find or after a failure. */
	fun onEndReached() {
		val current = results.value
		if (current.isLoading) {
			isMoreWanted = true
		} else if (current.error == null && !current.isStalled && !current.isWithoutSources) {
			loadMore()
		}
	}

	/** @return false if there is nowhere to go back to */
	fun goBack(): Boolean {
		if (query.value == null || !hasStart) {
			return false
		}
		searchJob?.cancel()
		openJob?.cancel()
		search = null
		setQuery(null)
		return true
	}

	fun canGoBack(query: FinderQuery?): Boolean = query != null && hasStart

	fun editFilters() {
		draft.value = query.value ?: newQuery()
	}

	fun resetDraft() {
		draft.value = newQuery()
	}

	fun searchDraft() {
		if (draft.value != query.value) {
			search(draft.value)
		}
	}

	fun showUnreadable() {
		search((query.value ?: return).copy(isReadableOnly = false))
	}

	fun toggleTaste(theme: FinderTheme) {
		storage.profile = storage.profile.toggle(theme)
	}

	fun save(name: String, query: FinderQuery) = storage.save(SavedSearch(name, query))

	fun deleteSaved(name: String) = storage.delete(name)

	fun open(item: FinderTitleModel) {
		if (item.match != null) {
			onOpenManga.call(item.match.manga)
			return
		}
		openJob?.cancel()
		openJob = launchLoadingJob(Dispatchers.Default) {
			val match = locator.locate(item.title)
			if (match != null) {
				onOpenManga.call(match.manga)
			} else {
				onSearchByName.call(item.title.title)
			}
		}
	}

	private fun newQuery() = FinderQuery().with(storage.profile)

	private fun setQuery(value: FinderQuery?) {
		query.value = value
		savedStateHandle[AppRouter.KEY_QUERY] = value?.let {
			FinderStorage.json.encodeToString(FinderQuery.serializer(), it)
		}
	}

	private fun decode(value: String): FinderQuery? = runCatching {
		FinderStorage.json.decodeFromString(FinderQuery.serializer(), value)
	}.getOrNull()

	private fun buildStart(searches: List<SavedSearch>, profile: FinderProfile): List<ListModel> = buildList {
		add(FinderShortcut.NewSearch(R.drawable.ic_filter_menu))
		add(FinderShortcut.Profile(R.drawable.ic_heart_outline, profile))
		if (searches.isNotEmpty()) {
			add(ListHeader(R.string.finder_saved))
			searches.mapTo(this) { FinderShortcut.Saved(R.drawable.ic_bookmark, it) }
		}
		add(ListHeader(R.string.finder_presets))
		addAll(FinderPresets.get(profile))
	}

	private data class Results(
		val items: List<FinderTitleModel> = emptyList(),
		val isLoading: Boolean = false,
		val error: Throwable? = null,
		val isFinished: Boolean = false,
		val isStalled: Boolean = false,
		val isWithoutSources: Boolean = false,
		/** How many would fit, but are in none of the sources. */
		val missing: Int = 0,
	) {

		fun toList(query: FinderQuery): List<ListModel> = when {
			items.isNotEmpty() -> items + listOfNotNull(
				when {
					error != null -> error.toErrorFooter()
					isStalled && !isFinished -> ButtonFooter(R.string.finder_look_further)
					isFinished -> null
					else -> LoadingFooter()
				},
			)

			error != null -> listOf(error.toErrorState())
			isWithoutSources -> listOf(
				EmptyState(
					icon = R.drawable.ic_empty_common,
					textPrimary = R.string.no_manga_sources,
					textSecondary = R.string.no_manga_sources_text,
					actionStringRes = R.string.catalog,
				),
			)

			isLoading -> listOf(LoadingState(if (query.isReadableOnly) R.string.finder_looking else 0))
			missing > 0 && query.isReadableOnly -> listOfNotNull(
				EmptyState(
					icon = R.drawable.ic_empty_common,
					textPrimary = R.string.finder_nothing_readable,
					textSecondary = R.string.finder_nothing_readable_summary,
					actionStringRes = R.string.finder_show_anyway,
				),
				if (isFinished) null else ButtonFooter(R.string.finder_look_further),
			)

			else -> listOfNotNull(
				EmptyState(
					icon = R.drawable.ic_empty_common,
					textPrimary = R.string.finder_nothing,
					textSecondary = R.string.finder_nothing_summary,
					actionStringRes = R.string.finder_filters,
				),
				if (isFinished) null else ButtonFooter(R.string.finder_look_further),
			)
		}
	}

	private fun FinderResult.toModel() = FinderTitleModel(
		title = title,
		match = match,
		wanted = query.value?.wanted.orEmpty(),
	)

	private companion object {

		const val KEY_HAS_START = "has_start"
	}
}
