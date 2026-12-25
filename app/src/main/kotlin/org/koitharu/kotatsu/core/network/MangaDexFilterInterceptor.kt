package org.koitharu.kotatsu.core.network

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.ContentFilter
import org.koitharu.kotatsu.core.prefs.ContentFilter.Companion.baseLanguage
import javax.inject.Inject

/**
 * Has MangaDex itself apply the content filter to its lists. About a third of the titles there have no chapters at all, and
 * many more have none in the languages asked for. The parser has no way to ask for more than one language, nor for that.
 */
class MangaDexFilterInterceptor @Inject constructor(
	private val settings: AppSettings,
) : Interceptor {

	override fun intercept(chain: Interceptor.Chain): Response {
		val request = chain.request()
		if (request.url.host != MangaDexLanguages.API_HOST) {
			return chain.proceed(request)
		}
		val url = request.url.withFilter(settings.contentFilter)
		return chain.proceed(if (url == request.url) request else request.newBuilder().url(url).build())
	}

	companion object {

		private const val PARAM_LANGUAGE = "availableTranslatedLanguage[]"
		private const val PARAM_HAS_CHAPTERS = "hasAvailableChapters"
		private const val PARAM_RATING = "contentRating[]"
		private const val PARAM_IDS = "ids[]"

		internal fun HttpUrl.withFilter(filter: ContentFilter): HttpUrl {
			// A list, as opposed to one title or to some known ones
			if (encodedPath.trim('/') != "manga" || PARAM_IDS in queryParameterNames) {
				return this
			}
			val builder = newBuilder()
			val requested = queryParameterValues(PARAM_LANGUAGE).filterNotNull()
			// One picked in the filter of the source narrows it down further
			val languages = MangaDexLanguages.expand(
				requested.map { it.baseLanguage() }.ifEmpty { filter.languages },
			)
			if (languages.isNotEmpty()) {
				builder.removeAll(PARAM_LANGUAGE)
				languages.forEach { builder.addQueryParameter(PARAM_LANGUAGE, it) }
			}
			if (filter.isEmptyHidden) {
				builder.setQueryParameter(PARAM_HAS_CHAPTERS, "true")
			}
			if (filter.isAdultBlocked) {
				builder.removeAll(PARAM_RATING)
				// With none at all the API would go by its own default, which has explicit ones in it
				queryParameterValues(PARAM_RATING).filterNotNull()
					.filter { it == "safe" || it == "suggestive" }
					.ifEmpty { listOf("safe", "suggestive") }
					.forEach { builder.addQueryParameter(PARAM_RATING, it) }
			}
			return builder.build()
		}

		/** The brackets may or may not be escaped, depending on how the address was put together, and OkHttp tells them apart. */
		private fun HttpUrl.Builder.removeAll(name: String) {
			removeAllQueryParameters(name)
			removeAllEncodedQueryParameters(name)
		}
	}
}
