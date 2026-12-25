package org.koitharu.kotatsu.finder.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.activityViewModels
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.update
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.sheet.BaseAdaptiveSheet
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.consume
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.databinding.SheetFinderFilterBinding
import org.koitharu.kotatsu.finder.domain.FinderLength
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderSort
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.FinderType
import org.koitharu.kotatsu.finder.domain.RomanceLevel

/** Everything to find a title by. Nothing is searched for until it is asked to, as a search takes a while. */
@AndroidEntryPoint
class FinderFilterSheet : BaseAdaptiveSheet<SheetFinderFilterBinding>(),
	ChipsView.OnChipClickListener,
	CompoundButton.OnCheckedChangeListener,
	View.OnClickListener {

	private val viewModel by activityViewModels<FinderViewModel>()

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): SheetFinderFilterBinding {
		return SheetFinderFilterBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: SheetFinderFilterBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		// The buttons are at the end of it, and dragging it up there is slow to follow on e-ink
		setExpanded(isExpanded = true, isLocked = false)
		with(binding) {
			arrayOf(
				chipsRomance, chipsGenres, chipsThemes, chipsDemographics, chipsStatus, chipsType, chipsLength, chipsRating,
				chipsYear, chipsSort,
			).forEach { it.onChipClickListener = this@FinderFilterSheet }
			arrayOf(buttonReset, buttonSave, buttonShow).forEach { it.setOnClickListener(this@FinderFilterSheet) }
			switchExplicit.isVisible = viewModel.isExplicitAvailable
		}
		viewModel.draft.observe(viewLifecycleOwner, ::onQueryChanged)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		viewBinding?.layoutBottom?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
			bottomMargin = insets.getInsets(typeMask).bottom
		}
		return insets.consume(v, typeMask, bottom = true)
	}

	override fun onClick(v: View) {
		when (v.id) {
			R.id.button_reset -> viewModel.resetDraft()
			R.id.button_save -> showSaveSearchDialog(v.context, viewModel, viewModel.draft.value)
			R.id.button_show -> {
				viewModel.searchDraft()
				dismiss()
			}
		}
	}

	override fun onChipClick(chip: Chip, data: Any?) = viewModel.draft.update { query ->
		when (data) {
			is FinderTheme -> query.toggle(data)
			is RomanceLevel -> query.copy(romance = data)
			is FinderStatus -> query.copy(statuses = query.statuses.toggle(data))
			is FinderType -> query.copy(types = query.types.toggle(data))
			is FinderLength -> query.copy(length = data)
			is FinderSort -> query.copy(sort = data)
			is MinRating -> query.copy(minRating = data.value)
			is MinYear -> query.copy(minYear = data.value)
			else -> query
		}
	}

	override fun onCheckedChanged(buttonView: CompoundButton, isChecked: Boolean) = viewModel.draft.update { query ->
		when (buttonView.id) {
			R.id.switch_adult_cast -> query.copy(isAdultCast = isChecked)
			R.id.switch_any -> query.copy(isAnyEnough = isChecked)
			R.id.switch_readable -> query.copy(isReadableOnly = isChecked)
			R.id.switch_explicit -> query.copy(isExplicitIncluded = isChecked)
			else -> query
		}
	}

	private fun onQueryChanged(query: FinderQuery) {
		viewBinding?.show(query)
	}

	private fun SheetFinderFilterBinding.show(query: FinderQuery) {
		val context = root.context
		fun themes(group: FinderTheme.Group) = themeChips(context, FinderTheme.of(group), query.wanted, query.unwanted)

		chipsRomance.setChips(chips(RomanceLevel.entries, setOf(query.romance)) { getString(it.titleResId) })
		textViewRomance.setText(query.romance.summaryResId)
		chipsGenres.setChips(themes(FinderTheme.Group.GENRE))
		chipsThemes.setChips(themes(FinderTheme.Group.THEME))
		chipsDemographics.setChips(themes(FinderTheme.Group.DEMOGRAPHIC))
		chipsStatus.setChips(chips(FinderStatus.entries, query.statuses) { getString(it.titleResId) })
		chipsType.setChips(chips(FinderType.entries, query.types) { getString(it.titleResId) })
		chipsLength.setChips(chips(FinderLength.entries, setOf(query.length)) { it.getTitle(context) })
		chipsRating.setChips(
			chips(RATINGS, setOf(MinRating(query.minRating))) {
				if (it.value == 0) getString(R.string.any) else getRatingTitle(context, it.value)
			},
		)
		chipsYear.setChips(
			chips(YEARS, setOf(MinYear(query.minYear))) {
				if (it.value == 0) getString(R.string.any) else getString(R.string.finder_year_from, it.value)
			},
		)
		chipsSort.setChips(chips(FinderSort.entries, setOf(query.sort)) { getString(it.titleResId) })
		switchAdultCast.setCheckedSilently(query.isAdultCast)
		switchAny.setCheckedSilently(query.isAnyEnough)
		switchReadable.setCheckedSilently(query.isReadableOnly)
		switchExplicit.setCheckedSilently(query.isExplicitIncluded)
	}

	private inline fun <T> chips(items: List<T>, picked: Set<T>, title: (T) -> String) = items.map { item ->
		ChipsView.ChipModel(
			title = title(item),
			isChecked = item in picked,
			data = item,
		)
	}

	private fun CompoundButton.setCheckedSilently(value: Boolean) {
		setOnCheckedChangeListener(null)
		isChecked = value
		setOnCheckedChangeListener(this@FinderFilterSheet)
	}

	private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

	private data class MinRating(val value: Int)

	private data class MinYear(val value: Int)

	private companion object {

		val RATINGS = listOf(0, 60, 70, 80).map(::MinRating)
		val YEARS = listOf(0, 2000, 2010, 2015, 2020).map(::MinYear)
	}
}
