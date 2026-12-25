package org.koitharu.kotatsu.filter.ui.content

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.ContentFilter
import org.koitharu.kotatsu.core.prefs.ContentFilter.Companion.baseLanguage
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.discover.domain.TextReading
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.util.mapToSet
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class ContentFilterViewModel @Inject constructor(
	private val settings: AppSettings,
	private val sourcesRepository: MangaSourcesRepository,
) : BaseViewModel() {

	val filter: StateFlow<ContentFilter> = settings.observeContentFilter()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, settings.contentFilter)

	/** The ones picked go first, but only as of now: they should not move about under a finger. */
	val languages: List<String> = run {
		val picked = settings.contentLanguages
		val available = sourcesRepository.allMangaSources.mapToSet { it.locale.baseLanguage() }
		val rest = (available - picked.toSet()).filter { it.isNotEmpty() }
			.sortedBy { Locale.forLanguageTag(it).displayLanguage.lowercase() }
		picked + rest
	}

	fun setAdultBlocked(value: Boolean) {
		settings.isNsfwContentDisabled = value
	}

	fun setEmptyHidden(value: Boolean) {
		settings.isEmptyMangaHidden = value
	}

	fun setLanguagePicked(language: String, isPicked: Boolean) {
		val current = settings.contentLanguages
		settings.contentLanguages = if (isPicked) current + language else current - language
		if (isPicked) {
			launchJob(Dispatchers.Default) { enableSourcesIfNone(language) }
		}
	}

	/** Picking a language would show nothing if there was no source to get it from. */
	private suspend fun enableSourcesIfNone(language: String) {
		fun ParserMangaSource.isInLanguage() = locale.baseLanguage() == language

		if (sourcesRepository.getEnabledSources().any { (it.unwrap() as? ParserMangaSource)?.isInLanguage() == true }) {
			return
		}
		val sources = sourcesRepository.allMangaSources.filter {
			it.isInLanguage() && !it.isBroken && it.contentType in TextReading.COMIC_TYPES
		}
		if (sources.isNotEmpty()) {
			sourcesRepository.setSourcesEnabled(sources, true)
		}
	}
}
