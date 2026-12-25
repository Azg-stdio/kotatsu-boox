package org.koitharu.kotatsu.finder.ui

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.widget.SearchView
import androidx.core.view.MenuProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.exceptions.resolve.SnackbarErrorObserver
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.BaseActivity
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.list.PaginationScrollListener
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.consumeAllSystemBarsInsets
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.core.util.ext.systemBarsInsets
import org.koitharu.kotatsu.databinding.ActivityFinderBinding
import org.koitharu.kotatsu.finder.data.MangaBakaCatalogue
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.search.domain.SearchKind

/** Looks for something to read by what it is about, in a catalogue and then in the sources of the reader. */
@AndroidEntryPoint
class FinderActivity :
	BaseActivity<ActivityFinderBinding>(),
	FinderListener,
	ChipsView.OnChipClickListener,
	ChipsView.OnChipCloseClickListener,
	PaginationScrollListener.Callback {

	private val viewModel by viewModels<FinderViewModel>()

	private val backCallback = object : OnBackPressedCallback(false) {

		override fun handleOnBackPressed() {
			viewModel.goBack()
		}
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(ActivityFinderBinding.inflate(layoutInflater))
		setDisplayHomeAsUp(isEnabled = true, showUpAsClose = false)
		onBackPressedDispatcher.addCallback(this, backCallback)

		val adapter = FinderAdapter(this)
		viewBinding.recyclerView.adapter = adapter
		viewBinding.recyclerView.setHasFixedSize(true)
		viewBinding.recyclerView.addOnScrollListener(PaginationScrollListener(offset = 4, callback = this))
		viewBinding.chipsQuery.onChipClickListener = this
		viewBinding.chipsQuery.onChipCloseClickListener = this

		val menuProvider = FinderMenuProvider()
		addMenuProvider(menuProvider)
		viewModel.query.observe(this) { query ->
			backCallback.isEnabled = viewModel.canGoBack(query)
			onQueryChanged(query)
			invalidateOptionsMenu()
		}
		viewModel.content.observe(this, adapter)
		combine(viewModel.query, viewModel.isBusy, ::Pair).observe(this) { (query, isBusy) ->
			// The catalogue has to be credited where its data is, so the only thing in its place is what goes on right now
			supportActionBar?.setSubtitle(
				if (isBusy && query?.isReadableOnly != false) R.string.finder_looking else R.string.finder_credit,
			)
		}
		viewModel.onError.observeEvent(this, SnackbarErrorObserver(viewBinding.recyclerView, null))
		viewModel.onOpenManga.observeEvent(this) { router.openDetails(it) }
		viewModel.onSearchByName.observeEvent(this) {
			Toast.makeText(this, R.string.finder_not_found, Toast.LENGTH_LONG).show()
			router.openSearch(it, SearchKind.SIMPLE)
		}
	}

	override fun onRestart() {
		super.onRestart()
		viewModel.checkSources()
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val barsInsets = insets.systemBarsInsets
		viewBinding.appbar.updatePadding(
			top = barsInsets.top,
			left = barsInsets.left,
			right = barsInsets.right,
		)
		// What the headers count on to be in line with the rest
		val spacing = resources.getDimensionPixelOffset(R.dimen.list_spacing_normal)
		viewBinding.recyclerView.setPadding(
			barsInsets.left + spacing,
			0,
			barsInsets.right + spacing,
			barsInsets.bottom,
		)
		return insets.consumeAllSystemBarsInsets()
	}

	private fun onQueryChanged(query: FinderQuery?) {
		viewBinding.scrollViewChips.isVisible = query != null
		viewBinding.recyclerView.scrollToPosition(0)
		if (query == null) {
			return
		}
		viewBinding.scrollViewChips.scrollTo(0, 0)
		viewBinding.chipsQuery.setChips(
			listOf(
				ChipsView.ChipModel(
					titleResId = R.string.finder_filters,
					icon = R.drawable.ic_filter_menu,
				),
			) + query.toLabels(this).map { label ->
				ChipsView.ChipModel(
					title = label.text,
					isCloseable = true,
					data = label.without,
				)
			},
		)
	}

	override fun onChipClick(chip: Chip, data: Any?) = showFilters()

	override fun onChipCloseClick(chip: Chip, data: Any?) {
		viewModel.search(data as? FinderQuery ?: return)
	}

	override fun onScrolledToEnd() = viewModel.onEndReached()

	override fun onTitleClick(item: FinderTitleModel) = viewModel.open(item)

	override fun onShortcutClick(item: FinderShortcut) = when (item) {
		is FinderShortcut.NewSearch -> showFilters()
		is FinderShortcut.Profile -> router.showFinderProfileSheet()
		is FinderShortcut.Preset -> viewModel.search(item.query)
		is FinderShortcut.Saved -> viewModel.search(item.search.query)
	}

	override fun onDeleteClick(item: FinderShortcut.Saved) {
		buildAlertDialog(this) {
			setMessage(getString(R.string.finder_delete_confirm, item.search.name))
			setPositiveButton(R.string.delete) { _, _ -> viewModel.deleteSaved(item.search.name) }
			setNegativeButton(android.R.string.cancel, null)
		}.show()
	}

	override fun onRetryClick(error: Throwable) = viewModel.loadMore()

	override fun onFooterButtonClick() = viewModel.loadMore()

	override fun onEmptyActionClick() {
		val state = viewModel.content.value.firstOrNull() as? EmptyState
		when (state?.actionStringRes) {
			R.string.finder_show_anyway -> viewModel.showUnreadable()
			R.string.catalog -> router.openSourcesCatalog()
			else -> showFilters()
		}
	}

	private fun showFilters() {
		viewModel.editFilters()
		router.showFinderFilterSheet()
	}

	private inner class FinderMenuProvider : MenuProvider, SearchView.OnQueryTextListener {

		private var searchItem: MenuItem? = null

		override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
			menuInflater.inflate(R.menu.opt_finder, menu)
			searchItem = menu.findItem(R.id.action_search).also { item ->
				val searchView = item.actionView as SearchView
				searchView.setIconifiedByDefault(false)
				searchView.queryHint = getString(R.string.finder_search_hint)
				searchView.setOnQueryTextListener(this)
			}
		}

		override fun onPrepareMenu(menu: Menu) {
			menu.findItem(R.id.action_save)?.isVisible = viewModel.query.value != null
		}

		override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
			when (menuItem.itemId) {
				R.id.action_save -> viewModel.query.value?.let { showSaveSearchDialog(this@FinderActivity, viewModel, it) }
				R.id.action_profile -> router.showFinderProfileSheet()
				R.id.action_content_filters -> router.showContentFilterSheet()
				R.id.action_about -> router.openExternalBrowser(MangaBakaCatalogue.WEBSITE)
				else -> return false
			}
			return true
		}

		override fun onQueryTextSubmit(query: String?): Boolean {
			if (query.isNullOrBlank()) {
				return false
			}
			searchItem?.collapseActionView()
			viewModel.searchText(query)
			return true
		}

		override fun onQueryTextChange(newText: String?): Boolean = false
	}
}
