package org.koitharu.kotatsu.filter.domain

import org.koitharu.kotatsu.discover.domain.DiscoverRanking
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaListFilterCapabilities
import org.koitharu.kotatsu.parsers.model.MangaTag

/**
 * A list may ask for more tags than its source can filter by: several where it takes one, or some to leave out where it
 * cannot leave any out. The source is then asked for what it can do, and the rest is checked here, title by title.
 *
 * @param request what the source is asked for
 * @param required tags a title must have as well, checked here
 * @param excluded tags a title must not have, checked here
 */
data class TagSplit(
	val request: MangaListFilter,
	val required: Set<MangaTag>,
	val excluded: Set<MangaTag>,
) {

	/** Whether there is anything to check here at all. */
	val isNeeded: Boolean
		get() = required.isNotEmpty() || excluded.isNotEmpty()

	/**
	 * Whether a title with [tags] is wanted, or null if they do not say: the tags a list gives may be only some of them,
	 * so a title that seems to lack a tag, or one with none to leave out, has to be looked at in full.
	 */
	fun decide(tags: Collection<MangaTag>, isComplete: Boolean): Boolean? {
		val names = tags.flatMapTo(HashSet()) { namesOf(it) }
		if (excluded.any { it.isIn(names) }) {
			return false
		}
		val hasAll = required.all { it.isIn(names) }
		return when {
			isComplete -> hasAll
			hasAll && excluded.isEmpty() -> true
			else -> null
		}
	}

	private fun MangaTag.isIn(names: Set<String>): Boolean = namesOf(this).any { it in names }

	companion object {

		val NONE = TagSplit(MangaListFilter.EMPTY, emptySet(), emptySet())

		fun of(filter: MangaListFilter, capabilities: MangaListFilterCapabilities): TagSplit {
			val tags = filter.tags
			// The tag chosen first goes to the source, as it is the one the list was opened with
			val requestTags = if (capabilities.isMultipleTagsSupported || tags.size <= 1) tags else setOf(tags.first())
			val exclude = filter.tagsExclude
			val requestExclude = when {
				!capabilities.isTagsExclusionSupported -> emptySet()
				capabilities.isMultipleTagsSupported || exclude.size <= 1 -> exclude
				else -> setOf(exclude.first())
			}
			if (requestTags.size == tags.size && requestExclude.size == exclude.size) {
				return TagSplit(filter, emptySet(), emptySet())
			}
			return TagSplit(
				request = filter.copy(tags = requestTags, tagsExclude = requestExclude),
				required = tags - requestTags,
				excluded = exclude - requestExclude,
			)
		}

		/**
		 * The same tag can come with another key from a list than from a title's page, or be spelt another way, so it
		 * is known by its key, its title and the genre the title stands for.
		 */
		internal fun namesOf(tag: MangaTag): List<String> = listOfNotNull(
			"key:" + tag.key.trim().lowercase(),
			"title:" + plain(tag.title),
			DiscoverRanking.canonicalTag(tag.title)?.let { "genre:$it" },
		)

		private fun plain(title: String): String = title.trim().lowercase()
			.replace('_', ' ')
			.replace('-', ' ')
			.replace(Regex("\\s+"), " ")
	}
}
