package org.koitharu.kotatsu.finder.ui

import androidx.annotation.DrawableRes
import org.koitharu.kotatsu.finder.data.SavedSearch
import org.koitharu.kotatsu.finder.domain.FinderMatch
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.list.ui.model.ListModel

/** A title that was found. The [wanted] are named first among what it is about. */
data class FinderTitleModel(
	val title: FinderTitle,
	val match: FinderMatch?,
	val wanted: Set<FinderTheme>,
) : ListModel {

	override fun areItemsTheSame(other: ListModel): Boolean = other is FinderTitleModel && other.title.id == title.id
}

/** What there is to choose from before anything is searched for. */
sealed interface FinderShortcut : ListModel {

	@get:DrawableRes
	val icon: Int

	data class NewSearch(override val icon: Int) : FinderShortcut {

		override fun areItemsTheSame(other: ListModel): Boolean = other is NewSearch
	}

	data class Profile(override val icon: Int, val profile: FinderProfile) : FinderShortcut {

		override fun areItemsTheSame(other: ListModel): Boolean = other is Profile
	}

	data class Saved(override val icon: Int, val search: SavedSearch) : FinderShortcut {

		override fun areItemsTheSame(other: ListModel): Boolean = other is Saved && other.search.name == search.name
	}

	data class Preset(override val icon: Int, val titleResId: Int, val query: FinderQuery) : FinderShortcut {

		override fun areItemsTheSame(other: ListModel): Boolean = other is Preset && other.titleResId == titleResId
	}
}
