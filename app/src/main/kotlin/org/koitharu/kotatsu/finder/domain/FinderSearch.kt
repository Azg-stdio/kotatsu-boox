package org.koitharu.kotatsu.finder.domain

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.finder.data.CataloguePage
import org.koitharu.kotatsu.finder.data.FinderStorage
import org.koitharu.kotatsu.finder.data.MangaBakaCatalogue
import javax.inject.Inject
import kotlin.random.Random

/** @property match null if it is not known to be in any source */
data class FinderResult(val title: FinderTitle, val match: FinderMatch?)

/** One search, as far as it has got. Goes on for a few titles at a time, as each of them has to be looked for in the sources. */
class FinderSearch internal constructor(
	private val query: FinderQuery,
	private val profile: FinderProfile,
	private val plan: FinderPlanner.Plan,
	private val getPage: suspend (Int) -> CataloguePage,
	private val locate: suspend (FinderTitle) -> FinderMatch?,
	private val getKnown: suspend (List<FinderTitle>) -> Map<Long, FinderMatch?>,
) {

	private val queue = ArrayDeque<FinderTitle>()
	private val seen = HashSet<Long>()
	private var nextPage = 1
	private var hasNextPage = true

	/** How many titles fit, but could not be found in any source and were left out. */
	var missing = 0
		private set

	val isFinished: Boolean
		get() = queue.isEmpty() && !hasNextPage

	/**
	 * Looks for the next titles, about a screen of them. There can be none even though there are more to go.
	 *
	 * @param onFound called with those that are known by then, in their order
	 */
	suspend fun findMore(onFound: (List<FinderResult>) -> Unit) = if (query.isReadableOnly) {
		findReadable(onFound)
	} else {
		var pagesLeft = MAX_PAGES_AT_ONCE
		while (queue.size < LOOKAHEAD && hasNextPage && pagesLeft-- > 0) {
			loadPage()
		}
		val batch = queue.take(LOOKAHEAD)
		val known = getKnown(batch)
		repeat(batch.size) { queue.removeFirst() }
		onFound(batch.map { FinderResult(it, known[it.id]) })
	}

	/**
	 * Looks for several titles at once, and for another one as soon as the first of them is done, so that one that takes long
	 * does not leave the rest waiting.
	 */
	private suspend fun findReadable(onFound: (List<FinderResult>) -> Unit) = coroutineScope {
		// For as many of the first in the queue. They stay there until they are done, and are still to come after a failure
		val pending = ArrayDeque<Deferred<FinderMatch?>>()
		var pagesLeft = MAX_PAGES_AT_ONCE
		var looked = 0
		var found = 0
		while (true) {
			while (found < ENOUGH && looked < MAX_LOOKED && pending.size < LOOKAHEAD) {
				if (queue.size > pending.size) {
					val title = queue[pending.size]
					pending += async { locate(title) }
					looked++
				} else if (hasNextPage && pagesLeft > 0) {
					pagesLeft--
					loadPage()
				} else {
					break
				}
			}
			(pending.firstOrNull() ?: break).await()
			val results = ArrayList<FinderResult>()
			while (pending.firstOrNull()?.isCompleted == true) {
				val match = pending.removeFirst().await()
				val title = queue.removeFirst()
				if (match != null) results.add(FinderResult(title, match)) else missing++
			}
			if (results.isNotEmpty()) {
				found += results.size
				onFound(results)
			}
		}
	}

	private suspend fun loadPage() {
		val page = getPage(nextPage)
		nextPage++
		hasNextPage = page.hasNext && page.titles.isNotEmpty()
		queue += FinderRanking.sort(
			titles = page.titles.filter { plan.accepts(it) && seen.add(it.id) },
			query = query,
			profile = profile,
		)
	}

	class Factory @Inject constructor(
		private val catalogue: MangaBakaCatalogue,
		private val locator: TitleLocator,
		private val storage: FinderStorage,
		private val settings: AppSettings,
	) {

		fun create(query: FinderQuery): FinderSearch {
			val plan = FinderPlanner.plan(
				query = query,
				isAdultAllowed = !settings.contentFilter.isAdultBlocked,
				// Short, since it goes in the address
				seed = Random.nextInt(1000) / 1000f,
			)
			return FinderSearch(
				query = query,
				profile = storage.profile,
				plan = plan,
				getPage = { page -> catalogue.search(plan.params, page) },
				locate = locator::locate,
				getKnown = locator::getKnown,
			)
		}
	}

	private companion object {

		/** A bit more than what fits on a screen. */
		const val ENOUGH = 6

		/** How many titles to look for at the same time. */
		const val LOOKAHEAD = 8

		/** With nothing much found among this many it is for the reader to say if it is worth it. */
		const val MAX_LOOKED = 32

		const val MAX_PAGES_AT_ONCE = 4
	}
}
