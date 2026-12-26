package org.koitharu.kotatsu.privatespace.ui

import android.app.Activity
import android.text.InputType
import android.widget.Toast
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.dialog.setEditText
import org.koitharu.kotatsu.privatespace.domain.PrivateSpace

/** Opening and closing the private space, and its PIN. */
object PrivateSpaceDialogs {

	private const val MIN_PIN_LENGTH = 4
	private const val PIN_INPUT = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD

	fun show(activity: Activity, privateSpace: PrivateSpace) {
		if (privateSpace.isOpen.value) {
			showOpen(activity, privateSpace)
		} else {
			showClosed(activity, privateSpace)
		}
	}

	private fun showClosed(activity: Activity, privateSpace: PrivateSpace) {
		buildAlertDialog(activity) {
			setIcon(R.drawable.ic_lock)
			setTitle(R.string.private_space)
			setMessage(R.string.private_space_summary)
			val pin = if (privateSpace.hasPin) setEditText(PIN_INPUT, singleLine = true) else null
			pin?.setHint(R.string.private_space_pin)
			setNegativeButton(android.R.string.cancel, null)
			setPositiveButton(R.string.private_space_open) { _, _ ->
				if (privateSpace.open(pin?.text?.toString())) {
					PrivateSpaceActivityCallbacks.restart(activity)
				} else {
					Toast.makeText(activity, R.string.private_space_wrong_pin, Toast.LENGTH_SHORT).show()
				}
			}
		}.show()
	}

	private fun showOpen(activity: Activity, privateSpace: PrivateSpace) {
		val hasPin = privateSpace.hasPin
		val items = listOfNotNull(
			R.string.private_space_close,
			if (hasPin) R.string.private_space_change_pin else R.string.private_space_set_pin,
			if (hasPin) R.string.private_space_remove_pin else null,
		)
		buildAlertDialog(activity) {
			setIcon(R.drawable.ic_lock)
			setTitle(R.string.private_space_is_open)
			setItems(items.map { activity.getString(it) }.toTypedArray()) { _, which ->
				when (items[which]) {
					R.string.private_space_close -> {
						privateSpace.close()
						PrivateSpaceActivityCallbacks.restart(activity)
					}

					R.string.private_space_remove_pin -> {
						privateSpace.setPin(null)
						Toast.makeText(activity, R.string.private_space_pin_removed, Toast.LENGTH_SHORT).show()
					}

					else -> askNewPin(activity, privateSpace)
				}
			}
			setNegativeButton(android.R.string.cancel, null)
		}.show()
	}

	private fun askNewPin(activity: Activity, privateSpace: PrivateSpace) {
		buildAlertDialog(activity) {
			setIcon(R.drawable.ic_lock)
			setTitle(R.string.private_space_set_pin)
			setMessage(R.string.private_space_pin_summary)
			val pin = setEditText(PIN_INPUT, singleLine = true)
			pin.setHint(R.string.private_space_pin)
			setNegativeButton(android.R.string.cancel, null)
			setPositiveButton(android.R.string.ok) { _, _ ->
				val value = pin.text?.toString().orEmpty()
				if (value.length >= MIN_PIN_LENGTH) {
					privateSpace.setPin(value)
					Toast.makeText(activity, R.string.private_space_pin_set, Toast.LENGTH_SHORT).show()
				} else {
					Toast.makeText(activity, R.string.private_space_pin_too_short, Toast.LENGTH_SHORT).show()
				}
			}
		}.show()
	}
}
