package org.koitharu.kotatsu.finder.ui

import android.content.Context
import android.view.View
import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.UnknownMangaSource
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.ui.BaseListAdapter
import org.koitharu.kotatsu.core.util.ext.getDisplayName
import org.koitharu.kotatsu.core.util.ext.textAndVisible
import org.koitharu.kotatsu.core.util.ext.toLocale
import org.koitharu.kotatsu.databinding.ItemFinderShortcutBinding
import org.koitharu.kotatsu.databinding.ItemFinderTitleBinding
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.list.ui.adapter.ListItemType
import org.koitharu.kotatsu.list.ui.adapter.ListStateHolderListener
import org.koitharu.kotatsu.list.ui.adapter.buttonFooterAD
import org.koitharu.kotatsu.list.ui.adapter.emptyStateListAD
import org.koitharu.kotatsu.list.ui.adapter.errorFooterAD
import org.koitharu.kotatsu.list.ui.adapter.errorStateListAD
import org.koitharu.kotatsu.list.ui.adapter.listHeaderAD
import org.koitharu.kotatsu.list.ui.adapter.loadingFooterAD
import org.koitharu.kotatsu.list.ui.adapter.loadingStateAD
import org.koitharu.kotatsu.list.ui.model.ListModel
import java.util.Locale

interface FinderListener : ListStateHolderListener {

	fun onTitleClick(item: FinderTitleModel)

	fun onShortcutClick(item: FinderShortcut)

	fun onDeleteClick(item: FinderShortcut.Saved)
}

class FinderAdapter(listener: FinderListener) : BaseListAdapter<ListModel>() {

	init {
		addDelegate(ListItemType.MANGA_LIST_DETAILED, finderTitleAD(listener))
		addDelegate(ListItemType.NAV_ITEM, finderShortcutAD(listener))
		addDelegate(ListItemType.HEADER, listHeaderAD(null))
		addDelegate(ListItemType.STATE_LOADING, loadingStateAD())
		addDelegate(ListItemType.STATE_ERROR, errorStateListAD(listener))
		addDelegate(ListItemType.STATE_EMPTY, emptyStateListAD(listener))
		addDelegate(ListItemType.FOOTER_LOADING, loadingFooterAD())
		addDelegate(ListItemType.FOOTER_ERROR, errorFooterAD(listener))
		addDelegate(ListItemType.FOOTER_BUTTON, buttonFooterAD(listener))
	}
}

private const val MAX_THEMES = 6
private val SPACES_REGEX = Regex("\\s+")

private fun finderTitleAD(
	listener: FinderListener,
) = adapterDelegateViewBinding<FinderTitleModel, ListModel, ItemFinderTitleBinding>(
	{ inflater, parent -> ItemFinderTitleBinding.inflate(inflater, parent, false) },
) {

	binding.root.setOnClickListener { listener.onTitleClick(item) }

	bind {
		binding.imageViewCover.setImageAsync(item.title.coverUrl, UnknownMangaSource)
		binding.textViewTitle.text = item.title.title
		binding.textViewFacts.textAndVisible = item.getFacts(context)
		binding.textViewSource.text = item.getSourceSummary(context)
		binding.textViewThemes.textAndVisible = item.getThemes(context)
		binding.textViewDescription.textAndVisible = item.title.description?.replace(SPACES_REGEX, " ")
	}
}

private fun FinderTitleModel.getFacts(context: Context): String = listOfNotNull(
	title.type?.let { context.getString(it.titleResId) },
	title.year.takeIf { it > 0 }?.toString(),
	title.status?.let { context.getString(it.titleResId) },
	title.rating.takeIf { it > 0f }?.let { "★ " + String.format(Locale.getDefault(), "%.1f", it / 10f) },
	// Said along with what the source has of them
	title.chapters.takeIf { it > 0 && match == null }?.let { context.getString(R.string.finder_chapters_total, it) },
).joinToString(" · ")

private fun FinderTitleModel.getSourceSummary(context: Context): String {
	if (match == null) {
		return context.getString(R.string.finder_tap_to_look)
	}
	return listOfNotNull(
		match.language?.toLocale()?.getDisplayName(context) ?: context.getString(R.string.finder_language_unknown),
		if (title.chapters > match.chapters) {
			context.getString(R.string.finder_chapters_of, match.chapters, title.chapters)
		} else {
			// Sources count extras too, so there can be more of them than there should be
			context.resources.getQuantityString(R.plurals.chapters, match.chapters, match.chapters)
		},
		match.manga.source.getTitle(context),
	).joinToString(" · ")
}

/** Only what it is generally about, and what was asked for: the rest could give away how it goes. */
private fun FinderTitleModel.getThemes(context: Context): String = FinderTheme.entries
	.filter { it in wanted || it.group != FinderTheme.Group.THEME }
	.filter { title.isAbout(it) }
	.sortedByDescending { it in wanted }
	.take(MAX_THEMES)
	.joinToString { context.getString(it.titleResId) }

private fun finderShortcutAD(
	listener: FinderListener,
) = adapterDelegateViewBinding<FinderShortcut, ListModel, ItemFinderShortcutBinding>(
	{ inflater, parent -> ItemFinderShortcutBinding.inflate(inflater, parent, false) },
) {

	val clickListener = View.OnClickListener { v ->
		val saved = item as? FinderShortcut.Saved
		if (v.id == R.id.button_delete && saved != null) {
			listener.onDeleteClick(saved)
		} else {
			listener.onShortcutClick(item)
		}
	}
	binding.root.setOnClickListener(clickListener)
	binding.buttonDelete.setOnClickListener(clickListener)

	bind {
		binding.imageViewIcon.setImageResource(item.icon)
		binding.buttonDelete.isVisible = item is FinderShortcut.Saved
		when (val shortcut = item) {
			is FinderShortcut.NewSearch -> {
				binding.textViewTitle.setText(R.string.finder_new_search)
				binding.textViewSubtitle.setText(R.string.finder_new_search_summary)
			}

			is FinderShortcut.Profile -> {
				binding.textViewTitle.setText(R.string.finder_profile)
				binding.textViewSubtitle.text = shortcut.profile.getSummary(context)
			}

			is FinderShortcut.Saved -> {
				binding.textViewTitle.text = shortcut.search.name
				binding.textViewSubtitle.text = shortcut.search.query.getSummary(context)
			}

			is FinderShortcut.Preset -> {
				binding.textViewTitle.setText(shortcut.titleResId)
				binding.textViewSubtitle.text = shortcut.query.getSummary(context)
			}
		}
	}
}
