package org.koitharu.kotatsu.list.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.core.db.MangaQueryBuilder

class LibraryScopeTest {

	@Test
	fun `outside the space its titles are left out, and inside only they are shown`() {
		val outside = LibraryScope(setOf(1L, 2L), isPrivate = false)
		val inside = LibraryScope(setOf(1L, 2L), isPrivate = true)
		assertFalse(outside.accepts(1L))
		assertTrue(outside.accepts(3L))
		assertTrue(inside.accepts(1L))
		assertFalse(inside.accepts(3L))
	}

	@Test
	fun `an empty space shows everything outside and nothing inside`() {
		assertTrue(LibraryScope(emptySet(), isPrivate = false).isUnrestricted)
		assertEquals("1", LibraryScope(emptySet(), isPrivate = false).sqlCondition("history"))
		assertEquals("0", LibraryScope(emptySet(), isPrivate = true).sqlCondition("history"))
	}

	@Test
	fun `the lists of the library leave the titles out in their query`() {
		val query = MangaQueryBuilder("history") { null }
			.where("history.deleted_at = 0")
			.filters(setOf(LibraryScope(setOf(7L, 9L), isPrivate = false)))
			.limit(16)
			.build()
			.sql
		assertEquals("SELECT * FROM history WHERE history.deleted_at = 0 AND history.manga_id NOT IN (7, 9) LIMIT 16", query)
	}
}
