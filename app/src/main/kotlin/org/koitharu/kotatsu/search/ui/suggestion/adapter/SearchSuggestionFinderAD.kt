package org.koitharu.kotatsu.search.ui.suggestion.adapter

import androidx.core.view.isVisible
import androidx.core.view.updatePaddingRelative
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.util.ext.getThemeDimensionPixelOffset
import org.koitharu.kotatsu.databinding.ItemFinderShortcutBinding
import org.koitharu.kotatsu.finder.ui.getSummary
import org.koitharu.kotatsu.search.ui.suggestion.SearchSuggestionListener
import org.koitharu.kotatsu.search.ui.suggestion.model.SearchSuggestionItem
import androidx.appcompat.R as appcompatR

fun searchSuggestionFinderAD(
	listener: SearchSuggestionListener,
) = adapterDelegateViewBinding<SearchSuggestionItem.Finder, SearchSuggestionItem, ItemFinderShortcutBinding>(
	{ inflater, parent -> ItemFinderShortcutBinding.inflate(inflater, parent, false) },
) {

	binding.root.setOnClickListener {
		listener.onFinderClick(item.query)
	}
	binding.imageViewIcon.setImageResource(R.drawable.ic_filter_menu)
	binding.buttonDelete.isVisible = false
	// In line with the other suggestions, as this list has no padding of its own
	binding.root.updatePaddingRelative(
		start = context.getThemeDimensionPixelOffset(appcompatR.attr.listPreferredItemPaddingStart),
	)

	bind {
		binding.textViewTitle.setText(R.string.finder)
		binding.textViewSubtitle.text = item.query?.let {
			context.getString(R.string.finder_for, it.getSummary(context))
		} ?: context.getString(R.string.finder_summary)
	}
}
