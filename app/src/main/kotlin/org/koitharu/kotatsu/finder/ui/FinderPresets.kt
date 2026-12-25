package org.koitharu.kotatsu.finder.ui

import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.finder.domain.FinderLength
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderSort
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.RomanceLevel

/** A few searches to show what this can do, for any reader. Their own ones are theirs to save. */
object FinderPresets {

	private val all = listOf(
		R.string.finder_preset_pays_off to FinderQuery(romance = RomanceLevel.PAYS_OFF),
		R.string.finder_preset_adult_adventure to FinderQuery(
			romance = RomanceLevel.PAYS_OFF,
			isAdultCast = true,
			wanted = setOf(FinderTheme.ISEKAI, FinderTheme.ADVENTURE),
			isAnyEnough = true,
		),
		R.string.finder_preset_finished to FinderQuery(
			romance = RomanceLevel.PAYS_OFF,
			statuses = setOf(FinderStatus.COMPLETED),
			minRating = 80,
		),
		R.string.finder_preset_girls_love to FinderQuery(
			romance = RomanceLevel.PAYS_OFF,
			wanted = setOf(FinderTheme.GIRLS_LOVE),
		),
		R.string.finder_preset_boys_love to FinderQuery(
			romance = RomanceLevel.PAYS_OFF,
			wanted = setOf(FinderTheme.BOYS_LOVE),
		),
		R.string.finder_theme_gender_bender to FinderQuery(wanted = setOf(FinderTheme.GENDER_BENDER)),
		R.string.finder_preset_short to FinderQuery(
			statuses = setOf(FinderStatus.COMPLETED),
			length = FinderLength.SHORT,
			minRating = 80,
		),
		R.string.finder_preset_surprise to FinderQuery(minRating = 70, sort = FinderSort.SURPRISE),
	)

	/** Without the ones about something the reader avoids. */
	fun get(profile: FinderProfile): List<FinderShortcut.Preset> = all.mapNotNull { (titleResId, query) ->
		if (query.wanted.any { it in profile.avoided }) {
			null
		} else {
			FinderShortcut.Preset(R.drawable.ic_suggestion, titleResId, query.with(profile))
		}
	}
}
