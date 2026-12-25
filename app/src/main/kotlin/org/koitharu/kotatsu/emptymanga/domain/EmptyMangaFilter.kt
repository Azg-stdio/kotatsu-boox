package org.koitharu.kotatsu.emptymanga.domain

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.koitharu.kotatsu.core.model.LocalMangaSource
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.emptymanga.data.ChapterCheckEntity
import org.koitharu.kotatsu.emptymanga.data.ChapterChecksDatabase
import org.koitharu.kotatsu.emptymanga.domain.ChapterProbe.Companion.isMangaDex
import org.koitharu.kotatsu.parsers.exception.TooManyRequestExceptions
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.core.util.ext.findCloudFlareException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Leaves out manga there is nothing to read in.
 *
 * A list from a source does not say how many chapters there are, so each title has to be asked about once. The answers are
 * kept, so the second time around a list comes up as fast as it ever did. A title that could not be asked about - no
 * connection, a source that has had enough - is shown: hiding needs to be sure, showing does not.
 */
@Singleton
class EmptyMangaFilter @Inject constructor(
	private val settings: AppSettings,
	private val probe: ChapterProbe,
	private val database: Provider<ChapterChecksDatabase>,
) {

	private val semaphore = Semaphore(MAX_PARALLELISM)
	private val sourceSemaphores = ConcurrentHashMap<String, Semaphore>()

	/** Until when not to ask a source that has refused to answer. */
	private val pausedUntil = ConcurrentHashMap<String, Long>()

	fun isEnabledFor(source: MangaSource): Boolean = settings.isEmptyMangaHidden && source.isCheckable()

	suspend fun filter(list: List<Manga>): List<Manga> {
		if (list.isEmpty() || !settings.isEmptyMangaHidden) {
			return list
		}
		val languages = settings.contentLanguages
		val known = runCatchingCancellable {
			val dao = database.get().getChapterChecksDao()
			list.chunked(MAX_QUERY_SIZE).flatMap { chunk -> dao.find(chunk.map { it.id }) }.associateBy { it.mangaId }
		}.onFailure {
			it.printStackTraceDebug()
		}.getOrDefault(emptyMap())
		return coroutineScope {
			list.map { manga ->
				async { !isEmpty(manga, languages, known[manga.id]) }
			}.awaitAll()
		}.let { shown -> list.filterIndexed { i, _ -> shown[i] } }
	}

	/**
	 * The first [limit] titles of [list] that have chapters. Nothing past that is asked about, or returned.
	 */
	suspend fun filterFirst(list: List<Manga>, limit: Int): List<Manga> {
		if (!settings.isEmptyMangaHidden) {
			return list
		}
		val result = ArrayList<Manga>(limit)
		var offset = 0
		while (result.size < limit && offset < list.size) {
			val end = minOf(list.size, offset + limit - result.size)
			result += filter(list.subList(offset, end))
			offset = end
		}
		return result
	}

	private suspend fun isEmpty(manga: Manga, languages: List<String>, known: ChapterCheckEntity?): Boolean {
		val source = manga.source.unwrap()
		if (!source.isCheckable()) {
			return false
		}
		// Elsewhere a title is in the one language of its source, or there is no telling
		val languagesKey = if (source.isMangaDex()) languages.sorted().joinToString(",") else ""
		if (known != null && known.isValid(languagesKey, System.currentTimeMillis())) {
			return !known.hasChapters
		}
		val hasChapters = ask(manga, source, languages) ?: return false
		runCatchingCancellable {
			database.get().getChapterChecksDao().upsert(
				ChapterCheckEntity(
					mangaId = manga.id,
					hasChapters = hasChapters,
					languages = languagesKey,
					checkedAt = System.currentTimeMillis(),
				),
			)
		}.onFailure { it.printStackTraceDebug() }
		return !hasChapters
	}

	private suspend fun ask(manga: Manga, source: MangaSource, languages: List<String>): Boolean? {
		if (isPaused(source)) {
			return null
		}
		return sourceSemaphores.getOrPut(source.name) { Semaphore(MAX_SOURCE_PARALLELISM) }.withPermit {
			semaphore.withPermit {
				if (isPaused(source)) {
					return null
				}
				runCatchingCancellable {
					withTimeoutOrNull(TIMEOUT) { probe.hasChapters(manga, languages) }
				}.onFailure { e ->
					e.printStackTraceDebug()
					if (e is TooManyRequestExceptions || e.findCloudFlareException() != null) {
						pausedUntil[source.name] = System.currentTimeMillis() + PAUSE
					}
				}.getOrNull()
			}
		}
	}

	private fun isPaused(source: MangaSource) = (pausedUntil[source.name] ?: 0L) > System.currentTimeMillis()

	private fun MangaSource.isCheckable() = this != LocalMangaSource && this != UnknownMangaSource

	companion object {

		private const val MAX_PARALLELISM = 6
		private const val MAX_SOURCE_PARALLELISM = 3
		private const val MAX_QUERY_SIZE = 500
		private val TIMEOUT = TimeUnit.SECONDS.toMillis(20)
		private val PAUSE = TimeUnit.MINUTES.toMillis(1)

		/** Chapters may come any day where there are none, but hardly ever go away where there are. */
		private val TTL_EMPTY = TimeUnit.DAYS.toMillis(3)
		private val TTL_NOT_EMPTY = TimeUnit.DAYS.toMillis(60)

		internal fun ChapterCheckEntity.isValid(languages: String, now: Long): Boolean {
			val ttl = if (hasChapters) TTL_NOT_EMPTY else TTL_EMPTY
			return this.languages == languages && now - checkedAt in 0..ttl
		}
	}
}
