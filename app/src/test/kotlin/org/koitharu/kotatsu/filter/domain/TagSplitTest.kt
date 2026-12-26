package org.koitharu.kotatsu.filter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaListFilterCapabilities
import org.koitharu.kotatsu.parsers.model.MangaTag

class TagSplitTest {

	private val romance = tag("Romance", "romance")
	private val comedy = tag("Comedy", "comedy")
	private val drama = tag("Drama", "drama")

	private val oneTag = MangaListFilterCapabilities(isMultipleTagsSupported = false)
	private val everything = MangaListFilterCapabilities(isMultipleTagsSupported = true, isTagsExclusionSupported = true)

	@Test
	fun `a source that takes everything is asked for everything`() {
		val filter = MangaListFilter(tags = setOf(romance, comedy), tagsExclude = setOf(drama))
		val split = TagSplit.of(filter, everything)
		assertFalse(split.isNeeded)
		assertEquals(filter, split.request)
	}

	@Test
	fun `a source of one tag is asked for the first, and the others are checked here`() {
		val split = TagSplit.of(MangaListFilter(tags = linkedSetOf(romance, comedy, drama)), oneTag)
		assertEquals(setOf(romance), split.request.tags)
		assertEquals(setOf(comedy, drama), split.required)
	}

	@Test
	fun `tags a source cannot leave out are left out here`() {
		val split = TagSplit.of(MangaListFilter(tags = setOf(romance), tagsExclude = setOf(drama)), oneTag)
		assertEquals(setOf(romance), split.request.tags)
		assertTrue(split.request.tagsExclude.isEmpty())
		assertEquals(setOf(drama), split.excluded)
		assertTrue(split.required.isEmpty())
	}

	@Test
	fun `a title has to have every tag`() {
		val split = TagSplit.of(MangaListFilter(tags = linkedSetOf(romance, comedy)), oneTag)
		assertEquals(true, split.decide(listOf(romance, comedy), isComplete = true))
		assertEquals(false, split.decide(listOf(romance), isComplete = true))
	}

	@Test
	fun `a list that seems to lack a tag may only be showing some of them`() {
		val split = TagSplit.of(MangaListFilter(tags = linkedSetOf(romance, comedy)), oneTag)
		assertNull(split.decide(listOf(romance), isComplete = false))
		assertNull(split.decide(emptyList(), isComplete = false))
		assertEquals(true, split.decide(listOf(romance, comedy), isComplete = false))
	}

	@Test
	fun `a tag to leave out is enough to tell, and its absence is not`() {
		val split = TagSplit.of(MangaListFilter(tagsExclude = setOf(drama)), oneTag)
		assertEquals(false, split.decide(listOf(romance, drama), isComplete = false))
		assertNull(split.decide(listOf(romance), isComplete = false))
		assertEquals(true, split.decide(listOf(romance), isComplete = true))
	}

	@Test
	fun `a tag is found however it is spelt`() {
		val split = TagSplit.of(MangaListFilter(tags = linkedSetOf(romance, tag("Slice of Life", "slice-of-life"))), oneTag)
		assertEquals(true, split.decide(listOf(tag("slice_of_life", "123")), isComplete = true))
		assertEquals(true, split.decide(listOf(tag("Something else", "slice-of-life")), isComplete = true))
	}

	private fun tag(title: String, key: String) = MangaTag(title, key, UnknownMangaSource)
}
