package org.koitharu.kotatsu.finder

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.finder.data.FinderStorage
import org.koitharu.kotatsu.finder.data.MangaBakaCatalogue
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.finder.domain.FinderType
import org.koitharu.kotatsu.finder.domain.TagWeight

class MangaBakaCatalogueTest {

	@Test
	fun `an answer is read`() {
		val page = MangaBakaCatalogue.parse(
			JSONObject(
				"""{"status": 200,
				"pagination": {"count": 41, "next": "https://example.org/?page=2", "previous": null, "page": 1, "limit": 40},
				"data": [{
					"id": 7, "title": "Two of Us", "native_title": "ふたり", "romanized_title": "Futari",
					"titles": [
						{"language": "es", "traits": ["official"], "title": "Nosotros dos", "note": null},
						{"language": "en", "traits": [], "title": "Two of Us", "note": null}
					],
					"cover": {"raw": {"url": "https://example.org/raw"}, "x250": {"x1": "https://example.org/250", "x2": null}},
					"authors": ["A. Author"], "artists": ["A. Author", "B. Artist"],
					"description": " Two people. ", "year": 2019, "status": "completed", "content_rating": "suggestive",
					"type": "manhwa", "rating": 81.5, "total_chapters": "40.5", "genres": ["romance"],
					"tags_v2": [
						{"id": 580, "name_path": "Narrative Tropes > Romantic Dynamics > Married Couple", "weight": "core"},
						{"id": 9, "name_path": "Themes > Romance", "weight": "something new"}
					]
				}]}""",
			),
		)
		assertEquals(41, page.total)
		assertTrue(page.hasNext)
		val title = page.titles.single()
		assertEquals("Two of Us", title.title)
		assertEquals(listOf("Nosotros dos", "Two of Us", "Futari", "ふたり"), title.names.map { it.value })
		assertEquals(FinderTitle.Name("Nosotros dos", "es", isOfficial = true), title.names.first())
		assertEquals("https://example.org/250", title.coverUrl)
		assertEquals(listOf("A. Author", "B. Artist"), title.authors)
		assertEquals("Two people.", title.description)
		assertEquals(FinderType.MANHWA, title.type)
		assertEquals(FinderStatus.COMPLETED, title.status)
		assertEquals(40, title.chapters)
		assertFalse(title.isExplicit)
		assertEquals(TagWeight.CORE, title.weightOf(FinderTheme.MARRIED_COUPLE))
		assertEquals(TagWeight.UNWEIGHTED, title.weightOf(FinderTheme.ROMANCE))
	}

	@Test
	fun `what is missing is not a failure`() {
		val page = MangaBakaCatalogue.parse(
			JSONObject(
				"""{"pagination": {"count": 1, "next": null}, "data": [
				{"id": 1, "title": "Bare", "cover": null, "rating": null, "total_chapters": null, "year": null, "status": "unknown",
				"type": "manga", "authors": null, "description": null, "genres": null, "tags_v2": null}]}""",
			),
		)
		assertFalse(page.hasNext)
		val title = page.titles.single()
		assertEquals(0, title.chapters)
		assertEquals(0f, title.rating)
		assertNull(title.status)
		assertNull(title.coverUrl)
		assertNull(title.description)
	}

	@Test
	fun `the address is the same for the same search`() {
		val params = listOf("genre" to "romance", "genre" to "adventure")
		assertEquals(
			"https://api.mangabaka.org/v1/series/search?genre=romance&genre=adventure&page=2&limit=40",
			MangaBakaCatalogue.url(params, 2).toString(),
		)
	}

	@Test
	fun `a saved search is read again, also by a version that knows more or less`() {
		val query = FinderQuery(wanted = setOf(FinderTheme.ISEKAI), statuses = setOf(FinderStatus.COMPLETED))
		val json = FinderStorage.json
		assertEquals(query, json.decodeFromString(FinderQuery.serializer(), json.encodeToString(FinderQuery.serializer(), query)))
		assertEquals(
			FinderQuery(minRating = 70),
			json.decodeFromString(FinderQuery.serializer(), """{"minRating": 70, "sort": "GONE", "isNew": true}"""),
		)
	}
}
