package org.koitharu.kotatsu.finder.domain

/** A title as the catalogue describes it, wherever it can be read. */
data class FinderTitle(
	val id: Long,
	val title: String,
	/** Every name it goes by, [title] included. */
	val names: List<Name>,
	val coverUrl: String?,
	val description: String?,
	val authors: List<String>,
	val year: Int,
	val type: FinderType?,
	val status: FinderStatus?,
	/** From 0 to 100, or 0 if nobody has rated it. */
	val rating: Float,
	/** How many there are at the origin, or 0 if that is not known. */
	val chapters: Int,
	val isExplicit: Boolean,
	val genres: Set<String>,
	val tags: List<Tag>,
) {

	/** @property language as the catalogue has it: `es`, `pt-br`, `ja-Latn` */
	data class Name(val value: String, val language: String?, val isOfficial: Boolean)

	data class Tag(val id: Int, val path: String, val weight: TagWeight)

	/** How much of a part [theme] has in it. */
	fun weightOf(theme: FinderTheme): TagWeight? = heaviest { tag -> theme.tags.any { tag.isPartOf(it) } }

	fun heaviestOf(ids: Set<Int>): TagWeight? = heaviest { it.id in ids }

	/** Whether it is about [theme], and does not merely touch on it. */
	fun isAbout(theme: FinderTheme): Boolean {
		if (theme.genres.any { it in genres }) {
			return true
		}
		val weight = weightOf(theme) ?: return false
		return weight != TagWeight.INCIDENTAL
	}

	private inline fun heaviest(predicate: (Tag) -> Boolean): TagWeight? {
		var result: TagWeight? = null
		for (tag in tags) {
			if ((result == null || tag.weight > result) && predicate(tag)) {
				result = tag.weight
			}
		}
		return result
	}

	private fun Tag.isPartOf(other: FinderTheme.Tag): Boolean = id == other.id ||
		(path.length > other.path.length && path.startsWith(other.path) && path.startsWith(" > ", other.path.length))
}

/** From the least to the most important. Readers vote on it, and [UNWEIGHTED] is a tag nobody has voted on. */
enum class TagWeight(val apiName: String, val share: Float) {

	INCIDENTAL("incidental", 0.1f),
	UNWEIGHTED("unweighted", 0.5f),
	RECURRENT("recurrent", 0.5f),
	DEFINING("defining", 0.8f),
	CORE("core", 1f);

	companion object {

		fun of(apiName: String?): TagWeight = entries.find { it.apiName == apiName } ?: UNWEIGHTED
	}
}
