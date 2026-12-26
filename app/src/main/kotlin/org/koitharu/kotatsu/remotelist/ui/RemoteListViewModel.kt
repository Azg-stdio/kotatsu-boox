package org.koitharu.kotatsu.remotelist.ui

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.exceptions.CloudFlareException
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.core.model.distinctById
import org.koitharu.kotatsu.core.parser.MangaDataRepository
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.ListMode
import org.koitharu.kotatsu.core.prefs.SourceSettings
import org.koitharu.kotatsu.core.util.ext.MutableEventFlow
import org.koitharu.kotatsu.core.util.ext.call
import org.koitharu.kotatsu.core.util.ext.findCloudFlareException
import org.koitharu.kotatsu.core.util.ext.getCauseUrl
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.emptymanga.domain.EmptyMangaFilter
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.explore.domain.ExploreRepository
import org.koitharu.kotatsu.filter.domain.TagMatchFilter
import org.koitharu.kotatsu.filter.domain.TagSplit
import org.koitharu.kotatsu.filter.domain.TagTrail
import org.koitharu.kotatsu.filter.ui.FilterCoordinator
import org.koitharu.kotatsu.list.domain.MangaListMapper
import org.koitharu.kotatsu.list.ui.MangaListViewModel
import org.koitharu.kotatsu.list.ui.model.ButtonFooter
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.list.ui.model.ListModel
import org.koitharu.kotatsu.list.ui.model.LoadingFooter
import org.koitharu.kotatsu.list.ui.model.LoadingState
import org.koitharu.kotatsu.list.ui.model.toErrorFooter
import org.koitharu.kotatsu.list.ui.model.toErrorState
import org.koitharu.kotatsu.local.data.LocalStorageChanges
import org.koitharu.kotatsu.local.domain.model.LocalManga
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import javax.inject.Inject

private const val FILTER_MIN_INTERVAL = 250L

/** How many titles to look for chapters in before showing those that have them. */
private const val CHECK_CHUNK_SIZE = 6

/** Every addition to the list redraws the screen, which e-ink is slow to do. */
private const val SHOW_MIN_INTERVAL = 1_000L

/** About a screenful, so that there is something to scroll. */
private const val MIN_SHOWN_AT_ONCE = 12
private const val MAX_PAGES_AT_ONCE = 5

/** Fewer when tags are checked here, which can take a request for each title: the reader can ask for more. */
private const val MAX_PAGES_AT_ONCE_MATCHING = 3

@HiltViewModel
open class RemoteListViewModel @Inject constructor(
	savedStateHandle: SavedStateHandle,
	mangaRepositoryFactory: MangaRepository.Factory,
	final override val filterCoordinator: FilterCoordinator,
	private val settings: AppSettings,
	protected val mangaListMapper: MangaListMapper,
	private val exploreRepository: ExploreRepository,
	sourcesRepository: MangaSourcesRepository,
	mangaDataRepository: MangaDataRepository,
	private val emptyMangaFilter: EmptyMangaFilter,
	@ApplicationContext private val appContext: Context,
	@LocalStorageChanges localStorageChanges: SharedFlow<LocalManga?>
) : MangaListViewModel(settings, mangaDataRepository, localStorageChanges), FilterCoordinator.Owner {

	val source = MangaSource(savedStateHandle[RemoteListFragment.ARG_SOURCE])
	val isRandomLoading = MutableStateFlow(false)
	val onOpenManga = MutableEventFlow<Manga>()
    val onSourceBroken = MutableEventFlow<Unit>()
	val onCaptchaRequired = MutableEventFlow<CloudFlareProtectedException>()

	protected val repository = mangaRepositoryFactory.create(source)
	private val mangaList = MutableStateFlow<List<Manga>?>(null)
	private val tagMatchFilter = TagMatchFilter(repository)

	/**
	 * Whether loading stopped after a few pages with next to nothing in them, when tags are checked here. The source may
	 * still have more, which the reader can ask for.
	 */
	@Volatile
	private var canKeepLooking = false

	/** All that the source has listed so far, with what is left out of [mangaList]: the source counts its pages by this. */
	@Volatile
	private var sourceList: List<Manga> = emptyList()

	/** Whether the end of the list has been on the screen since anything was added to it. */
	@Volatile
	private var isEndReached = false
	private val hasNextPage = MutableStateFlow(false)
	private val listError = MutableStateFlow<Throwable?>(null)
	private val isResolvingCaptcha = MutableStateFlow(false)
	private var loadingJob: Job? = null
	private var randomJob: Job? = null
	private var initialOpenMayStartVerification = true

	override val content = combine(
		mangaList.map { it?.skipNsfwIfNeeded() },
		observeListModeWithTriggers(),
		listError,
		hasNextPage,
		isResolvingCaptcha,
	) { list, mode, error, hasNext, resolvingCaptcha ->
		buildList(list?.size?.plus(2) ?: 2) {
			when {
				// While the silent CAPTCHA solve is in progress, suppress the error state and keep showing
				// the loading spinner with the "Solving captcha automatically…" text instead.
				resolvingCaptcha && list.isNullOrEmpty() ->
					add(LoadingState(R.string.captcha_solving))

				list.isNullOrEmpty() && error != null -> add(
					error.toErrorState(
						canRetry = true,
						secondaryAction = if (error.getCauseUrl().isNullOrEmpty()) 0 else R.string.open_in_browser,
					),
				)

				list == null -> add(LoadingState())
				list.isEmpty() -> add(createEmptyState(canResetFilter = filterCoordinator.isFilterApplied))
				else -> {
					mapMangaList(this, list, mode)
					when {
						error != null -> add(error.toErrorFooter())
						hasNext -> add(LoadingFooter())
						else -> getFooter()?.let(::add)
					}
				}
			}
			onBuildList(this)
		}
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Lazily, listOf(LoadingState()))

	init {
		combine(filterCoordinator.observe(), settings.observeContentFilter()) { filterState, _ -> filterState }
			.debounce(FILTER_MIN_INTERVAL)
			.onEach { filterState ->
				TagTrail.remember(source, filterState.listFilter, filterState.sortOrder)
				loadingJob?.cancelAndJoin()
				mangaList.value = null
				sourceList = emptyList()
				loadList(filterState, false)
			}.catch { error ->
				listError.value = error
			}.launchIn(viewModelScope)

		launchJob(Dispatchers.Default) {
			sourcesRepository.trackUsage(source)
		}

        if (source is ParserMangaSource && source.isBroken) {
            // Just notify one. Will show reason in future
            onSourceBroken.call(Unit)
        }
	}

	override fun onRefresh() {
		loadList(filterCoordinator.snapshot(), append = false)
	}

	override fun onRetry() {
		loadList(filterCoordinator.snapshot(), append = !mangaList.value.isNullOrEmpty())
	}

	fun loadNextPage() {
		isEndReached = true
		if (hasNextPage.value && listError.value == null) {
			loadList(filterCoordinator.snapshot(), append = true)
		}
	}

	/** @return false if there is nothing more to look for */
	fun keepLooking(): Boolean {
		if (!canKeepLooking || loadingJob?.isActive == true) {
			return false
		}
		canKeepLooking = false
		hasNextPage.value = true
		if (mangaList.value.isNullOrEmpty()) {
			// Loading again rather than "nothing found" while it looks
			mangaList.value = null
		}
		loadList(filterCoordinator.snapshot(), append = true)
		return true
	}

	/** So that a tag of a title opened from here is added to this list and not to another one looked at since. */
	fun onShown() {
		val snapshot = filterCoordinator.snapshot()
		TagTrail.remember(source, snapshot.listFilter, snapshot.sortOrder)
	}

	/** Flipped by the Fragment around an `exceptionResolver.resolve(...)` call so the list can show
	 *  the "Solving captcha automatically…" text instead of the error state while it runs. */
	fun setCaptchaResolving(resolving: Boolean) {
		isResolvingCaptcha.value = resolving
	}

	protected fun loadList(filterState: FilterCoordinator.Snapshot, append: Boolean): Job {
		loadingJob?.let {
			if (it.isActive) return it
		}
		val mayStartVerification = initialOpenMayStartVerification && !append
		initialOpenMayStartVerification = false
		canKeepLooking = false
		return launchLoadingJob(Dispatchers.Default) {
			try {
				listError.value = null
				val tagSplit = TagSplit.of(filterState.listFilter, repository.filterCapabilities)
				if (emptyMangaFilter.isEnabledFor(source) || tagSplit.isNeeded) {
					loadWithChapters(filterState, tagSplit, append, mayStartVerification)
				} else {
					mangaList.value = loadPage(filterState, append, mayStartVerification).let { page ->
						if (append) (mangaList.value.orEmpty() + page).distinctById() else page
					}
				}
			} catch (e: CancellationException) {
				throw e
			} catch (e: Throwable) {
				e.printStackTraceDebug()
				listError.value = e
				if (!mangaList.value.isNullOrEmpty()) {
					errorEvent.call(e)
				}
				hasNextPage.value = false
			}
		}.also { loadingJob = it }
	}

	/** @return what is new on the page */
	private suspend fun loadPage(
		filterState: FilterCoordinator.Snapshot,
		append: Boolean,
		mayStartVerification: Boolean,
	): List<Manga> {
		val list = getListResolvingCaptcha(filterState, append, mayStartVerification)
		val prevList = sourceList
		if (append) {
			sourceList = (prevList + list).distinctById()
			hasNextPage.value = sourceList.size != prevList.size
			return sourceList.subList(prevList.size, sourceList.size)
		} else {
			sourceList = list.distinctById()
			hasNextPage.value = list.size > prevList.size || hasNextPage.value
			return sourceList
		}
	}

	/**
	 * Loads as many pages as it takes to have something to show, leaving out titles with no chapters.
	 *
	 * Finding out takes a request for each title not seen before, so they come up as they are found.
	 */
	private suspend fun loadWithChapters(
		filterState: FilterCoordinator.Snapshot,
		tagSplit: TagSplit,
		append: Boolean,
		mayStartVerification: Boolean,
	) {
		var isAppend = append
		var count = 0
		var pages = 0
		var lastShownAt = SystemClock.elapsedRealtime()
		val pending = ArrayList<Manga>()
		val maxPages = if (tagSplit.isNeeded) MAX_PAGES_AT_ONCE_MATCHING else MAX_PAGES_AT_ONCE

		fun showPending() {
			if (pending.isEmpty()) {
				return
			}
			isEndReached = false
			mangaList.value = if (isAppend) (mangaList.value.orEmpty() + pending).distinctById() else pending.toList()
			isAppend = true
			count += pending.size
			pending.clear()
			lastShownAt = SystemClock.elapsedRealtime()
		}

		do {
			val page = loadPage(filterState, append = append || pages > 0, mayStartVerification && pages == 0)
			for (chunk in page.skipNsfwIfNeeded().chunked(CHECK_CHUNK_SIZE)) {
				pending += emptyMangaFilter.filter(tagMatchFilter.filter(chunk, tagSplit))
				if (SystemClock.elapsedRealtime() - lastShownAt >= SHOW_MIN_INTERVAL) {
					showPending()
				}
			}
			showPending()
			pages++
		} while (hasNextPage.value && pages < maxPages && (count < MIN_SHOWN_AT_ONCE || isEndReached))
		// Before the list is shown, which tells from this whether to offer to look further
		canKeepLooking = tagSplit.isNeeded && hasNextPage.value && count < MIN_SHOWN_AT_ONCE
		if (count == 0 && (!append || mangaList.value == null)) {
			mangaList.value = emptyList()
		}
		if (count < MIN_SHOWN_AT_ONCE) {
			// Next to nothing in all those pages: going on would mean asking the source about everything it has
			hasNextPage.value = false
		}
	}

	/**
	 * Loads a page and, on a CloudFlare captcha, hands off the resolve to the Fragment which launches
	 * `CloudFlareActivity` (hidden first, falling back to visible). The exception is rethrown so the
	 * standard error state is shown while the resolve runs; a successful resolve triggers `onRetry`.
	 */
	private suspend fun getListResolvingCaptcha(
		filterState: FilterCoordinator.Snapshot,
		append: Boolean,
		mayStartVerification: Boolean,
	): List<Manga> {
		val offset = if (append) sourceList.size else 0
		return try {
			val filter = TagSplit.of(filterState.listFilter, repository.filterCapabilities).request
			repository.getList(offset = offset, order = filterState.sortOrder, filter = filter)
		} catch (e: Exception) {
			val cfException = e.findCloudFlareException() ?: throw e
			// Only fire the auto-resolve handoff if the per-source "Disable automatic CAPTCHA solving"
			// setting is OFF. When it's on we just throw, the standard error state shows, and the user
			// goes through the normal "Solve" → visible CloudFlareActivity flow.
			//
			// Also skip the event if a resolve is already in progress for this source — otherwise rapid
			// successive loadList calls (filter coordinator emissions, retries, …) would each spawn
			// their own Fragment-observer coroutine, all of which would award the same in-flight resolve
			// but pile up toasts/UI churn on the way there.
			if (
				cfException is CloudFlareProtectedException &&
				mayStartVerification &&
				!isResolvingCaptcha.value &&
				!SourceSettings(appContext, source).isCaptchaAutoResolveDisabled
			) {
				onCaptchaRequired.call(cfException)
			}
			throw cfException
		}
	}


	protected open fun createEmptyState(canResetFilter: Boolean) = EmptyState(
		icon = R.drawable.ic_empty_common,
		textPrimary = R.string.nothing_found,
		textSecondary = when {
			canKeepLooking -> R.string.tags_nothing_yet
			sourceList.isNotEmpty() -> R.string.text_hidden_by_content_filters
			else -> 0
		},
		actionStringRes = when {
			canKeepLooking -> R.string.tags_keep_looking
			canResetFilter -> R.string.reset_filter
			else -> 0
		},
	)

	protected open suspend fun onBuildList(list: MutableList<ListModel>) = Unit

	protected open suspend fun mapMangaList(
		destination: MutableCollection<in ListModel>,
		manga: Collection<Manga>,
		mode: ListMode
	) = mangaListMapper.toListModelList(destination, manga, mode)

	protected open fun getFooter(): ButtonFooter? {
		if (canKeepLooking) {
			return ButtonFooter(R.string.tags_keep_looking)
		}
		val filter = filterCoordinator.snapshot().listFilter
		val hasQuery = !filter.query.isNullOrEmpty()
		val hasAuthor = !filter.author.isNullOrEmpty()
		val isOneTag = filter.tags.size == 1
		return if ((hasQuery xor isOneTag xor hasAuthor) && !(hasQuery && isOneTag && hasAuthor)) {
			ButtonFooter(R.string.global_search)
		} else {
			null
		}
	}

	fun openRandom() {
		if (randomJob?.isActive == true) {
			return
		}
		randomJob = launchLoadingJob(Dispatchers.Default) {
			isRandomLoading.value = true
			try {
				val filter = TagSplit.of(filterCoordinator.snapshot().listFilter, repository.filterCapabilities).request
				val manga = if (filter.isNotEmpty()) {
					exploreRepository.findRandomManga(
						source = source,
						filter = filter,
						fallbackCandidates = mangaList.value.orEmpty(),
					)
				} else {
					exploreRepository.findRandomManga(source, 16)
				}
				onOpenManga.call(manga)
			} finally {
				isRandomLoading.value = false
			}
		}
	}
}
