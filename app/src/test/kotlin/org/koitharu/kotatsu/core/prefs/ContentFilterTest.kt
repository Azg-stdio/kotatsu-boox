package org.koitharu.kotatsu.core.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.core.model.LocalMangaSource
import org.koitharu.kotatsu.core.model.MangaSourceInfo
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.ParserMangaSource

class ContentFilterTest {

	private val spanishFirst = ContentFilter(listOf("es", "en"), isAdultBlocked = false, isEmptyHidden = true)

	private fun source(locale: String, type: ContentType = ContentType.MANGA): ParserMangaSource =
		object : ParserMangaSource("FAKE_$locale$type", "Fake", locale, type, false) {}

	@Test
	fun `only sources in the picked languages, or in several, are accepted`() {
		assertTrue(spanishFirst.accepts(source("es")))
		assertTrue(spanishFirst.accepts(source("en")))
		assertTrue(spanishFirst.accepts(source("")))
		assertFalse(spanishFirst.accepts(source("fr")))
		assertFalse(spanishFirst.accepts(source("pt")))
	}

	@Test
	fun `a source wrapped with its state is judged by the source itself`() {
		assertTrue(spanishFirst.accepts(MangaSourceInfo(source("es"), isEnabled = true, isPinned = false)))
		assertFalse(spanishFirst.accepts(MangaSourceInfo(source("fr"), isEnabled = true, isPinned = false)))
	}

	@Test
	fun `what is on the device has no language to go by`() {
		assertTrue(spanishFirst.accepts(LocalMangaSource))
	}

	@Test
	fun `no language picked means every language`() {
		val filter = spanishFirst.copy(languages = emptyList())
		assertTrue(filter.accepts(source("fr")))
		assertEquals(0, filter.languageRank(source("fr")))
	}

	@Test
	fun `adult sources are only left out when blocked`() {
		val adult = source("es", ContentType.HENTAI)
		assertTrue(spanishFirst.accepts(adult))
		assertFalse(spanishFirst.copy(isAdultBlocked = true).accepts(adult))
		assertFalse(ContentFilter(emptyList(), isAdultBlocked = true, isEmptyHidden = false).accepts(adult))
	}

	@Test
	fun `the first language goes first, then sources in several, then the second`() {
		val sorted = listOf("fr", "en", "", "es").sortedBy { spanishFirst.languageRank(source(it)) }
		assertEquals(listOf("es", "", "en", "fr"), sorted)
	}

	@Test
	fun `a regional code counts as its language`() {
		assertTrue(spanishFirst.acceptsLanguage("es-LA"))
		assertTrue(spanishFirst.acceptsLanguage("en_US"))
		assertFalse(spanishFirst.acceptsLanguage("pt-br"))
	}
}
