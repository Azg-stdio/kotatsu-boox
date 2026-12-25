package org.koitharu.kotatsu.finder

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.finder.data.CataloguePage
import org.koitharu.kotatsu.finder.domain.FinderMatch
import org.koitharu.kotatsu.finder.domain.FinderPlanner
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderResult
import org.koitharu.kotatsu.finder.domain.FinderSearch
import org.koitharu.kotatsu.finder.domain.FinderSort
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.parsers.model.Manga
import java.io.IOException

class FinderSearchTest {

	private val found = ArrayList<Long>()
	private val looked = ArrayList<Long>()

	@Test
	fun `titles are found in their order, about a screen at a time`() = runTest {
		// The first takes the longest, and the rest are there by then
		val search = search(titles = 40) { title -> delay(1000 - title.id * 10) }
		search.findMore(::add)
		assertEquals((1L..8L).toList(), found)
		assertEquals("they are not looked for at once", 990, currentTime)
		search.findMore(::add)
		assertEquals((1L..16L).toList(), found)
		assertEquals("a title is looked for twice", looked.distinct(), looked)
	}

	@Test
	fun `what is found is shown before the rest is done`() = runTest {
		val search = search(titles = 8) { title -> delay(if (title.id == 5L) 9000 else 100) }
		val times = ArrayList<Pair<Int, Long>>()
		search.findMore { times += it.size to currentTime }
		assertEquals(listOf(4 to 100L, 4 to 9000L), times)
		assertTrue(search.isFinished)
	}

	@Test
	fun `it goes on past those that are nowhere, but not forever`() = runTest {
		val search = search(titles = 100, isFound = { it.id % 50 == 0L }) {}
		search.findMore(::add)
		assertEquals(emptyList<Long>(), found)
		assertEquals(32, search.missing)
		assertFalse(search.isFinished)
		search.findMore(::add)
		assertEquals(listOf(50L), found)
	}

	@Test
	fun `nothing is lost to a failure`() = runTest {
		var isOffline = true
		val search = search(titles = 10) { title -> if (title.id == 3L && isOffline) throw IOException() else delay(title.id) }
		val error = runCatching { search.findMore(::add) }.exceptionOrNull()
		assertTrue(error is IOException)
		isOffline = false
		while (!search.isFinished) {
			search.findMore(::add)
		}
		assertEquals((1L..10L).toList(), found)
	}

	@Test
	fun `with no need to be readable nothing is looked for`() = runTest {
		val search = search(titles = 10, isReadableOnly = false) {}
		while (!search.isFinished) {
			search.findMore(::add)
		}
		assertEquals((1L..10L).toList(), found)
		assertEquals(emptyList<Long>(), looked)
	}

	private fun add(results: List<FinderResult>) {
		results.mapTo(found) { it.title.id }
	}

	private fun search(
		titles: Int,
		isReadableOnly: Boolean = true,
		isFound: (FinderTitle) -> Boolean = { true },
		onLook: suspend (FinderTitle) -> Unit,
	): FinderSearch {
		// In the order of the catalogue
		val query = FinderQuery(sort = FinderSort.POPULAR, isReadableOnly = isReadableOnly)
		val pages = (1L..titles).map { title(id = it) }.chunked(PAGE_SIZE)
		return FinderSearch(
			query = query,
			profile = FinderProfile(),
			plan = FinderPlanner.plan(query, isAdultAllowed = true),
			getPage = { page -> CataloguePage(pages[page - 1], titles, hasNext = page < pages.size) },
			locate = { title ->
				looked += title.id
				onLook(title)
				if (isFound(title)) match(title) else null
			},
			getKnown = { emptyMap() },
		)
	}

	private fun match(title: FinderTitle) = FinderMatch(
		manga = Manga(
			id = title.id,
			title = title.title,
			altTitles = emptySet(),
			url = "",
			publicUrl = "",
			rating = 0f,
			contentRating = null,
			coverUrl = null,
			tags = emptySet(),
			state = null,
			authors = emptySet(),
			source = MangaSource("MANGADEX"),
		),
		chapters = 10,
		language = "en",
	)

	private companion object {

		const val PAGE_SIZE = 20
	}
}
