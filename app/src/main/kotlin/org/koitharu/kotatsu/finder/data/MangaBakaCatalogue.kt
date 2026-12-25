package org.koitharu.kotatsu.finder.data

import kotlinx.coroutines.delay
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.koitharu.kotatsu.core.network.BaseHttpClient
import org.koitharu.kotatsu.core.network.CommonHeaders
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.finder.domain.FinderType
import org.koitharu.kotatsu.finder.domain.TagWeight
import org.koitharu.kotatsu.parsers.exception.TooManyRequestExceptions
import org.koitharu.kotatsu.parsers.util.await
import org.koitharu.kotatsu.parsers.util.json.getFloatOrDefault
import org.koitharu.kotatsu.parsers.util.json.getIntOrDefault
import org.koitharu.kotatsu.parsers.util.json.getStringOrNull
import org.koitharu.kotatsu.parsers.util.json.mapJSONNotNull
import org.koitharu.kotatsu.parsers.util.json.toStringSet
import org.koitharu.kotatsu.parsers.util.parseJson
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** @property total how many titles there are on all of the pages */
class CataloguePage(val titles: List<FinderTitle>, val total: Int, val hasNext: Boolean)

/**
 * The open catalogue of https://mangabaka.org, which knows what a title is about in far more detail than any source.
 *
 * It takes no account, and is asked without the one of the tracker of the same name: what is looked for here is nobody's
 * business. The data is under CC BY-NC-SA 4.0, so it has to be credited wherever it is shown, and not be copied as a whole.
 */
@Singleton
class MangaBakaCatalogue @Inject constructor(
	@BaseHttpClient baseClient: OkHttpClient,
) {

	private val httpClient by lazy {
		baseClient.newBuilder()
			.callTimeout(30, TimeUnit.SECONDS)
			.build()
	}

	/** @param page from 1 */
	suspend fun search(params: List<Pair<String, String>>, page: Int): CataloguePage {
		val request = Request.Builder()
			.url(url(params, page))
			.header(CommonHeaders.USER_AGENT, "Kotatsu (Android)")
			.build()
		var attempt = 0
		while (true) {
			try {
				return parse(httpClient.newCall(request).await().parseJson())
			} catch (e: TooManyRequestExceptions) {
				// 30 searches a minute, which only somebody in a hurry gets to
				if (++attempt > MAX_RETRIES) {
					throw e
				}
				delay(e.getRetryDelay().coerceIn(MIN_RETRY_DELAY, MAX_RETRY_DELAY))
			}
		}
	}

	companion object {

		const val WEBSITE = "https://mangabaka.org"

		/** Each title comes with everything there is to know about it, some 25 kB. */
		private const val PAGE_SIZE = 40

		private val EXPLICIT_RATINGS = setOf("erotica", "pornographic")

		private const val MAX_RETRIES = 2
		private const val MIN_RETRY_DELAY = 2_000L
		private const val MAX_RETRY_DELAY = 15_000L

		internal fun url(params: List<Pair<String, String>>, page: Int): HttpUrl =
			"https://api.mangabaka.org/v1/series/search".toHttpUrl().newBuilder().apply {
				params.forEach { (name, value) -> addQueryParameter(name, value) }
				addQueryParameter("page", page.toString())
				addQueryParameter("limit", PAGE_SIZE.toString())
			}.build()

		internal fun parse(json: JSONObject): CataloguePage {
			val pagination = json.optJSONObject("pagination")
			return CataloguePage(
				titles = json.getJSONArray("data").mapJSONNotNull(::parseTitle),
				total = pagination?.getIntOrDefault("count", 0) ?: 0,
				hasNext = pagination?.getStringOrNull("next") != null,
			)
		}

		private fun parseTitle(json: JSONObject): FinderTitle? {
			val names = LinkedHashMap<String, FinderTitle.Name>()
			fun addName(value: String?, language: String?, isOfficial: Boolean) {
				if (!value.isNullOrBlank()) {
					names.putIfAbsent(value, FinderTitle.Name(value, language, isOfficial))
				}
			}

			json.optJSONArray("titles")?.forEachObject {
				addName(
					value = it.getStringOrNull("title"),
					language = it.getStringOrNull("language"),
					isOfficial = it.optJSONArray("traits")?.toStringSet()?.contains("official") == true,
				)
			}
			val romanized = json.getStringOrNull("romanized_title")
			addName(romanized, "ja-Latn", isOfficial = false)
			addName(json.getStringOrNull("native_title"), null, isOfficial = false)
			val title = json.getStringOrNull("title") ?: romanized ?: return null
			addName(title, null, isOfficial = false)
			return FinderTitle(
				id = json.getLong("id"),
				title = title,
				names = names.values.toList(),
				coverUrl = json.optJSONObject("cover")?.let(::parseCover),
				description = json.getStringOrNull("description")?.trim()?.takeIf { it.isNotEmpty() },
				authors = buildSet {
					json.optJSONArray("authors")?.let { addAll(it.toStringSet()) }
					json.optJSONArray("artists")?.let { addAll(it.toStringSet()) }
				}.toList(),
				year = json.getIntOrDefault("year", 0),
				type = json.getStringOrNull("type").let { type -> FinderType.entries.find { it.apiName == type } },
				status = json.getStringOrNull("status").let { status ->
					FinderStatus.entries.find { it.apiName == status }
				},
				rating = json.getFloatOrDefault("rating", 0f),
				// A string, since there are halves
				chapters = json.getStringOrNull("total_chapters")?.toFloatOrNull()?.toInt() ?: 0,
				isExplicit = json.getStringOrNull("content_rating") in EXPLICIT_RATINGS,
				genres = json.optJSONArray("genres")?.toStringSet().orEmpty(),
				tags = json.optJSONArray("tags_v2")?.mapJSONNotNull(::parseTag).orEmpty(),
			)
		}

		private fun parseTag(json: JSONObject): FinderTitle.Tag? {
			return FinderTitle.Tag(
				id = json.getIntOrDefault("id", 0),
				path = json.getStringOrNull("name_path") ?: return null,
				weight = TagWeight.of(json.getStringOrNull("weight")),
			)
		}

		private fun parseCover(json: JSONObject): String? =
			json.optJSONObject("x250")?.getStringOrNull("x1")
				?: json.optJSONObject("x350")?.getStringOrNull("x1")
				?: json.optJSONObject("raw")?.getStringOrNull("url")

		private inline fun JSONArray.forEachObject(action: (JSONObject) -> Unit) {
			for (i in 0 until length()) {
				optJSONObject(i)?.let(action)
			}
		}
	}
}
