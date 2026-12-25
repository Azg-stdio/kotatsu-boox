package org.koitharu.kotatsu.finder.domain

import androidx.annotation.StringRes
import kotlinx.serialization.Serializable
import org.koitharu.kotatsu.R

/**
 * What to find. Saved as it is, so everything in it needs a default and none of the names can change.
 */
@Serializable
data class FinderQuery(
	val text: String = "",
	val wanted: Set<FinderTheme> = emptySet(),
	val unwanted: Set<FinderTheme> = emptySet(),
	/** Whether one of the [wanted] is enough. Those that tell who a title is for are always asked for on their own. */
	val isAnyEnough: Boolean = false,
	val romance: RomanceLevel = RomanceLevel.ANY,
	val isAdultCast: Boolean = false,
	/** Empty for all of them, and so are [types]. */
	val statuses: Set<FinderStatus> = emptySet(),
	val types: Set<FinderType> = emptySet(),
	val length: FinderLength = FinderLength.ANY,
	/** From 0 to 100. */
	val minRating: Int = 0,
	val minYear: Int = 0,
	val isExplicitIncluded: Boolean = false,
	/** Whether to leave out what none of the reader's sources has. */
	val isReadableOnly: Boolean = true,
	val sort: FinderSort = FinderSort.BEST,
) {

	/** How many things are asked for besides the text, for the button that opens the filters. */
	val filtersCount: Int
		get() = wanted.size + unwanted.size + statuses.size + types.size + listOf(
			romance != RomanceLevel.ANY,
			isAdultCast,
			length != FinderLength.ANY,
			minRating > 0,
			minYear > 0,
			isExplicitIncluded,
		).count { it }

	/** Wanted, then not wanted, then neither again. */
	fun toggle(theme: FinderTheme): FinderQuery = when (theme) {
		in wanted -> copy(wanted = wanted - theme, unwanted = unwanted + theme)
		in unwanted -> copy(unwanted = unwanted - theme)
		else -> copy(wanted = wanted + theme)
	}

	/** What [profile] avoids is left out, except for what is asked for here. */
	fun with(profile: FinderProfile): FinderQuery = copy(unwanted = unwanted + (profile.avoided - wanted))
}

/**
 * The tastes of the reader, who fills it in: it starts out empty, so that nobody is missing anything without knowing.
 *
 * @property loved goes before the rest in the best matches, which is worked out here and told to nobody
 * @property avoided is crossed out in a new search, and can be tapped to have it back in that one
 */
@Serializable
data class FinderProfile(
	val loved: Set<FinderTheme> = emptySet(),
	val avoided: Set<FinderTheme> = emptySet(),
) {

	val isEmpty: Boolean
		get() = loved.isEmpty() && avoided.isEmpty()

	/** Loved, then avoided, then neither again. */
	fun toggle(theme: FinderTheme): FinderProfile = when (theme) {
		in loved -> copy(loved = loved - theme, avoided = avoided + theme)
		in avoided -> copy(avoided = avoided - theme)
		else -> copy(loved = loved + theme)
	}
}

/** How far a love story has to get. */
enum class RomanceLevel(@StringRes val titleResId: Int, @StringRes val summaryResId: Int) {

	ANY(R.string.finder_romance_any, R.string.finder_romance_any_summary),

	/** Leaves out the ones known for never getting anywhere. */
	NO_TEASING(R.string.finder_romance_no_teasing, R.string.finder_romance_no_teasing_summary),

	/** Only the ones known to have a real couple in them. */
	PAYS_OFF(R.string.finder_romance_pays_off, R.string.finder_romance_pays_off_summary),
}

enum class FinderStatus(val apiName: String, @StringRes val titleResId: Int) {

	COMPLETED("completed", R.string.state_finished),
	RELEASING("releasing", R.string.state_ongoing),
	HIATUS("hiatus", R.string.state_paused),
	CANCELLED("cancelled", R.string.state_abandoned),
}

/** There are novels in the catalogue too, which this does not look for. */
enum class FinderType(val apiName: String, @StringRes val titleResId: Int) {

	MANGA("manga", R.string.content_type_manga),
	MANHWA("manhwa", R.string.content_type_manhwa),
	MANHUA("manhua", R.string.content_type_manhua),
	WESTERN("oel", R.string.finder_type_western),
}

enum class FinderLength(val min: Int, val max: Int) {

	ANY(0, 0),
	SHORT(0, 30),
	MEDIUM(30, 100),
	LONG(100, 0),
}

enum class FinderSort(val apiName: String, @StringRes val titleResId: Int) {

	/** What is asked for the most first, and the rest of the order made here by [FinderRanking]. */
	BEST("popularity_asc", R.string.finder_sort_best),
	POPULAR("popularity_asc", R.string.popular),
	RATING("score_desc", R.string.by_rating),
	NEWEST("published_start_date_desc", R.string.newest),
	TRENDING("trending_30d", R.string.finder_sort_trending),
	SURPRISE("random", R.string.finder_sort_surprise),
}
