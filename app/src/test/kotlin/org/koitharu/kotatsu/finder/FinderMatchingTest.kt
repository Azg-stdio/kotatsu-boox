package org.koitharu.kotatsu.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.core.model.TestMangaSource
import org.koitharu.kotatsu.finder.domain.FinderMatch
import org.koitharu.kotatsu.finder.domain.FinderMatching
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.RATING_UNKNOWN

class FinderMatchingTest {

	private val title = title(
		name = "The Strongest Wizard Making Full Use of the Strategy Guide -No Taking Orders-",
		names = listOf(
			FinderTitle.Name("The Strongest Wizard Making Full Use of the Strategy Guide -No Taking Orders-", "en", true),
			FinderTitle.Name("El mago más fuerte", "es-la", false),
			FinderTitle.Name("El mago más fuerte que usa la guía", "es", true),
			FinderTitle.Name("攻略本を駆使する最強の魔法使い", "ja", true),
			FinderTitle.Name("Kouryakubon wo Kushi suru Saikyou no Mahoutsukai", "ja-Latn", true),
		),
	)

	@Test
	fun `a source is asked in its own language first`() {
		assertEquals(
			listOf("El mago más fuerte que usa la guía", "The Strongest Wizard Making Full Use of the Strategy Guide"),
			FinderMatching.queries(title, "es"),
		)
		val others = listOf(
			"The Strongest Wizard Making Full Use of the Strategy Guide",
			"Kouryakubon wo Kushi suru Saikyou no Mahoutsukai",
		)
		assertEquals(others, FinderMatching.queries(title, "en"))
		assertEquals(others, FinderMatching.queries(title, ""))
		assertEquals(listOf("Horimiya"), FinderMatching.queries(title(name = "Horimiya"), "es"))
		assertEquals("too little is left", listOf("Re:Monster"), FinderMatching.queries(title(name = "Re:Monster"), "en"))
	}

	@Test
	fun `a title is known by any of its names but not by those of a spin-off`() {
		val same = manga("Kouryakubon o Kushi suru Saikyou no Mahoutsukai")
		assertEquals(same, FinderMatching.findSame(title, listOf(manga("Saikyou"), same)))
		val byAltTitle = manga("Something else", altTitle = "El mago más fuerte")
		assertEquals(byAltTitle, FinderMatching.findSame(title, listOf(byAltTitle)))
		val solo = title(name = "Solo Leveling")
		assertNull(FinderMatching.findSame(solo, listOf(manga("Solo Leveling: Ragnarok"), manga("Solo Farming"))))
	}

	@Test
	fun `two titles of the same short name are told apart by who made them`() {
		val orange = title(name = "Orange", authors = listOf("Ichigo Takano"))
		assertTrue(FinderMatching.isBySomebodyElse(orange, manga("Orange", author = "Benjamin")))
		assertFalse(FinderMatching.isBySomebodyElse(orange, manga("Orange", author = "TAKANO Ichigo")))
		assertFalse("not known", FinderMatching.isBySomebodyElse(orange, manga("Orange")))
		assertFalse("in another alphabet", FinderMatching.isBySomebodyElse(orange, manga("Orange", author = "高野苺")))
		assertFalse(
			"the same name written another way",
			FinderMatching.isBySomebodyElse(title(name = "Bibi", authors = listOf("Yūki Itō")), manga("Bibi", author = "Yuuki Itou")),
		)
		assertFalse("a long name is no coincidence", FinderMatching.isBySomebodyElse(title, manga(title.title, author = "X Y")))
	}

	@Test
	fun `the first language wins unless it has too little of it`() {
		val spanish = FinderMatch(manga("A"), 4, "es")
		val english = FinderMatch(manga("B"), 72, "en")
		assertEquals(english, FinderMatching.best(listOf(spanish, english), total = 72, isLanguageAsked = true))
		assertEquals(spanish, FinderMatching.best(listOf(spanish.copy(chapters = 60), english), total = 72, isLanguageAsked = true)?.copy(chapters = 4))
		assertEquals(spanish, FinderMatching.best(listOf(spanish), total = 72, isLanguageAsked = true))
		assertNull(FinderMatching.best(listOf(spanish.copy(chapters = 0)), total = 72, isLanguageAsked = true))
	}

	@Test
	fun `a source that does not tell its language comes after those that do`() {
		val unknown = FinderMatch(manga("A"), 72, null)
		val english = FinderMatch(manga("B"), 20, "en")
		assertEquals(english, FinderMatching.best(listOf(unknown, english), total = 72, isLanguageAsked = true))
		assertEquals(unknown, FinderMatching.best(listOf(unknown), total = 72, isLanguageAsked = true))
		assertEquals(unknown, FinderMatching.best(listOf(unknown, english), total = 72, isLanguageAsked = false))
	}

	@Test
	fun `a chapter is counted once and in a language of the reader`() {
		val chapters = List(10) { chapter(it + 1f, "Español") } +
			List(10) { chapter(it + 1f, "Español (Latinoamérica)") } +
			List(40) { chapter(it + 1f, "English") } +
			List(90) { chapter(it + 1f, "Français") }
		val known = listOf("en", "es", "fr")
		assertEquals(10 to "es", FinderMatching.countChapters(chapters, "es", listOf("es"), known).let { 10 to it.second })
		assertEquals(40 to "en", FinderMatching.countChapters(chapters, null, listOf("es", "en"), known))
		assertEquals(10 to "es", FinderMatching.countChapters(chapters, "", listOf("es"), known))
		assertEquals(0 to null, FinderMatching.countChapters(chapters, null, listOf("de"), known + "de"))
		assertEquals(90 to "fr", FinderMatching.countChapters(chapters, null, emptyList(), known))
		assertEquals(0 to null, FinderMatching.countChapters(emptyList(), null, listOf("es"), known))
	}

	@Test
	fun `branches that say nothing of a language are not a reason to hide it`() {
		val chapters = List(12) { chapter(it + 1f, "Some group") }
		assertEquals(12 to null, FinderMatching.countChapters(chapters, null, listOf("es"), listOf("en", "es")))
		val single = List(12) { chapter(it + 1f, null) } + chapter(12f, null)
		assertEquals(12 to "es", FinderMatching.countChapters(single, "es", listOf("es", "en"), listOf("en", "es")))
	}

	private fun chapter(number: Float, branch: String?) = MangaChapter(
		id = number.toLong(),
		title = null,
		number = number,
		volume = 0,
		url = "",
		scanlator = null,
		uploadDate = 0L,
		branch = branch,
		source = TestMangaSource,
	)

	private fun manga(name: String, altTitle: String? = null, author: String? = null) = Manga(
		id = name.hashCode().toLong(),
		title = name,
		altTitles = setOfNotNull(altTitle),
		url = "",
		publicUrl = "",
		rating = RATING_UNKNOWN,
		contentRating = null,
		coverUrl = null,
		tags = emptySet(),
		state = null,
		authors = setOfNotNull(author),
		source = TestMangaSource,
	)
}
