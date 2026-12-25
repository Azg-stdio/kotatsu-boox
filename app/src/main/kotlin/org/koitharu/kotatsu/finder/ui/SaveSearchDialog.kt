package org.koitharu.kotatsu.finder.ui

import android.content.Context
import android.text.InputFilter
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.dialog.setEditText
import org.koitharu.kotatsu.finder.domain.FinderQuery

private const val MAX_NAME_LENGTH = 60

/** One that has the same name is replaced, which is also how to change a saved search. */
fun showSaveSearchDialog(context: Context, viewModel: FinderViewModel, query: FinderQuery) {
	buildAlertDialog(context) {
		val input = setEditText(
			inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES,
			singleLine = true,
		)
		input.setHint(R.string.enter_name)
		input.filters += InputFilter.LengthFilter(MAX_NAME_LENGTH)
		setTitle(R.string.finder_save)
		setPositiveButton(R.string.save) { _, _ ->
			val name = input.text?.toString()?.trim()
			if (name.isNullOrEmpty()) {
				Toast.makeText(context, R.string.invalid_value_message, Toast.LENGTH_SHORT).show()
			} else {
				viewModel.save(name, query)
			}
		}
		setNegativeButton(android.R.string.cancel, null)
	}.show()
}
