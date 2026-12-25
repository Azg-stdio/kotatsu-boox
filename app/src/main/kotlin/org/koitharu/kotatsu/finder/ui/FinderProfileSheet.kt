package org.koitharu.kotatsu.finder.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.activityViewModels
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.core.ui.sheet.BaseAdaptiveSheet
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.consume
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.databinding.SheetFinderProfileBinding
import org.koitharu.kotatsu.finder.domain.FinderProfile
import org.koitharu.kotatsu.finder.domain.FinderTheme

/** What the reader loves and what they avoid, for every search. */
@AndroidEntryPoint
class FinderProfileSheet : BaseAdaptiveSheet<SheetFinderProfileBinding>(), ChipsView.OnChipClickListener {

	private val viewModel by activityViewModels<FinderViewModel>()

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): SheetFinderProfileBinding {
		return SheetFinderProfileBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: SheetFinderProfileBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		// Dragging it open is slow to follow on e-ink
		setExpanded(isExpanded = true, isLocked = false)
		binding.chipsGenres.onChipClickListener = this
		binding.chipsThemes.onChipClickListener = this
		binding.chipsDemographics.onChipClickListener = this
		viewModel.profile.observe(viewLifecycleOwner, ::onProfileChanged)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		viewBinding?.scrollView?.updatePadding(
			bottom = insets.getInsets(typeMask).bottom,
		)
		return insets.consume(v, typeMask, bottom = true)
	}

	override fun onChipClick(chip: Chip, data: Any?) {
		viewModel.toggleTaste(data as? FinderTheme ?: return)
	}

	private fun onProfileChanged(profile: FinderProfile) {
		val binding = viewBinding ?: return
		fun chips(group: FinderTheme.Group) =
			themeChips(binding.root.context, FinderTheme.of(group), profile.loved, profile.avoided)

		binding.chipsGenres.setChips(chips(FinderTheme.Group.GENRE))
		binding.chipsThemes.setChips(chips(FinderTheme.Group.THEME))
		binding.chipsDemographics.setChips(chips(FinderTheme.Group.DEMOGRAPHIC))
	}
}
