package org.koitharu.kotatsu.core.network

import org.koitharu.kotatsu.core.prefs.ContentFilter.Companion.baseLanguage

/** MangaDex tells some languages apart by region, with codes of its own. */
object MangaDexLanguages {

	const val API_HOST = "api.mangadex.org"

	private val variants = mapOf(
		"es" to listOf("es", "es-la"),
		"pt" to listOf("pt", "pt-br"),
		"zh" to listOf("zh", "zh-hk", "zh-ro"),
		"ja" to listOf("ja", "ja-ro"),
		"ko" to listOf("ko", "ko-ro"),
		"in" to listOf("id"),
	)

	fun expand(languages: Collection<String>): Set<String> = languages.flatMapTo(LinkedHashSet()) {
		variants[it.baseLanguage()] ?: listOf(it.baseLanguage())
	}
}
