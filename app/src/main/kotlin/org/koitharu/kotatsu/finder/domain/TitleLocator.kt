package org.koitharu.kotatsu.finder.domain

import android.os.SystemClock
import coil3.request.CachePolicy
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.model.isTextSource
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.core.parser.CachingMangaRepository
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.ContentFilter
import org.koitharu.kotatsu.core.prefs.ContentFilter.Companion.baseLanguage
import org.koitharu.kotatsu.core.util.ext.findCloudFlareException
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.emptymanga.domain.ChapterProbe
import org.koitharu.kotatsu.emptymanga.domain.ChapterProbe.Companion.isMangaDex
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.finder.data.FinderDatabase
import org.koitharu.kotatsu.finder.data.FinderMatchEntity
import org.koitharu.kotatsu.parsers.exception.TooManyRequestExceptions
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.model.RATING_UNKNOWN
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.search.domain.SearchKind
import org.koitharu.kotatsu.search.domain.SearchV2Helper
import org.koitharu.kotatsu.sourcescore.domain.SourceRanker
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Finds the source to read a title of the catalogue in.
 *
 * Looks in the sources of the first language, then in those that have several and then in the rest, and stops as soon as
 * one has most of the chapters. That takes a handful of requests for every title, so the answers are kept.
 */
@Singleton
class TitleLocator @Inject constructor(
	private val settings: AppSettings,
	private val sourcesRepository: MangaSourcesRepository,
	private val sourceRanker: SourceRanker,
	private val searchHelperFactory: SearchV2Helper.Factory,
	private val mangaRepositoryFactory: MangaRepository.Factory,
	private val chapterProbe: ChapterProbe,
	private val database: Provider<FinderDatabase>,
) {

	private val semaphore = Semaphore(MAX_PARALLELISM)
	private val sourceSemaphores = ConcurrentHashMap<String, Semaphore>()

	/** Until when not to ask a source that does not answer. */
	private val pausedUntil = ConcurrentHashMap<String, Long>()

	private val sourcesMutex = Mutex()
	private var sources: SourcesToAsk? = null

	private val knownLanguages by lazy {
		sourcesRepository.allMangaSources.mapTo(LinkedHashSet()) { it.locale.baseLanguage() }.filter { it.isNotEmpty() }
	}

	private val isCleanedUp = AtomicBoolean(false)

	/** What was found before, for the titles that were looked for. A null means that no source had it. */
	suspend fun getKnown(titles: List<FinderTitle>): Map<Long, FinderMatch?> = runCatchingCancellable {
		val now = System.currentTimeMillis()
		val filter = settings.contentFilter
		val sources = getSources(filter)
		database.get().getMatchesDao().find(titles.map { it.id }, languagesKey(filter))
			.filter { it.isValid(sources, now) }
			.associate { it.titleId to it.toMatch() }
	}.onFailure {
		it.printStackTraceDebug()
	}.getOrDefault(emptyMap())

	/** Whether there is anywhere to look at all. */
	suspend fun hasSources(): Boolean = getSources(settings.contentFilter).names.isNotEmpty()

	/** @return null if none of the sources of the reader has it, or none of them answered */
	suspend fun locate(title: FinderTitle): FinderMatch? {
		val filter = settings.contentFilter
		val known = getKnown(listOf(title))
		if (title.id in known) {
			return known[title.id]
		}
		val sources = getSources(filter)
		val tiers = sources.forTitle(title)
		val matches = ArrayList<FinderMatch>()
		// One that is paused has its place taken by the next, but may well be the one that has it
		var isCertain = tiers.isNotEmpty() && sources.forTitle(title, isPausedSkipped = false) == tiers
		val deadline = SystemClock.elapsedRealtime() + MAX_TIME
		for (pair in tiers.flatMap { it.chunked(SOURCES_AT_ONCE) }) {
			if (SystemClock.elapsedRealtime() > deadline) {
				isCertain = false
				break
			}
			val answers = coroutineScope {
				pair.map { source -> async { runCatchingCancellable { find(title, source, filter) } } }.awaitAll()
			}
			for (answer in answers) {
				answer.onSuccess { if (it != null) matches.add(it) }.onFailure { isCertain = false }
			}
			val isEnough = matches.any {
				FinderMatching.isEnough(it.chapters, title.chapters) && (it.language != null || filter.languages.isEmpty())
			}
			if (isEnough) {
				isCertain = true
				break
			}
		}
		val result = FinderMatching.best(matches, title.chapters, isLanguageAsked = filter.languages.isNotEmpty())
		if (isCertain) {
			store(title, filter, sources, result)
		}
		return result
	}

	private suspend fun find(title: FinderTitle, source: MangaSource, filter: ContentFilter): FinderMatch? {
		val language = (source as? ParserMangaSource)?.locale?.baseLanguage()
		for (query in FinderMatching.queries(title, language)) {
			val candidates = request(source) {
				searchHelperFactory.create(source)(query, SearchKind.SIMPLE)?.manga
			}.orEmpty()
			val manga = FinderMatching.findSame(title, candidates) ?: continue
			return if (source.isMangaDex()) {
				countMangaDex(title, manga, filter)
			} else {
				count(title, manga, language, filter)
			}
		}
		return null
	}

	private suspend fun countMangaDex(title: FinderTitle, manga: Manga, filter: ContentFilter): FinderMatch? {
		val matches = ArrayList<FinderMatch>()
		for (language in filter.languages.ifEmpty { listOf("en") }) {
			val count = request(manga.source) { chapterProbe.countMangaDexChapters(manga, language) }
			matches += FinderMatch(manga, count, language)
			if (FinderMatching.isEnough(count, title.chapters)) {
				break
			}
		}
		return FinderMatching.best(matches, title.chapters, isLanguageAsked = filter.languages.isNotEmpty())
	}

	private suspend fun count(
		title: FinderTitle,
		manga: Manga,
		language: String?,
		filter: ContentFilter,
	): FinderMatch? {
		val repository = mangaRepositoryFactory.create(manga.source)
		val details = request(manga.source) {
			if (repository is CachingMangaRepository) {
				// Only a few are kept in the memory, and these would push out the manga that is open
				repository.peekDetails(manga) ?: repository.getDetails(manga, CachePolicy.DISABLED)
			} else {
				repository.getDetails(manga)
			}
		}
		if (FinderMatching.isBySomebodyElse(title, details)) {
			return null
		}
		val (count, branchLanguage) = FinderMatching.countChapters(
			chapters = details.chapters ?: return null,
			sourceLanguage = language,
			languages = filter.languages,
			knownLanguages = knownLanguages,
		)
		return if (count > 0) FinderMatch(manga, count, branchLanguage) else null
	}

	private suspend fun <T> request(source: MangaSource, block: suspend () -> T): T {
		checkNotPaused(source)
		return sourceSemaphores.getOrPut(source.name) { Semaphore(MAX_SOURCE_PARALLELISM) }.withPermit {
			semaphore.withPermit {
				checkNotPaused(source)
				var isAnswered = false
				val result = runCatchingCancellable {
					withTimeoutOrNull(TIMEOUT) { block().also { isAnswered = true } }
				}.onFailure { e ->
					e.printStackTraceDebug()
					val isRefusal = e is TooManyRequestExceptions || e.findCloudFlareException() != null
					pause(source, if (isRefusal) LONG_PAUSE else PAUSE)
				}.getOrThrow()
				if (!isAnswered) {
					pause(source, LONG_PAUSE)
					throw IOException("${source.name} takes too long to answer")
				}
				@Suppress("UNCHECKED_CAST")
				result as T
			}
		}
	}

	private fun pause(source: MangaSource, time: Long) {
		pausedUntil[source.name] = SystemClock.elapsedRealtime() + time
	}

	private fun isPaused(source: MangaSource) = (pausedUntil[source.name] ?: 0L) > SystemClock.elapsedRealtime()

	private fun checkNotPaused(source: MangaSource) {
		if (isPaused(source)) {
			throw IOException("${source.name} is not being asked for now")
		}
	}

	private suspend fun getSources(filter: ContentFilter): SourcesToAsk = sourcesMutex.withLock {
		val now = SystemClock.elapsedRealtime()
		sources?.takeIf { it.filter == filter && now - it.time < SOURCES_MAX_AGE }?.let { return it }
		val enabled = sourcesRepository.getEnabledSources()
			.map { it.unwrap() }
			.filter { it is ParserMangaSource && !it.isBroken && !it.isTextSource() }
			.distinct()
		val ordered = runCatchingCancellable { order(enabled) }
			.onFailure { it.printStackTraceDebug() }
			.getOrDefault(enabled)
		SourcesToAsk(
			filter = filter,
			names = enabled.mapTo(HashSet()) { it.name },
			tiers = ordered.groupBy { filter.languageRank(it) }.toSortedMap().values.map { tier ->
				// It answers fast, and tells apart what can be read there from what cannot
				tier.sortedByDescending { it.isMangaDex() }
			},
			time = now,
		).also { sources = it }
	}

	/**
	 * The most promising first. Not the order the ranker has for a search, which starts with some at random to give them a
	 * chance: here only a few are asked, so it would be nothing but those.
	 */
	private suspend fun order(sources: List<MangaSource>): List<MangaSource> {
		val found = database.get().getMatchesDao().countBySource().associate { it.source to it.titles }
		val snapshot = sourceRanker.snapshot()
		return sources.map { snapshot.rank(it) }
			.filterNot { it.isCircuitOpen }
			.sortedByDescending { ranked ->
				val titles = found[ranked.source.name] ?: 0
				ranked.composite + titles / (titles + FOUND_PIVOT) + if (ranked.isHot) HOT_BONUS else 0.0
			}.map { it.source }
	}

	private suspend fun store(title: FinderTitle, filter: ContentFilter, sources: SourcesToAsk, match: FinderMatch?) {
		runCatchingCancellable {
			val dao = database.get().getMatchesDao()
			if (isCleanedUp.compareAndSet(false, true)) {
				dao.deleteOlderThan(System.currentTimeMillis() - FOUND_MAX_AGE)
			}
			dao.upsert(
				FinderMatchEntity(
					titleId = title.id,
					languages = languagesKey(filter),
					source = match?.manga?.source?.name,
					mangaId = match?.manga?.id ?: 0L,
					title = match?.manga?.title.orEmpty(),
					url = match?.manga?.url.orEmpty(),
					publicUrl = match?.manga?.publicUrl.orEmpty(),
					coverUrl = match?.manga?.coverUrl,
					language = match?.language,
					chapters = match?.chapters ?: 0,
					sources = sources.names.hashCode(),
					checkedAt = System.currentTimeMillis(),
				),
			)
		}.onFailure { it.printStackTraceDebug() }
	}

	private fun languagesKey(filter: ContentFilter) = filter.languages.joinToString(",")

	private fun FinderMatchEntity.isValid(available: SourcesToAsk, now: Long): Boolean = if (source == null) {
		now - checkedAt < MISSING_MAX_AGE && sources == available.names.hashCode()
	} else {
		now - checkedAt < FOUND_MAX_AGE && source in available.names
	}

	private fun FinderMatchEntity.toMatch(): FinderMatch? = source?.let {
		FinderMatch(
			manga = Manga(
				id = mangaId,
				title = title,
				altTitles = emptySet(),
				url = url,
				publicUrl = publicUrl,
				rating = RATING_UNKNOWN,
				contentRating = null,
				coverUrl = coverUrl,
				tags = emptySet(),
				state = null,
				authors = emptySet(),
				source = MangaSource(it),
			),
			chapters = chapters,
			language = language,
		)
	}

	/**
	 * @property names of all that are turned on, whether they answer at the moment or not
	 * @property tiers the sources of a language each, the first language first
	 */
	private inner class SourcesToAsk(
		val filter: ContentFilter,
		val names: Set<String>,
		val tiers: List<List<MangaSource>>,
		val time: Long,
	) {

		fun forTitle(title: FinderTitle, isPausedSkipped: Boolean = true): List<List<MangaSource>> = tiers.map { tier ->
			tier.filter { (title.isExplicit || !it.isNsfw()) && !(isPausedSkipped && isPaused(it)) }
				.take(MAX_SOURCES_PER_LANGUAGE)
		}.filter { it.isNotEmpty() }
	}

	private companion object {

		const val MAX_PARALLELISM = 8
		const val MAX_SOURCE_PARALLELISM = 2
		const val SOURCES_AT_ONCE = 2
		const val MAX_SOURCES_PER_LANGUAGE = 4
		val TIMEOUT = TimeUnit.SECONDS.toMillis(8)
		val MAX_TIME = TimeUnit.SECONDS.toMillis(45)
		val PAUSE = TimeUnit.MINUTES.toMillis(1)
		val LONG_PAUSE = TimeUnit.MINUTES.toMillis(5)

		/** With this many titles found in it, a source is halfway to being as good as it can get. */
		const val FOUND_PIVOT = 5.0
		const val HOT_BONUS = 0.25

		/** Short, for the ones that were just turned on to be asked. */
		val SOURCES_MAX_AGE = TimeUnit.SECONDS.toMillis(30)

		/** Chapters are added all the time, but a title seldom moves. */
		val FOUND_MAX_AGE = TimeUnit.DAYS.toMillis(14)
		val MISSING_MAX_AGE = TimeUnit.DAYS.toMillis(3)
	}
}
