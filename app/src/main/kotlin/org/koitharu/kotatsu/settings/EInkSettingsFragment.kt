package org.koitharu.kotatsu.settings

import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.ListPreference
import androidx.preference.Preference
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.eink.EInkContrast
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.EInkFlashColor
import org.koitharu.kotatsu.core.ui.BasePreferenceFragment
import org.koitharu.kotatsu.core.ui.util.ActivityRecreationHandle
import org.koitharu.kotatsu.core.util.ext.getQuantityStringSafe
import org.koitharu.kotatsu.core.util.ext.postDelayed
import org.koitharu.kotatsu.core.util.ext.setDefaultValueCompat
import org.koitharu.kotatsu.parsers.util.names
import org.koitharu.kotatsu.settings.utils.SliderPreference

@AndroidEntryPoint
class EInkSettingsFragment :
	BasePreferenceFragment(R.string.e_ink),
	SharedPreferences.OnSharedPreferenceChangeListener {

	@Inject
	lateinit var activityRecreationHandle: ActivityRecreationHandle

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		addPreferencesFromResource(R.xml.pref_reader_eink)
		findPreference<SliderPreference>(AppSettings.KEY_EINK_FLASH_DURATION)?.summaryProvider =
			FlashDurationSummaryProvider
		findPreference<SliderPreference>(AppSettings.KEY_EINK_FLASH_EVERY)?.summaryProvider =
			FlashEverySummaryProvider
		findPreference<ListPreference>(AppSettings.KEY_EINK_FLASH_COLOR)?.run {
			entries = arrayOf(
				getString(R.string.color_white),
				getString(R.string.color_black),
			)
			entryValues = EInkFlashColor.entries.names()
			setDefaultValueCompat(EInkFlashColor.WHITE.name)
		}
		findPreference<ListPreference>(AppSettings.KEY_EINK_CONTRAST)?.run {
			entries = Array(EInkContrast.entries.size) { i -> getString(EInkContrast.entries[i].titleResId) }
			entryValues = EInkContrast.entries.names()
			setOnPreferenceChangeListener { _, newValue ->
				settings.eInkContrast = EInkContrast.entries.find { it.name == newValue }
				true
			}
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		settings.subscribe(this)
	}

	override fun onResume() {
		super.onResume()
		// The colour filter has a screen of its own in the reader, and may have been changed there
		bindContrast()
	}

	override fun onDestroyView() {
		settings.unsubscribe(this)
		super.onDestroyView()
	}

	override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
		if (key == AppSettings.KEY_EINK_MODE) {
			postRecreate()
		}
	}

	override fun onPreferenceTreeClick(preference: Preference): Boolean = when (preference.key) {
		AppSettings.KEY_EINK_DEFAULTS -> {
			settings.applyEInkDefaults()
			AppCompatDelegate.setDefaultNightMode(settings.theme)
			Toast.makeText(preference.context, R.string.eink_defaults_applied, Toast.LENGTH_SHORT).show()
			postRecreate()
			true
		}

		else -> super.onPreferenceTreeClick(preference)
	}

	private fun bindContrast() {
		val preference = findPreference<ListPreference>(AppSettings.KEY_EINK_CONTRAST) ?: return
		val contrast = settings.eInkContrast
		preference.value = contrast?.name
		preference.summaryProvider = Preference.SummaryProvider<ListPreference> {
			it.entry ?: getString(R.string.eink_contrast_custom)
		}
	}

	private fun postRecreate() {
		// After the switch has been drawn in its new position
		viewLifecycleOwner.lifecycle.postDelayed(RECREATE_DELAY) {
			activityRecreationHandle.recreateAll()
		}
	}

	private companion object {

		const val RECREATE_DELAY = 400L
	}

	private object FlashDurationSummaryProvider : Preference.SummaryProvider<SliderPreference> {

		override fun provideSummary(preference: SliderPreference): CharSequence {
			return preference.context.getString(R.string.milliseconds_pattern, preference.value)
		}
	}

	private object FlashEverySummaryProvider : Preference.SummaryProvider<SliderPreference> {

		override fun provideSummary(preference: SliderPreference): CharSequence {
			val value = preference.value
			return preference.context.resources.getQuantityStringSafe(R.plurals.pages, value, value)
		}
	}
}
