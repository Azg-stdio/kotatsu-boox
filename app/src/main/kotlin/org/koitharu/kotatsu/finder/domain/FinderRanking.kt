package org.koitharu.kotatsu.finder.domain

/** Puts what is the most of what was asked for first, among titles that all fit. */
object FinderRanking {

	/** A story about two people has this much of what is said about it be about them. BECK and Bakuman are at 0.08. */
	private const val FULL_ROMANCE_SHARE = 0.3f

	private const val WEIGHT_ROMANCE = 0.4f
	private const val WEIGHT_THEMES = 0.35f
	private const val WEIGHT_RATING = 0.35f

	/** The order they came in says which are the better known, which is worth something but should not decide it. */
	private const val WEIGHT_ORDER = 0.2f

	/** What the reader loves should be noticed, but not take over a search for something else. */
	private const val WEIGHT_LOVED = 0.2f

	private const val RATING_MIN = 55f
	private const val RATING_MAX = 85f

	private val RELATIONSHIP_PATHS = arrayOf(
		"Narrative Tropes > Romantic Dynamics",
		"Narrative Tropes > Love Tropes",
		"Themes > Courtship",
		"Relationship > Changing",
		"Themes > Romance",
		"Relationship > Romantic",
		"Themes > Mature Romance",
		"Themes > Kinship > Marriage",
	)

	fun sort(
		titles: List<FinderTitle>,
		query: FinderQuery,
		profile: FinderProfile = FinderProfile(),
	): List<FinderTitle> {
		if (query.sort != FinderSort.BEST || query.text.isNotBlank()) {
			return titles
		}
		val scores = HashMap<Long, Float>(titles.size)
		titles.forEachIndexed { i, title ->
			scores[title.id] = score(title, query, profile) - WEIGHT_ORDER * i / titles.size
		}
		return titles.sortedByDescending { scores.getValue(it.id) }
	}

	internal fun score(title: FinderTitle, query: FinderQuery, profile: FinderProfile = FinderProfile()): Float {
		var result = WEIGHT_RATING * ratingShare(title.rating)
		if (query.romance != RomanceLevel.ANY || FinderTheme.ROMANCE in query.wanted) {
			result += WEIGHT_ROMANCE * (romanceShare(title) / FULL_ROMANCE_SHARE).coerceAtMost(1f)
		}
		val shares = query.wanted.filter { it != FinderTheme.ROMANCE }.map { title.weightOf(it)?.share ?: 0f }
		if (shares.isNotEmpty()) {
			result += WEIGHT_THEMES * if (query.isAnyEnough) shares.max() else shares.sum() / shares.size
		}
		if (profile.loved.any { it !in query.wanted && title.isAbout(it) }) {
			result += WEIGHT_LOVED
		}
		return result
	}

	/** How much of what is said about a title is about a relationship, from 0 to 1. */
	fun romanceShare(title: FinderTitle): Float {
		var all = 0f
		var romantic = 0f
		for (tag in title.tags) {
			all += tag.weight.share
			if (RELATIONSHIP_PATHS.any { tag.path.startsWith(it) }) {
				romantic += tag.weight.share
			}
		}
		return if (all == 0f) 0f else romantic / all
	}

	/** An unrated title is as good as a poor one: there is nothing to go by. */
	private fun ratingShare(rating: Float): Float =
		((rating - RATING_MIN) / (RATING_MAX - RATING_MIN)).coerceIn(0f, 1f)
}
