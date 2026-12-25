package org.koitharu.kotatsu.finder.domain

import org.koitharu.kotatsu.core.prefs.ContentFilter.Companion.baseLanguage
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.scrobbling.common.domain.TrackerTitleMatcher
import java.text.Normalizer
import java.util.Locale

/** @property language of the chapters, null if there is no telling */
data class FinderMatch(val manga: Manga, val chapters: Int, val language: String?)

/** Tells whether what a source has is the title that was looked for, and whether it is enough of it. */
object FinderMatching {

	/** Below it are spin-offs and sequels, which have the name of the original in theirs. */
	private const val MIN_SCORE = 0.93f

	/** A name this short is easily shared by two titles. */
	private const val SHORT_NAME_WORDS = 2

	private const val ENOUGH_SHARE = 0.8f

	/** When nobody has counted the chapters, this many are taken for a title that is really being translated. */
	private const val ENOUGH_CHAPTERS = 10

	private const val MAX_QUERIES = 2

	private val MARKS_REGEX = Regex("\\p{M}+")
	private val SUBTITLE_REGEX = Regex("\\s+[-–~〜(\\[].*$|\\s*[:：].*$")

	/**
	 * What to type into the search of a source.
	 *
	 * @param language of the source, null or empty if it has several
	 */
	fun queries(title: FinderTitle, language: String?): List<String> {
		val local = if (language.isNullOrEmpty() || language == "en") {
			null
		} else {
			title.names.filter { it.language?.baseLanguage() == language }.maxByOrNull { it.isOfficial }?.value
		}
		val romanized = title.names.firstOrNull { it.language?.endsWith("-Latn") == true && it.value.isLatin() }?.value
		return listOfNotNull(local, title.title, romanized)
			.map(::withoutSubtitle)
			.distinctBy(TrackerTitleMatcher::normalize)
			.take(MAX_QUERIES)
	}

	/** Sites search for every word of a long name, and few of them have the end of it spelled the same. */
	private fun withoutSubtitle(name: String): String {
		val short = SUBTITLE_REGEX.replace(name, "").trim()
		return if (short.split(' ').size > SHORT_NAME_WORDS) short else name.trim()
	}

	fun findSame(title: FinderTitle, candidates: List<Manga>): Manga? = candidates
		.map { it to score(title, it) }
		.filter { (_, score) -> score >= MIN_SCORE }
		.maxByOrNull { (_, score) -> score }
		?.first

	internal fun score(title: FinderTitle, manga: Manga): Float {
		val mangaNames = TrackerTitleMatcher.unpackTitles(manga.title, manga.altTitles)
		var result = 0f
		for (name in title.names) {
			for (mangaName in mangaNames) {
				val score = TrackerTitleMatcher.scoreTitlePair(name.value, mangaName)
				if (score > result) {
					result = score
				}
			}
		}
		return result
	}

	/**
	 * Whether [manga] is by somebody else, once its details are known. Only asked about names short enough to be a
	 * coincidence, since the authors are often spelled differently, or are those who translated it.
	 */
	fun isBySomebodyElse(title: FinderTitle, manga: Manga): Boolean {
		val name = TrackerTitleMatcher.normalize(manga.title)
		if (name.split(' ').size > SHORT_NAME_WORDS) {
			return false
		}
		val ours = title.authors.flatMapTo(HashSet(), ::nameParts)
		val theirs = manga.authors.flatMapTo(HashSet(), ::nameParts)
		return ours.isNotEmpty() && theirs.isNotEmpty() && ours.none { it in theirs }
	}

	private fun nameParts(name: String): List<String> = if (name.isLatin()) {
		// "ō" is written as "o", "ou" or "oh" depending on who writes it
		val plain = MARKS_REGEX.replace(Normalizer.normalize(name, Normalizer.Form.NFD), "")
		TrackerTitleMatcher.normalize(plain).split(' ').filter { it.length > 1 }
			.map { it.replace("ou", "o").replace("oo", "o").replace("oh", "o").replace("uu", "u") }
	} else {
		emptyList()
	}

	/** @param total of the original, or 0 */
	fun isEnough(chapters: Int, total: Int): Boolean =
		if (total > 0) chapters >= total * ENOUGH_SHARE else chapters >= ENOUGH_CHAPTERS

	/**
	 * The first that has enough of it, or else the one that has the most.
	 *
	 * @param isLanguageAsked whether the reader wants certain languages. One that does not tell its language may be in any,
	 * so then it is only for when there is no other.
	 */
	fun best(matches: List<FinderMatch>, total: Int, isLanguageAsked: Boolean): FinderMatch? {
		val all = matches.filter { it.chapters > 0 }
		val readable = if (isLanguageAsked) all.filter { it.language != null }.ifEmpty { all } else all
		return readable.firstOrNull { isEnough(it.chapters, total) } ?: readable.maxByOrNull { it.chapters }
	}

	/**
	 * Counts the chapters there are to read, each of them once, and tells which language they are in.
	 *
	 * @param sourceLanguage null or empty if the source has several, whose names are then looked for in those of the branches
	 * @param languages the ones the reader wants, the best first, or empty for all
	 * @param knownLanguages all that a branch can be in
	 */
	fun countChapters(
		chapters: List<MangaChapter>,
		sourceLanguage: String?,
		languages: List<String>,
		knownLanguages: Collection<String>,
	): Pair<Int, String?> {
		val branches = chapters.groupBy { it.branch }
		if (!sourceLanguage.isNullOrEmpty()) {
			return (branches.values.maxOfOrNull(::countNumbers) ?: 0) to sourceLanguage.baseLanguage()
		}
		val byLanguage = branches.entries.groupBy({ (branch, _) -> branch?.let { languageOf(it, knownLanguages) } }) { it.value }
			.mapValues { (_, lists) -> lists.maxOf(::countNumbers) }
		if (byLanguage.isEmpty()) {
			return 0 to null
		}
		val language = when {
			languages.isEmpty() -> byLanguage.maxBy { it.value }.key
			// Nothing says what language it is in, so it may as well be a good one
			null in byLanguage && languages.none { it in byLanguage } -> null
			else -> languages.filter { it in byLanguage }.maxByOrNull { byLanguage.getValue(it) } ?: return 0 to null
		}
		return byLanguage.getValue(language) to language
	}

	private fun countNumbers(chapters: List<MangaChapter>): Int {
		val numbers = HashSet<Float>(chapters.size)
		// Without numbers there is nothing to tell a second upload by
		return chapters.count { it.number <= 0f || numbers.add(it.number) }
	}

	private fun languageOf(branch: String, knownLanguages: Collection<String>): String? {
		val words = TrackerTitleMatcher.normalize(branch).split(' ')
		return knownLanguages.firstOrNull { language ->
			val locale = Locale.forLanguageTag(language)
			arrayOf(locale, Locale.ENGLISH, Locale.getDefault()).any {
				TrackerTitleMatcher.normalize(locale.getDisplayLanguage(it)) in words
			}
		}
	}

	private fun String.isLatin(): Boolean {
		var hasLetters = false
		for (c in this) {
			if (c.isLetter()) {
				if (Character.UnicodeScript.of(c.code) != Character.UnicodeScript.LATIN) return false
				hasLetters = true
			}
		}
		return hasLetters
	}
}
