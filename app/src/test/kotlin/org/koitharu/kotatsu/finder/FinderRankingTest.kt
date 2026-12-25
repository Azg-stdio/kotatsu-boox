package org.koitharu.kotatsu.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderRanking
import org.koitharu.kotatsu.finder.domain.FinderSort
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.RomanceLevel
import org.koitharu.kotatsu.finder.domain.TagWeight

class FinderRankingTest {

	private val couple = tag(2990, "Narrative Tropes > Romantic Dynamics > Couple Growth", TagWeight.CORE)
	private val band = tag(27, "Themes > Music", TagWeight.CORE)
	private val drums = tag(5001, "Themes > Music > Drums", TagWeight.CORE)
	private val school = tag(42, "Themes > Slice of Life > School Life", TagWeight.CORE)

	@Test
	fun `a love story goes before a story with love in it`() {
		val music = title(id = 1, tags = listOf(band, drums, school, couple.copy(weight = TagWeight.INCIDENTAL)))
		val love = title(id = 2, tags = listOf(school, couple))
		val query = FinderQuery(romance = RomanceLevel.PAYS_OFF)
		assertEquals(listOf(love, music), FinderRanking.sort(listOf(music, love), query))
		assertTrue(FinderRanking.romanceShare(love) > FinderRanking.romanceShare(music))
	}

	@Test
	fun `what is asked for should be what it is about`() {
		val path = "Settings > Fantasy > Isekai"
		val barely = title(id = 1, tags = listOf(tag(94, path, TagWeight.INCIDENTAL)))
		val really = title(id = 2, tags = listOf(tag(94, path, TagWeight.CORE)))
		val query = FinderQuery(wanted = setOf(FinderTheme.ISEKAI))
		assertEquals(listOf(really, barely), FinderRanking.sort(listOf(barely, really), query))
	}

	@Test
	fun `what the reader loves comes up among equals`() {
		val plain = title(id = 1, genres = setOf("adventure"))
		val loved = title(id = 2, genres = setOf("adventure", "yuri"))
		val query = FinderQuery(wanted = setOf(FinderTheme.ADVENTURE))
		assertEquals(listOf(plain, loved), FinderRanking.sort(listOf(plain, loved), query))
		assertEquals(
			listOf(loved, plain),
			FinderRanking.sort(listOf(plain, loved), query, FinderProfile(loved = setOf(FinderTheme.GIRLS_LOVE))),
		)
	}

	@Test
	fun `any other order is the one of the catalogue`() {
		val titles = List(5) { title(id = it.toLong(), rating = 50f + it * 10f) }
		assertEquals(titles, FinderRanking.sort(titles, FinderQuery(sort = FinderSort.NEWEST)))
		assertEquals(titles, FinderRanking.sort(titles, FinderQuery(text = "title")))
	}
}
