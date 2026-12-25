package org.koitharu.kotatsu.finder.ui

import android.content.Context
import android.text.SpannedString
import android.text.style.StrikethroughSpan
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.finder.domain.FinderLength
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderSort
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.RomanceLevel

/** @property without the same search but for this */
class FinderLabel(val text: String, val without: FinderQuery)

/** Everything a search asks for, in words. */
fun FinderQuery.toLabels(context: Context): List<FinderLabel> = buildList {
	fun add(text: String, without: FinderQuery) = add(FinderLabel(text, without))

	if (text.isNotBlank()) {
		add("“${text.trim()}”", copy(text = ""))
	}
	if (romance != RomanceLevel.ANY) {
		add(
			context.getString(
				R.string.inline_preference_pattern,
				context.getString(FinderTheme.ROMANCE.titleResId),
				context.getString(romance.titleResId).lowercase(),
			),
			copy(romance = RomanceLevel.ANY),
		)
	}
	if (isAdultCast) {
		add(context.getString(R.string.finder_adult_cast), copy(isAdultCast = false))
	}
	wanted.sorted().forEach { add(context.getString(it.titleResId), copy(wanted = wanted - it)) }
	statuses.sorted().forEach { add(context.getString(it.titleResId), copy(statuses = statuses - it)) }
	types.sorted().forEach { add(context.getString(it.titleResId), copy(types = types - it)) }
	if (length != FinderLength.ANY) {
		add(length.getTitle(context), copy(length = FinderLength.ANY))
	}
	if (minRating > 0) {
		add(getRatingTitle(context, minRating), copy(minRating = 0))
	}
	if (minYear > 0) {
		add(context.getString(R.string.finder_year_from, minYear), copy(minYear = 0))
	}
	if (isExplicitIncluded) {
		add(context.getString(R.string.finder_explicit), copy(isExplicitIncluded = false))
	}
	if (sort != FinderSort.BEST) {
		add(context.getString(sort.titleResId), copy(sort = FinderSort.BEST))
	}
	unwanted.sorted().forEach {
		add(context.getString(R.string.finder_not, context.getString(it.titleResId)), copy(unwanted = unwanted - it))
	}
}

fun FinderQuery.getSummary(context: Context): String = toLabels(context).joinToString(" · ") { it.text }

fun FinderProfile.getSummary(context: Context): String {
	fun Set<FinderTheme>.names() = sorted().joinToString { context.getString(it.titleResId) }

	return listOfNotNull(
		if (loved.isEmpty()) null else context.getString(R.string.finder_profile_loved, loved.names()),
		if (avoided.isEmpty()) null else context.getString(R.string.finder_profile_avoided, avoided.names()),
	).joinToString(" · ").ifEmpty { context.getString(R.string.finder_profile_empty) }
}

fun FinderLength.getTitle(context: Context): String = when {
	min > 0 && max > 0 -> context.getString(R.string.finder_length_between, min, max)
	max > 0 -> context.getString(R.string.finder_length_up_to, max)
	min > 0 -> context.getString(R.string.finder_length_from, min)
	else -> context.getString(R.string.any)
}

/** Out of ten, as nearly everywhere else. */
fun getRatingTitle(context: Context, rating: Int): String = context.getString(R.string.finder_rating_from, rating / 10)

/**
 * A chip for each of [themes]. The [unwanted] are struck through, which can be told apart from the rest without a colour.
 */
fun themeChips(
	context: Context,
	themes: List<FinderTheme>,
	wanted: Set<FinderTheme>,
	unwanted: Set<FinderTheme>,
): List<ChipsView.ChipModel> = themes.map { theme ->
	val title = context.getString(theme.titleResId)
	val isUnwanted = theme in unwanted
	ChipsView.ChipModel(
		title = if (isUnwanted) title.struckThrough() else title,
		icon = if (isUnwanted) R.drawable.ic_text_close else 0,
		isChecked = theme in wanted,
		data = theme,
	)
}

private fun String.struckThrough(): SpannedString = buildSpannedString {
	inSpans(StrikethroughSpan()) { append(this@struckThrough) }
}
