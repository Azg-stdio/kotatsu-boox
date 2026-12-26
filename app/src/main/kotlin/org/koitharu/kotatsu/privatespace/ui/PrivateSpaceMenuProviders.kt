package org.koitharu.kotatsu.privatespace.ui

import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.MenuProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.search.SearchBar
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.privatespace.domain.PrivateSpace

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PrivateSpaceEntryPoint {

	val privateSpace: PrivateSpace
}

private val AppCompatActivity.privateSpace: PrivateSpace
	get() = EntryPointAccessors.fromApplication<PrivateSpaceEntryPoint>(applicationContext).privateSpace

/**
 * The entry of the main screen that opens and closes the private space. While it is open, it stays in sight as a lock,
 * and the search field says so, so that the reader always knows which side they are on.
 */
class PrivateSpaceMenuProvider(
	private val activity: AppCompatActivity,
	private val searchBar: SearchBar?,
) : MenuProvider {

	private val privateSpace = activity.privateSpace

	init {
		if (privateSpace.isOpen.value) {
			searchBar?.hint = activity.getString(R.string.private_space_search_hint)
		}
	}

	override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
		menuInflater.inflate(R.menu.opt_private_space, menu)
	}

	override fun onPrepareMenu(menu: Menu) {
		val item = menu.findItem(R.id.action_private_space) ?: return
		val isOpen = privateSpace.isOpen.value
		item.setShowAsAction(if (isOpen) MenuItem.SHOW_AS_ACTION_IF_ROOM else MenuItem.SHOW_AS_ACTION_NEVER)
		item.setTitle(if (isOpen) R.string.private_space_is_open else R.string.private_space)
	}

	override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
		if (menuItem.itemId != R.id.action_private_space) {
			return false
		}
		PrivateSpaceDialogs.show(activity, privateSpace)
		return true
	}
}

/** Moves the title of a details screen into the private space or out of it. */
class PrivateMangaMenuProvider(
	private val activity: AppCompatActivity,
	private val mangaId: () -> Long?,
) : MenuProvider {

	private val privateSpace = activity.privateSpace

	override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
		menuInflater.inflate(R.menu.opt_private_manga, menu)
	}

	override fun onPrepareMenu(menu: Menu) {
		val item = menu.findItem(R.id.action_private_manga) ?: return
		val id = mangaId()
		item.isVisible = id != null
		if (id != null) {
			item.setTitle(
				if (privateSpace.isPrivateNow(id)) R.string.private_space_move_out else R.string.private_space_move_in,
			)
		}
	}

	override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
		if (menuItem.itemId != R.id.action_private_manga) {
			return false
		}
		val id = mangaId() ?: return true
		activity.lifecycleScope.launch {
			val moveIn = !privateSpace.isPrivate(id)
			if (moveIn) privateSpace.moveIn(id) else privateSpace.moveOut(id)
			Toast.makeText(
				activity,
				if (moveIn) R.string.private_space_moved_in else R.string.private_space_moved_out,
				Toast.LENGTH_SHORT,
			).show()
			activity.invalidateOptionsMenu()
		}
		return true
	}
}
