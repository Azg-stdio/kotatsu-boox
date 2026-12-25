package org.koitharu.kotatsu.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.core.network.MangaDexFilterInterceptor.Companion.withFilter
import org.koitharu.kotatsu.core.prefs.ContentFilter

class MangaDexFilterInterceptorTest {

	private val filter = ContentFilter(listOf("es", "en"), isAdultBlocked = false, isEmptyHidden = true)
	private val list = ("https://api.mangadex.org/manga?limit=20&offset=0" +
		"&contentRating[]=safe&contentRating[]=suggestive&contentRating[]=erotica&contentRating[]=pornographic").toHttpUrl()

	@Test
	fun `a list is asked for in all the languages, with chapters`() {
		val url = list.withFilter(filter)
		assertEquals(listOf("es", "es-la", "en"), url.queryParameterValues("availableTranslatedLanguage[]"))
		assertEquals(listOf("true"), url.queryParameterValues("hasAvailableChapters"))
		assertEquals(list.queryParameterValues("contentRating[]"), url.queryParameterValues("contentRating[]"))
		assertEquals("20", url.queryParameter("limit"))
	}

	@Test
	fun `a language picked in the filter of the source wins`() {
		val url = list.newBuilder().addQueryParameter("availableTranslatedLanguage[]", "es").build().withFilter(filter)
		assertEquals(listOf("es", "es-la"), url.queryParameterValues("availableTranslatedLanguage[]"))
	}

	@Test
	fun `blocking adult content leaves the ratings that are not`() {
		val url = list.withFilter(filter.copy(isAdultBlocked = true))
		assertEquals(listOf("safe", "suggestive"), url.queryParameterValues("contentRating[]"))
	}

	@Test
	fun `blocking adult content does not fall back to what the site shows by default`() {
		val onlyAdult = "https://api.mangadex.org/manga?contentRating[]=pornographic".toHttpUrl()
		val url = onlyAdult.withFilter(filter.copy(isAdultBlocked = true))
		assertEquals(listOf("safe", "suggestive"), url.queryParameterValues("contentRating[]"))
	}

	@Test
	fun `brackets are the same whether escaped or not`() {
		val address = "https://api.mangadex.org/manga?contentRating[]=erotica&availableTranslatedLanguage[]=es"
		for (url in listOf(address, address.replace("[", "%5B").replace("]", "%5D"))) {
			val filtered = url.toHttpUrl().withFilter(filter.copy(isAdultBlocked = true))
			assertEquals(listOf("safe", "suggestive"), filtered.queryParameterValues("contentRating[]"))
			assertEquals(listOf("es", "es-la"), filtered.queryParameterValues("availableTranslatedLanguage[]"))
		}
	}

	@Test
	fun `with everything off nothing changes`() {
		assertEquals(list, list.withFilter(ContentFilter(emptyList(), isAdultBlocked = false, isEmptyHidden = false)))
	}

	@Test
	fun `requests for a title or for known titles are left alone`() {
		val urls = listOf(
			"https://api.mangadex.org/manga/a1b2/feed?limit=0",
			"https://api.mangadex.org/manga/a1b2",
			"https://api.mangadex.org/manga?ids[]=a1b2&limit=100",
			"https://api.mangadex.org/manga/tag",
		).map { it.toHttpUrl() }
		assertEquals(urls, urls.map { it.withFilter(filter.copy(isAdultBlocked = true)) })
	}
}
