package org.koitharu.kotatsu.finder.domain

/**
 * Turns a [FinderQuery] into a question for the catalogue, and into what is left to check here.
 *
 * The catalogue takes any number of genres, which a title has to have all of, but only one list of tags, which is either
 * "all of these" or "any of these". A search can need more than one such list ("isekai or adventure, with grown-ups, that
 * pays off"), and then only the list that narrows it down the most is sent.
 */
object FinderPlanner {

	/** Has a couple in it that is together while the story goes on. */
	private val COUPLE_TAGS = setOf(
		2990, // Couple Growth
		908, // Established Couple
		3019, // First Time Dating
		1068, // Fast Romance
		580, // Married Couple
		1035, // Married Life
		1007, // Adult Couple
		2717, // Sexually Active Couple
	)

	/** Those of them that are about the two it is about, so that even a little of it counts. Others can be about parents. */
	private val MAIN_COUPLE_TAGS = setOf(2990, 3019, 1068)

	/** Gets there, which may be only in the last chapter. Some of these are spoilers. */
	private val OUTCOME_TAGS = setOf(
		3111, // Engaged Couple
		1036, // Marriage Proposal
		885, // Unrequited Love Becomes Requited
		243, // Friends to Lovers
		98, // Childhood Friends to Lovers
		246, // Strangers to Lovers
		890, // Enemies Become Lovers
		896, // Rivals Become Lovers
		3216, // Fake Couple Becomes Genuine
	)

	internal val PAYS_OFF_TAGS = COUPLE_TAGS + OUTCOME_TAGS

	/** Known for leaving things as they are. "Slow Romance" is not one of them: slow stories do get there. */
	private val TEASING_TAGS = setOf(
		453, // Love Status Quo
		3266, // Unresolved Romance
		1829, // Inconclusive Ending
	)

	private val ADULT_CAST_TAGS = setOf(
		158, // Primarily Adult Cast
		241, // Mature Romance
		1007, // Adult Couple
		903, // Adult Protagonist
		675, // Adult Male Lead
		1026, // Adult Female Lead
		4209, // Working Adult
		272, // Workplace Romance
		1152, // Office Romance
	)

	/**
	 * @property params in the order they go in the address, which has to be the same every time for the answer to come from
	 * a cache
	 */
	class Plan internal constructor(
		val params: List<Pair<String, String>>,
		private val requirements: List<Requirement>,
		private val unwanted: Set<FinderTheme>,
	) {

		fun accepts(title: FinderTitle): Boolean =
			requirements.all { it.isMetBy(title) } && unwanted.none { title.isAbout(it) }
	}

	fun plan(query: FinderQuery, isAdultAllowed: Boolean, seed: Float = 0f): Plan {
		val requirements = requirements(query)
		val unwanted = query.unwanted - query.wanted
		val params = buildList {
			query.text.trim().takeIf { it.isNotEmpty() }?.let { add("q" to it) }
			addTypes(query.types)
			query.statuses.sorted().forEach { add("status" to it.apiName) }
			addContentRating(isExplicitIncluded = query.isExplicitIncluded && isAdultAllowed)
			addRequirements(requirements)
			unwanted.sorted().forEach { theme ->
				theme.genres.sorted().forEach { add("genre_not" to it) }
				if (theme.genres.isEmpty()) {
					theme.tags.forEach { add("tag_not" to it.id.toString()) }
				}
			}
			if (query.romance != RomanceLevel.ANY) {
				TEASING_TAGS.forEach { add("tag_not" to it.toString()) }
			}
			if (query.length.min > 0) add("chapters_lower" to query.length.min.toString())
			if (query.length.max > 0) add("chapters_upper" to query.length.max.toString())
			if (query.minRating > 0) add("rating_lower" to query.minRating.toString())
			if (query.minYear > 0) add("published_start_date_lower" to query.minYear.toString())
			// By name, what is called the most like it has to come first
			val isByName = query.sort == FinderSort.BEST && query.text.isNotBlank()
			add("sort_by" to if (isByName) "relevance_desc" else query.sort.apiName)
			if (query.sort == FinderSort.SURPRISE) {
				// Without it every page is drawn again and titles repeat
				add("random_seed" to seed.toString())
			}
		}
		return Plan(params, requirements, unwanted)
	}

	private fun requirements(query: FinderQuery): List<Requirement> = buildList {
		if (query.romance != RomanceLevel.ANY) {
			add(ThemeRequirement(listOf(FinderTheme.ROMANCE)))
		}
		if (query.romance == RomanceLevel.PAYS_OFF) {
			add(PaysOffRequirement)
		}
		if (query.isAdultCast) {
			add(AdultCastRequirement)
		}
		// Already asked for by the level, and "any of these" would otherwise be met by every one of them
		val rest = if (query.romance != RomanceLevel.ANY) query.wanted - FinderTheme.ROMANCE else query.wanted
		val (demographics, themes) = rest.sorted().partition { it.group == FinderTheme.Group.DEMOGRAPHIC }
		if (query.isAnyEnough && themes.isNotEmpty()) {
			add(ThemeRequirement(themes))
		} else {
			themes.mapTo(this) { ThemeRequirement(listOf(it)) }
		}
		if (demographics.isNotEmpty()) {
			// Hardly any title is for two of them
			add(ThemeRequirement(demographics))
		}
	}

	private fun MutableList<Pair<String, String>>.addRequirements(requirements: List<Requirement>) {
		val (genres, rest) = requirements.partition { it.genre != null }
		genres.forEach { add("genre" to checkNotNull(it.genre)) }
		if (rest.isEmpty()) {
			return
		}
		if (rest.size > 1 && rest.all { it.tagIds.size == 1 }) {
			rest.forEach { add("tag" to it.tagIds.first().toString()) }
			add("tag_mode" to "and")
		} else {
			rest.minBy { it.size }.tagIds.forEach { add("tag" to it.toString()) }
			add("tag_mode" to "or")
		}
	}

	private fun MutableList<Pair<String, String>>.addTypes(types: Set<FinderType>) {
		types.ifEmpty { FinderType.entries }.sorted().forEach { add("type" to it.apiName) }
	}

	private fun MutableList<Pair<String, String>>.addContentRating(isExplicitIncluded: Boolean) {
		add("content_rating" to "safe")
		add("content_rating" to "suggestive")
		if (isExplicitIncluded) {
			add("content_rating" to "erotica")
			add("content_rating" to "pornographic")
		}
	}

	internal sealed interface Requirement {

		/** Set if naming a genre is all it takes to ask for it. */
		val genre: String?

		val tagIds: List<Int>

		val size: Int

		fun isMetBy(title: FinderTitle): Boolean
	}

	private class ThemeRequirement(val themes: List<FinderTheme>) : Requirement {

		override val genre: String?
			get() = themes.singleOrNull()?.genre

		override val tagIds: List<Int>
			get() = themes.flatMap { theme -> theme.tags.map { it.id } }.distinct()

		override val size: Int
			get() = themes.sumOf { it.size }

		override fun isMetBy(title: FinderTitle): Boolean = themes.any { title.isAbout(it) }
	}

	private data object PaysOffRequirement : Requirement {

		override val genre: String?
			get() = null

		override val tagIds: List<Int> = PAYS_OFF_TAGS.toList()

		override val size: Int
			get() = 9_000

		override fun isMetBy(title: FinderTitle): Boolean {
			if (title.isMoreThanIncidental(COUPLE_TAGS) || title.heaviestOf(MAIN_COUPLE_TAGS) != null) {
				return true
			}
			// In a harem somebody wins in the end, after all the teasing there is
			return title.isMoreThanIncidental(OUTCOME_TAGS) && !title.isAbout(FinderTheme.HAREM)
		}
	}

	private data object AdultCastRequirement : Requirement {

		override val genre: String?
			get() = null

		override val tagIds: List<Int> = ADULT_CAST_TAGS.toList()

		override val size: Int
			get() = 14_000

		override fun isMetBy(title: FinderTitle): Boolean = title.isMoreThanIncidental(ADULT_CAST_TAGS)
	}

	private fun FinderTitle.isMoreThanIncidental(ids: Set<Int>): Boolean {
		val weight = heaviestOf(ids) ?: return false
		return weight != TagWeight.INCIDENTAL
	}
}
