package org.koitharu.kotatsu.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.koitharu.kotatsu.finder.domain.FinderLength
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderQueryParser
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.FinderType
import org.koitharu.kotatsu.finder.domain.RomanceLevel

class FinderQueryParserTest {

	@Test
	fun `filters are read in English`() {
		assertEquals(
			FinderQuery(
				wanted = setOf(FinderTheme.ISEKAI, FinderTheme.ROMANCE),
				statuses = setOf(FinderStatus.COMPLETED),
				isAdultCast = true,
			),
			FinderQueryParser.parse("Finished isekai romance with adults"),
		)
		assertEquals(
			FinderQuery(wanted = setOf(FinderTheme.GENDER_BENDER), types = setOf(FinderType.MANHWA)),
			FinderQueryParser.parse("gender-bender manhwa"),
		)
		assertEquals(
			FinderQuery(wanted = setOf(FinderTheme.GIRLS_LOVE), length = FinderLength.SHORT),
			FinderQueryParser.parse("a short girls' love story"),
		)
	}

	@Test
	fun `filters are read in Spanish with or without accents`() {
		val expected = FinderQuery(
			wanted = setOf(FinderTheme.ISEKAI, FinderTheme.ADVENTURE),
			unwanted = setOf(FinderTheme.HAREM),
			isAnyEnough = true,
		)
		assertEquals(expected, FinderQueryParser.parse("isekai o aventura sin harén"))
		assertEquals(expected, FinderQueryParser.parse("ISEKAI o aventura, sin haren"))
		assertEquals(
			FinderQuery(wanted = setOf(FinderTheme.SCI_FI), statuses = setOf(FinderStatus.RELEASING)),
			FinderQueryParser.parse("ciencia ficción en emisión"),
		)
	}

	@Test
	fun `the longest phrase counts`() {
		assertEquals(FinderQuery(romance = RomanceLevel.PAYS_OFF), FinderQueryParser.parse("romance de verdad"))
		assertEquals(FinderQuery(romance = RomanceLevel.NO_TEASING), FinderQueryParser.parse("no teasing"))
		assertEquals(FinderQuery(wanted = setOf(FinderTheme.NON_HUMAN)), FinderQueryParser.parse("no humano"))
	}

	@Test
	fun `a title is not taken for filters`() {
		assertNull(FinderQueryParser.parse("Horimiya"))
		assertNull(FinderQueryParser.parse("Kaguya-sama: Love Is War"))
		assertNull(FinderQueryParser.parse("The Isekai Doctor"))
		assertNull(FinderQueryParser.parse(""))
		assertNull(FinderQueryParser.parse("the a of"))
		assertNull("nothing to leave out", FinderQueryParser.parse("romance without"))
		assertNull(FinderQueryParser.parse("not finished"))
	}

	@Test
	fun `no word means two things`() {
		val words = FinderTheme.entries.flatMap { it.words }
		assertEquals(words.distinct(), words)
		assertEquals("as they are looked up", words.map { it.lowercase().trim() }, words)
	}
}
