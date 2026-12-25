package org.koitharu.kotatsu.finder.domain

import java.text.Normalizer
import java.util.Locale

/**
 * Reads what somebody typed as filters: "finished isekai romance with adults" or "isekai o aventura sin harén".
 *
 * All of it or nothing. A title can well have "love" or "magic" in it, so if a single word is not known this is not for the
 * Finder to guess at.
 */
object FinderQueryParser {

	private const val MAX_PHRASE_WORDS = 4

	private val MARKS_REGEX = Regex("\\p{M}+")
	private val SEPARATORS_REGEX = Regex("[^\\p{L}\\p{Nd}]+")
	private val APOSTROPHES_REGEX = Regex("['’`´]")

	private sealed interface Meaning {
		class Theme(val theme: FinderTheme) : Meaning
		class Status(val status: FinderStatus) : Meaning
		class Type(val type: FinderType) : Meaning
		class Romance(val level: RomanceLevel) : Meaning
		class Length(val length: FinderLength) : Meaning
		data object AdultCast : Meaning
		data object Not : Meaning
		data object Or : Meaning
		data object Nothing : Meaning
	}

	private val vocabulary: Map<String, Meaning> by lazy(LazyThreadSafetyMode.PUBLICATION) {
		buildMap {
			fun put(meaning: Meaning, vararg phrases: String) = phrases.forEach { put(it, meaning) }

			FinderTheme.entries.forEach { theme -> theme.words.forEach { put(it, Meaning.Theme(theme)) } }
			put(
				Meaning.Status(FinderStatus.COMPLETED),
				"finished", "completed", "complete", "ended", "terminado", "terminada", "terminados", "terminadas",
				"finalizado", "finalizada", "completo", "completa", "completado", "completada",
			)
			put(
				Meaning.Status(FinderStatus.RELEASING),
				"ongoing", "releasing", "publishing", "en curso", "en emision", "en publicacion",
			)
			put(Meaning.Status(FinderStatus.HIATUS), "hiatus", "paused", "en pausa", "pausado", "pausada")
			put(Meaning.Type(FinderType.MANGA), "manga", "mangas")
			put(Meaning.Type(FinderType.MANHWA), "manhwa", "manhwas", "webtoon", "webtoons")
			put(Meaning.Type(FinderType.MANHUA), "manhua", "manhuas")
			put(
				Meaning.Romance(RomanceLevel.PAYS_OFF),
				"real romance", "true romance", "romance that pays off", "romance pays off", "real love", "romance real",
				"romance de verdad", "amor de verdad", "romance verdadero", "amor verdadero",
			)
			put(
				Meaning.Romance(RomanceLevel.NO_TEASING),
				"no teasing", "without teasing", "not teasing", "no tease", "sin tease", "sin teasing", "sin rodeos",
			)
			put(
				Meaning.AdultCast,
				"adult", "adults", "grown ups", "grownups", "mature", "adulto", "adultos", "adulta", "adultas", "maduro",
				"madura",
			)
			put(Meaning.Length(FinderLength.SHORT), "short", "corto", "corta", "cortos", "cortas")
			put(Meaning.Length(FinderLength.LONG), "long", "largo", "larga", "largos", "largas")
			put(Meaning.Not, "not", "no", "without", "except", "sin", "excepto", "menos")
			put(Meaning.Or, "or", "o", "u")
			put(
				Meaning.Nothing,
				"a", "an", "the", "and", "with", "of", "in", "about", "that", "is", "are", "some", "good", "story", "stories",
				"between", "among", "un", "una", "unos", "unas", "el", "la", "los", "las", "y", "e", "con", "de", "del", "en",
				"entre", "sobre", "que", "sea", "es", "buen", "buena", "buenos", "buenas", "algo", "comic", "comics",
			)
		}
	}

	/** @return null if this is not a list of filters */
	fun parse(text: String): FinderQuery? {
		val words = normalize(text).split(' ').filter { it.isNotEmpty() }
		var query = FinderQuery()
		var isNegated = false
		var hasAny = false
		var i = 0
		while (i < words.size) {
			val length = (minOf(MAX_PHRASE_WORDS, words.size - i) downTo 1).firstOrNull { n ->
				words.subList(i, i + n).joinToString(" ") in vocabulary
			} ?: return null
			val meaning = vocabulary.getValue(words.subList(i, i + length).joinToString(" "))
			i += length
			when (meaning) {
				Meaning.Not -> isNegated = true
				Meaning.Nothing -> Unit
				Meaning.Or -> query = query.copy(isAnyEnough = true)
				is Meaning.Theme -> {
					query = if (isNegated) {
						query.copy(unwanted = query.unwanted + meaning.theme, wanted = query.wanted - meaning.theme)
					} else {
						query.copy(wanted = query.wanted + meaning.theme, unwanted = query.unwanted - meaning.theme)
					}
					hasAny = true
					isNegated = false
				}

				else -> {
					if (isNegated) {
						// "not finished" could mean several things
						return null
					}
					query = query.with(meaning)
					hasAny = true
				}
			}
		}
		return query.takeIf { hasAny && !isNegated }
	}

	private fun FinderQuery.with(meaning: Meaning): FinderQuery = when (meaning) {
		is Meaning.Status -> copy(statuses = statuses + meaning.status)
		is Meaning.Type -> copy(types = types + meaning.type)
		is Meaning.Romance -> copy(romance = meaning.level)
		is Meaning.Length -> copy(length = meaning.length)
		Meaning.AdultCast -> copy(isAdultCast = true)
		else -> this
	}

	private fun normalize(text: String): String {
		val plain = MARKS_REGEX.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
		return SEPARATORS_REGEX.replace(APOSTROPHES_REGEX.replace(plain, ""), " ").trim().lowercase(Locale.ROOT)
	}
}
