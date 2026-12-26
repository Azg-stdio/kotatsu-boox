package org.koitharu.kotatsu.filter.domain

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.core.util.ext.printStackTraceDebug
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import java.util.concurrent.TimeUnit

/**
 * Keeps the titles of a list that have the tags of a [TagSplit]. Many sources give no tags in their lists, or only a
 * few, and then a title's page is read to see them all. Those pages are kept by the repository, so opening the title
 * afterwards costs nothing more.
 */
class TagMatchFilter(
	private val repository: MangaRepository,
) {

	/** A source is somebody's website: a few pages at a time, as with titles that have no chapters. */
	private val semaphore = Semaphore(MAX_PARALLELISM)

	suspend fun filter(list: List<Manga>, split: TagSplit): List<Manga> {
		if (!split.isNeeded || list.isEmpty()) {
			return list
		}
		return coroutineScope {
			list.map { manga -> async { isWanted(manga, split) } }.awaitAll()
		}.let { wanted -> list.filterIndexed { i, _ -> wanted[i] } }
	}

	private suspend fun isWanted(manga: Manga, split: TagSplit): Boolean {
		split.decide(manga.tags, isComplete = false)?.let { return it }
		val details = semaphore.withPermit {
			runCatchingCancellable {
				withTimeoutOrNull(TIMEOUT) { repository.getDetails(manga) }
			}.onFailure {
				it.printStackTraceDebug()
			}.getOrNull()
		}
		// With no way to tell, a title is shown if only tags to leave out were asked for, and not if it must have some
		return if (details == null) {
			split.required.isEmpty()
		} else {
			split.decide(details.tags, isComplete = true) ?: false
		}
	}

	private companion object {

		const val MAX_PARALLELISM = 3
		val TIMEOUT = TimeUnit.SECONDS.toMillis(20)
	}
}
