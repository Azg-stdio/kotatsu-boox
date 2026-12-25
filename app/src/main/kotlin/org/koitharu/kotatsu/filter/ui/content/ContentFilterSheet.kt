package org.koitharu.kotatsu.filter.ui.content

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.viewModels
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.ContentFilter
import org.koitharu.kotatsu.core.ui.sheet.BaseAdaptiveSheet
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.consume
import org.koitharu.kotatsu.core.util.ext.getDisplayName
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.toLocale
import org.koitharu.kotatsu.databinding.SheetContentFilterBinding

/** What to show at all, in every source and in search. The filter of a source is about that one source. */
@AndroidEntryPoint
class ContentFilterSheet : BaseAdaptiveSheet<SheetContentFilterBinding>(),
	ChipsView.OnChipClickListener,
	CompoundButton.OnCheckedChangeListener {

	private val viewModel by viewModels<ContentFilterViewModel>()

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): SheetContentFilterBinding {
		return SheetContentFilterBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: SheetContentFilterBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		binding.chipsLanguages.onChipClickListener = this
		viewModel.filter.observe(viewLifecycleOwner, ::onFilterChanged)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		viewBinding?.scrollView?.updatePadding(
			bottom = insets.getInsets(typeMask).bottom,
		)
		return insets.consume(v, typeMask, bottom = true)
	}

	override fun onChipClick(chip: Chip, data: Any?) {
		viewModel.setLanguagePicked(data as? String ?: return, !chip.isChecked)
	}

	override fun onCheckedChanged(buttonView: CompoundButton, isChecked: Boolean) {
		when (buttonView.id) {
			R.id.switch_adult -> viewModel.setAdultBlocked(isChecked)
			R.id.switch_empty -> viewModel.setEmptyHidden(isChecked)
		}
	}

	private fun onFilterChanged(value: ContentFilter) {
		val binding = viewBinding ?: return
		binding.switchAdult.setCheckedSilently(value.isAdultBlocked)
		binding.switchEmpty.setCheckedSilently(value.isEmptyHidden)
		val context = binding.root.context
		binding.chipsLanguages.setChips(
			viewModel.languages.map { language ->
				val name = language.toLocale().getDisplayName(context)
				val position = value.languages.indexOf(language)
				ChipsView.ChipModel(
					title = if (position >= 0) getString(R.string.numbered_item_pattern, position + 1, name) else name,
					isChecked = position >= 0,
					data = language,
				)
			},
		)
	}

	private fun CompoundButton.setCheckedSilently(value: Boolean) {
		setOnCheckedChangeListener(null)
		isChecked = value
		setOnCheckedChangeListener(this@ContentFilterSheet)
	}
}
