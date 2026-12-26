package org.koitharu.kotatsu.list.domain

import org.koitharu.kotatsu.R

/**
 * Which titles of the library are shown: only those of the private space while it is open, and all the others while it
 * is closed. Added to the lists by their repositories and never offered as a chip, so it cannot be turned off.
 *
 * A [ListFilterOption] so that the lists built by [org.koitharu.kotatsu.core.db.MangaQueryBuilder] leave the titles out
 * in SQL, before their limit: filtering a page afterwards would leave it short or empty.
 */
data class LibraryScope(
	val privateIds: Set<Long>,
	val isPrivate: Boolean,
) : ListFilterOption {

	override val titleResId: Int
		get() = R.string.private_space

	override val iconResId: Int
		get() = R.drawable.ic_lock

	override val titleText: CharSequence?
		get() = null

	override val groupKey: String
		get() = "_private_space"

	/** Whether nothing is left out, as when the space has never been used. */
	val isUnrestricted: Boolean
		get() = !isPrivate && privateIds.isEmpty()

	fun accepts(mangaId: Long): Boolean = (mangaId in privateIds) == isPrivate

	/**
	 * The ids are written into the query rather than bound, as SQLite takes at most 999 arguments on older devices.
	 * They are numbers, so there is nothing to escape.
	 */
	fun sqlCondition(table: String): String = when {
		privateIds.isEmpty() -> if (isPrivate) "0" else "1"
		else -> privateIds.joinToString(
			prefix = "$table.manga_id ${if (isPrivate) "IN" else "NOT IN"} (",
			postfix = ")",
		)
	}

	companion object {

		/** For what is seen outside the app, such as widgets and shortcuts, which never show the space. */
		fun outside(privateIds: Set<Long>) = LibraryScope(privateIds, isPrivate = false)
	}
}
