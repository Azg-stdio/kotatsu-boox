package org.koitharu.kotatsu.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.finder.domain.FinderLength
import org.koitharu.kotatsu.finder.domain.FinderPlanner
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderSort
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.finder.domain.FinderType
import org.koitharu.kotatsu.finder.domain.RomanceLevel
import org.koitharu.kotatsu.finder.domain.TagWeight

class FinderPlannerTest {

	@Test
	fun `nothing is left out that was not asked to be`() {
		val params = plan(FinderQuery()).params
		assertEquals(emptyList<String>(), params.names().filter { it.endsWith("_not") })
		assertEquals(emptyList<String>(), params.values("status"))
		assertEquals(listOf("manga", "manhwa", "manhua", "oel"), params.values("type"))
		assertEquals(listOf("safe", "suggestive"), params.values("content_rating"))
		assertEquals(listOf("popularity_asc"), params.values("sort_by"))
	}

	@Test
	fun `genres are asked for together and one tag list is enough for single tags`() {
		val params = plan(
			FinderQuery(wanted = setOf(FinderTheme.ROMANCE, FinderTheme.ISEKAI, FinderTheme.VAMPIRES)),
		).params
		assertEquals(listOf("romance"), params.values("genre"))
		assertEquals(listOf("94", "252"), params.values("tag"))
		assertEquals(listOf("and"), params.values("tag_mode"))
	}

	@Test
	fun `the list that narrows it down the most is sent and the others are checked here`() {
		val plan = plan(
			FinderQuery(
				wanted = setOf(FinderTheme.ISEKAI, FinderTheme.ADVENTURE),
				isAnyEnough = true,
				romance = RomanceLevel.PAYS_OFF,
				isAdultCast = true,
			),
		)
		assertEquals(listOf("romance"), plan.params.values("genre"))
		assertEquals(FinderPlanner.PAYS_OFF_TAGS.map { it.toString() }, plan.params.values("tag"))
		assertEquals(listOf("or"), plan.params.values("tag_mode"))

		val couple = tag(908, "Narrative Tropes > Romantic Dynamics > Established Couple")
		val adults = tag(158, "Character Types > Cast > Primarily Adult Cast")
		val isekai = tag(635, "Settings > Fantasy > Isekai > Transported to Another World")
		assertTrue(plan.accepts(title(genres = setOf("romance"), couple, adults, isekai)))
		assertTrue(plan.accepts(title(genres = setOf("romance", "adventure"), couple, adults)))
		assertFalse("no adults", plan.accepts(title(genres = setOf("romance"), couple, isekai)))
		assertFalse("neither", plan.accepts(title(genres = setOf("romance"), couple, adults)))
		assertFalse("no romance", plan.accepts(title(genres = setOf("adventure"), couple, adults)))
	}

	@Test
	fun `a couple in passing is not a romance that pays off`() {
		val plan = plan(FinderQuery(romance = RomanceLevel.PAYS_OFF))
		val path = "Narrative Tropes > Romantic Dynamics > Married Couple"
		assertFalse(plan.accepts(title(setOf("romance"), tag(580, path, TagWeight.INCIDENTAL))))
		assertTrue(plan.accepts(title(setOf("romance"), tag(580, path, TagWeight.UNWEIGHTED))))
	}

	@Test
	fun `a harem that ends well is still a harem`() {
		val plan = plan(FinderQuery(romance = RomanceLevel.PAYS_OFF))
		val end = tag(896, "Narrative Tropes > Love Tropes > Rivals Become Lovers")
		val growth = tag(2990, "Narrative Tropes > Romantic Dynamics > Couple Growth", TagWeight.INCIDENTAL)
		val harem = tag(20, "Relationship > Harem")
		assertTrue(plan.accepts(title(setOf("romance"), end)))
		assertFalse(plan.accepts(title(setOf("romance"), end, harem)))
		assertTrue("they do get together", plan.accepts(title(setOf("romance"), end, harem, growth)))
	}

	@Test
	fun `teasing is left out only when asked for`() {
		assertEquals(emptyList<String>(), plan(FinderQuery(wanted = setOf(FinderTheme.ROMANCE))).params.values("tag_not"))
		val params = plan(FinderQuery(romance = RomanceLevel.NO_TEASING)).params
		assertEquals(listOf("453", "3266", "1829"), params.values("tag_not"))
		assertEquals("harems are for the reader to leave out", emptyList<String>(), params.values("genre_not"))
		assertEquals(emptyList<String>(), params.values("tag"))
	}

	@Test
	fun `what is not wanted is left out by genre or else by tag`() {
		val query = FinderQuery(unwanted = setOf(FinderTheme.SHOUJO, FinderTheme.BOYS_LOVE, FinderTheme.VAMPIRES))
		val plan = plan(query)
		assertEquals(listOf("252"), plan.params.values("tag_not"))
		assertEquals(setOf("shoujo", "boys_love", "yaoi", "shounen_ai"), plan.params.values("genre_not").toSet())
		assertFalse(plan.accepts(title(emptySet(), tag(180, "Themes > Boys Love"))))
		assertTrue(
			"a side couple does not make it one",
			plan.accepts(title(emptySet(), tag(180, "Themes > Boys Love", TagWeight.INCIDENTAL))),
		)
	}

	@Test
	fun `readers are asked for apart from the genres`() {
		val query = FinderQuery(
			wanted = setOf(FinderTheme.ISEKAI, FinderTheme.HORROR, FinderTheme.SEINEN),
			isAnyEnough = true,
		)
		val plan = plan(query)
		assertEquals(listOf("seinen"), plan.params.values("genre"))
		assertEquals(listOf("94", "44"), plan.params.values("tag"))
		assertFalse(plan.accepts(title(setOf("horror"))))
		assertTrue(plan.accepts(title(setOf("horror", "seinen"))))
	}

	@Test
	fun `explicit titles need both the search and the content filter to let them in`() {
		val query = FinderQuery(isExplicitIncluded = true)
		assertTrue("erotica" in FinderPlanner.plan(query, isAdultAllowed = true).params.values("content_rating"))
		assertFalse("erotica" in FinderPlanner.plan(query, isAdultAllowed = false).params.values("content_rating"))
	}

	@Test
	fun `the rest goes as it is`() {
		val params = plan(
			FinderQuery(
				text = " horimiya ",
				statuses = setOf(FinderStatus.RELEASING, FinderStatus.COMPLETED),
				types = setOf(FinderType.MANHWA),
				length = FinderLength.MEDIUM,
				minRating = 70,
				minYear = 2015,
			),
		).params
		assertEquals("q" to "horimiya", params.first())
		assertEquals(listOf("completed", "releasing"), params.values("status"))
		assertEquals(listOf("manhwa"), params.values("type"))
		assertEquals(listOf("30"), params.values("chapters_lower"))
		assertEquals(listOf("100"), params.values("chapters_upper"))
		assertEquals(listOf("70"), params.values("rating_lower"))
		assertEquals(listOf("2015"), params.values("published_start_date_lower"))
		assertEquals(listOf("relevance_desc"), params.values("sort_by"))
	}

	@Test
	fun `every page of a surprise is of the same one`() {
		val plan = FinderPlanner.plan(FinderQuery(sort = FinderSort.SURPRISE), isAdultAllowed = false, seed = 0.25f)
		assertEquals(listOf("0.25"), plan.params.values("random_seed"))
	}

	@Test
	fun `a profile leaves things out except for what is asked for`() {
		val profile = FinderProfile(avoided = setOf(FinderTheme.HORROR, FinderTheme.HAREM))
		assertEquals(profile.avoided, FinderQuery().with(profile).unwanted)
		assertEquals(
			setOf(FinderTheme.HAREM),
			FinderQuery(wanted = setOf(FinderTheme.HORROR)).with(profile).unwanted,
		)
	}

	@Test
	fun `a chip goes round`() {
		val wanted = FinderQuery().toggle(FinderTheme.MAGIC)
		assertEquals(setOf(FinderTheme.MAGIC), wanted.wanted)
		val unwanted = wanted.toggle(FinderTheme.MAGIC)
		assertEquals(emptySet<FinderTheme>(), unwanted.wanted)
		assertEquals(setOf(FinderTheme.MAGIC), unwanted.unwanted)
		assertEquals(FinderQuery(), unwanted.toggle(FinderTheme.MAGIC))
	}

	private fun plan(query: FinderQuery) = FinderPlanner.plan(query, isAdultAllowed = true)

	private fun List<Pair<String, String>>.names() = map { it.first }

	private fun List<Pair<String, String>>.values(name: String) = filter { it.first == name }.map { it.second }
}

internal fun tag(id: Int, path: String, weight: TagWeight = TagWeight.DEFINING) = FinderTitle.Tag(id, path, weight)

internal fun title(genres: Set<String>, vararg tags: FinderTitle.Tag) = title(genres = genres, tags = tags.toList())

internal fun title(
	id: Long = 1L,
	name: String = "Title",
	names: List<FinderTitle.Name> = listOf(FinderTitle.Name(name, "en", isOfficial = true)),
	genres: Set<String> = emptySet(),
	tags: List<FinderTitle.Tag> = emptyList(),
	rating: Float = 70f,
	chapters: Int = 0,
	authors: List<String> = emptyList(),
) = FinderTitle(
	id = id,
	title = name,
	names = names,
	coverUrl = null,
	description = null,
	authors = authors,
	year = 2020,
	type = FinderType.MANGA,
	status = FinderStatus.COMPLETED,
	rating = rating,
	chapters = chapters,
	isExplicit = false,
	genres = genres,
	tags = tags,
)
