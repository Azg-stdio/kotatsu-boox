package org.koitharu.kotatsu.filter.domain

import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * The list of each source looked at last, so that a tag of a title found in it can be added to its tags, or left out
 * of them, the way one clicks from tag to tag on a website.
 */
object TagTrail {

	data class Entry(val filter: MangaListFilter, val sortOrder: SortOrder?)

	private val last = ConcurrentHashMap<String, Entry>()

	fun remember(source: MangaSource, filter: MangaListFilter, sortOrder: SortOrder?) {
		if (filter.tags.isEmpty() && filter.tagsExclude.isEmpty()) {
			last.remove(source.name)
		} else {
			last[source.name] = Entry(filter, sortOrder)
		}
	}

	/** The tags of the last list of [tag]'s source, or null if it had none or already has [tag]. */
	fun current(tag: MangaTag): Entry? = last[tag.source.name]?.takeUnless {
		tag in it.filter.tags || tag in it.filter.tagsExclude
	}

	fun withTag(entry: Entry, tag: MangaTag) = entry.copy(
		filter = entry.filter.copy(tags = entry.filter.tags + tag, tagsExclude = entry.filter.tagsExclude - tag, query = null),
	)

	fun withoutTag(entry: Entry, tag: MangaTag) = entry.copy(
		filter = entry.filter.copy(tags = entry.filter.tags - tag, tagsExclude = entry.filter.tagsExclude + tag, query = null),
	)
}
