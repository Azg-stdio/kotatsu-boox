package org.koitharu.kotatsu.core.prefs

import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource

/** What the reader wants to be shown at all, wherever manga is looked for. */
data class ContentFilter(
	/** ISO 639 codes, the most wanted first. Empty for no preference. */
	val languages: List<String>,
	val isAdultBlocked: Boolean,
	/** Whether manga with no chapters to read is left out. */
	val isEmptyHidden: Boolean,
) {

	fun accepts(source: MangaSource): Boolean =
		!(isAdultBlocked && source.isNsfw()) && acceptsLanguage(source.languageCode())

	/** @param code of a source, which has none if it carries several languages */
	fun acceptsLanguage(code: String?): Boolean =
		languages.isEmpty() || code.isNullOrEmpty() || code.baseLanguage() in languages

	/**
	 * How soon to look in [source], lower being sooner: those in the first language, then those that have several and may
	 * well have it too, then the ones in the other languages.
	 */
	fun languageRank(source: MangaSource): Int {
		val code = source.languageCode()
		return when {
			languages.isEmpty() || code == null -> 0
			code.isEmpty() -> 1
			else -> when (val index = languages.indexOf(code.baseLanguage())) {
				-1 -> languages.size + 1
				0 -> 0
				else -> index + 1
			}
		}
	}

	private fun MangaSource.languageCode(): String? = (unwrap() as? ParserMangaSource)?.locale

	companion object {

		val DEFAULT_LANGUAGES = listOf("es", "en")

		/**
		 * [languages] of the settings, for code that has no settings at hand. Kept up to date by [AppSettings].
		 */
		@Volatile
		var currentLanguages: List<String> = emptyList()
			internal set

		fun String.baseLanguage(): String = substringBefore('-').substringBefore('_').lowercase()
	}
}
