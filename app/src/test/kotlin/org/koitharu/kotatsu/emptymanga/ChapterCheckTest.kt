package org.koitharu.kotatsu.emptymanga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.emptymanga.data.ChapterCheckEntity
import org.koitharu.kotatsu.emptymanga.domain.ChapterProbe
import org.koitharu.kotatsu.emptymanga.domain.EmptyMangaFilter.Companion.isValid
import java.util.concurrent.TimeUnit

class ChapterCheckTest {

	private val now = TimeUnit.DAYS.toMillis(20_000)

	private fun check(hasChapters: Boolean, daysAgo: Long, languages: String = "") =
		ChapterCheckEntity(1L, hasChapters, languages, now - TimeUnit.DAYS.toMillis(daysAgo))

	@Test
	fun `a title without chapters is looked at again after a few days`() {
		assertTrue(check(hasChapters = false, daysAgo = 2).isValid("", now))
		assertFalse(check(hasChapters = false, daysAgo = 4).isValid("", now))
	}

	@Test
	fun `a title with chapters is taken to keep them for much longer`() {
		assertTrue(check(hasChapters = true, daysAgo = 40).isValid("", now))
		assertFalse(check(hasChapters = true, daysAgo = 90).isValid("", now))
	}

	@Test
	fun `an answer about other languages does not count`() {
		assertFalse(check(hasChapters = true, daysAgo = 0, languages = "en").isValid("en,es", now))
	}

	@Test
	fun `an answer from the future does not count`() {
		// The clock of an e-reader that has been flat is anybody's guess
		assertFalse(check(hasChapters = false, daysAgo = -1).isValid("", now))
	}

	@Test
	fun `the count is asked for in every variant of a language`() {
		val url = ChapterProbe.mangaDexFeedUrl("a1b2", listOf("es", "en"))
		assertEquals("/manga/a1b2/feed", url.encodedPath)
		assertEquals(listOf("es", "es-la", "en"), url.queryParameterValues("translatedLanguage[]"))
		assertEquals("0", url.queryParameter("includeExternalUrl"))
		assertEquals(4, url.queryParameterValues("contentRating[]").size)
	}
}
