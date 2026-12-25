package org.koitharu.kotatsu.emptymanga.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.koitharu.kotatsu.core.network.MangaDexLanguages
import org.koitharu.kotatsu.core.network.MangaHttpClient
import org.koitharu.kotatsu.core.parser.CachingMangaRepository
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.await
import org.koitharu.kotatsu.parsers.util.json.getStringOrNull
import org.koitharu.kotatsu.parsers.util.json.mapJSON
import org.koitharu.kotatsu.parsers.util.parseJson
import coil3.request.CachePolicy
import javax.inject.Inject
import javax.inject.Singleton

/** Asks a source whether a manga has any chapters. */
@Singleton
class ChapterProbe @Inject constructor(
	private val mangaRepositoryFactory: MangaRepository.Factory,
	@MangaHttpClient private val httpClient: OkHttpClient,
) {

	private val mangaDexMutex = Mutex()
	private var mangaDexNextRequestAt = 0L

	/** @return null if the source does not tell */
	suspend fun hasChapters(manga: Manga, languages: List<String>): Boolean? {
		manga.chapters?.let { return it.isNotEmpty() }
		if (manga.source.isMangaDex()) {
			return hasMangaDexChapters(manga, languages)
		}
		val repository = mangaRepositoryFactory.create(manga.source)
		val details = if (repository is CachingMangaRepository) {
			// Only a few are kept in the memory, and a list being checked would push out the manga that is open
			repository.peekDetails(manga) ?: repository.getDetails(manga, CachePolicy.DISABLED)
		} else {
			repository.getDetails(manga)
		}
		return details.chapters?.isNotEmpty()
	}

	/**
	 * The count alone, which is a much smaller answer than the details. Chapters that are only a link to the site of a
	 * publisher are not counted, as they cannot be opened here.
	 */
	private suspend fun hasMangaDexChapters(manga: Manga, languages: List<String>): Boolean =
		getMangaDexFeed(manga, languages, limit = 0).getInt("total") > 0

	/** How many different chapters MangaDex has in [language], as two groups often translate the same one. */
	suspend fun countMangaDexChapters(manga: Manga, language: String): Int {
		val feed = getMangaDexFeed(manga, listOf(language), limit = MANGADEX_MAX_LIMIT)
		val total = feed.getInt("total")
		if (total > MANGADEX_MAX_LIMIT) {
			return total
		}
		val numbers = HashSet<String>()
		var unnumbered = 0
		feed.getJSONArray("data").mapJSON { it.optJSONObject("attributes")?.getStringOrNull("chapter") }.forEach {
			if (it == null) unnumbered++ else numbers.add(it)
		}
		return numbers.size + unnumbered
	}

	private suspend fun getMangaDexFeed(manga: Manga, languages: List<String>, limit: Int): JSONObject {
		mangaDexMutex.withLock {
			val now = System.currentTimeMillis()
			delay(mangaDexNextRequestAt - now)
			mangaDexNextRequestAt = maxOf(now, mangaDexNextRequestAt) + MANGADEX_INTERVAL
		}
		val request = Request.Builder()
			.url(mangaDexFeedUrl(manga.url.trim('/'), languages, limit))
			.tag(MangaSource::class.java, manga.source.unwrap())
			.build()
		return httpClient.newCall(request).await().parseJson()
	}

	companion object {

		/** The API takes 5 requests a second from an address, and the reader's own have to fit in as well. */
		private const val MANGADEX_INTERVAL = 250L

		private const val MANGADEX_MAX_LIMIT = 500

		fun MangaSource.isMangaDex(): Boolean = name == "MANGADEX"

		internal fun mangaDexFeedUrl(mangaId: String, languages: List<String>, limit: Int = 0): HttpUrl =
			"https://${MangaDexLanguages.API_HOST}/manga".toHttpUrl().newBuilder()
				.addPathSegment(mangaId)
				.addPathSegment("feed")
				.addQueryParameter("limit", limit.toString())
				.addQueryParameter("includeExternalUrl", "0")
				.apply {
					MangaDexLanguages.expand(languages).forEach {
						addQueryParameter("translatedLanguage[]", it)
					}
					// All of them: by default the most explicit one is left out, and the title would seem to have nothing
					arrayOf("safe", "suggestive", "erotica", "pornographic").forEach {
						addQueryParameter("contentRating[]", it)
					}
				}.build()
	}
}
