package org.koitharu.kotatsu.finder.domain

import androidx.annotation.StringRes
import org.koitharu.kotatsu.R

/**
 * What a title can be asked to be, or not to be, about. The names are what saved searches keep, so they have to stay.
 *
 * The numbers are the tags of MangaBaka (https://api.mangabaka.org/v1/tags).
 */
enum class FinderTheme(
	val group: Group,
	@StringRes val titleResId: Int,
	val tags: List<Tag>,
	/** The name of this among the genres of MangaBaka, if every title about it has that one. */
	val genre: String? = null,
	/** Names among the genres that say the same, each of them only on some of the titles. */
	private val genreNames: Set<String> = emptySet(),
	/** About how many titles have the tags, to tell which question narrows a search down the most. */
	val size: Int,
	/** What a reader may type for it, in English and Spanish, in small letters and without accents. */
	val words: List<String>,
) {

	ROMANCE(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_romance,
		tags = listOf(Tag(9, "Themes > Romance")),
		genre = "romance",
		size = 112620,
		words = listOf("romance", "romantic", "romantico", "romantica", "amor", "love"),
	),
	ISEKAI(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_isekai,
		tags = listOf(Tag(94, "Settings > Fantasy > Isekai")),
		size = 9099,
		words = listOf("isekai", "another world", "otro mundo"),
	),
	ADVENTURE(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_adventure,
		tags = listOf(Tag(37, "Themes > Adventure")),
		genre = "adventure",
		size = 19384,
		words = listOf("adventure", "adventures", "aventura", "aventuras"),
	),
	FANTASY(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_fantasy,
		tags = listOf(Tag(36, "Settings > Fantasy")),
		genre = "fantasy",
		size = 61559,
		words = listOf("fantasy", "fantasia"),
	),
	GENDER_BENDER(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_gender_bender,
		tags = listOf(
			Tag(12, "Narrative Tropes > Character Change > Gender Bender"),
			Tag(3020, "Themes > Gender > Gender Transformation"),
			Tag(3052, "Narrative Tropes > Character Change > Male to Female"),
			Tag(3782, "Themes > Gender > Female to Male"),
		),
		genreNames = setOf("gender_bender"),
		size = 6450,
		words = listOf(
			"genderbender", "genderswap", "tsf", "gender bender", "gender swap", "cambio de genero",
			"cambio de sexo",
		),
	),
	GIRLS_LOVE(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_girls_love,
		tags = listOf(Tag(4, "Themes > Girls Love")),
		genreNames = setOf("girls_love", "yuri", "shoujo_ai"),
		size = 3800,
		words = listOf("yuri", "gl", "girls love", "girl love", "shoujo ai", "shojo ai", "amor entre chicas"),
	),
	COMEDY(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_comedy,
		tags = listOf(Tag(6, "Themes > Comedy")),
		genre = "comedy",
		size = 68491,
		words = listOf("comedy", "funny", "comedia"),
	),
	DRAMA(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_drama,
		tags = listOf(Tag(31, "Themes > Drama")),
		genre = "drama",
		size = 81127,
		words = listOf("drama", "dramatic", "dramatico"),
	),
	ACTION(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_action,
		tags = listOf(Tag(39, "Themes > Action")),
		genre = "action",
		size = 35376,
		words = listOf("action", "accion"),
	),
	SLICE_OF_LIFE(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_slice_of_life,
		tags = listOf(Tag(7, "Themes > Slice of Life")),
		genre = "slice_of_life",
		size = 37681,
		words = listOf("sol", "slice of life", "vida cotidiana", "recuentos de la vida"),
	),
	HISTORICAL(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_historical,
		tags = listOf(Tag(45, "Time Period > Period Piece > Historical")),
		genre = "historical",
		size = 14647,
		words = listOf("historical", "history", "historico", "historica", "historia"),
	),
	SUPERNATURAL(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_supernatural,
		tags = listOf(Tag(22, "Settings > Supernatural")),
		genre = "supernatural",
		size = 31098,
		words = listOf("supernatural", "sobrenatural"),
	),
	MYSTERY(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_mystery,
		tags = listOf(Tag(32, "Themes > Mystery")),
		genre = "mystery",
		size = 12528,
		words = listOf("mystery", "misterio"),
	),
	PSYCHOLOGICAL(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_psychological,
		tags = listOf(Tag(18, "Themes > Psychological")),
		genre = "psychological",
		size = 10220,
		words = listOf("psychological", "psicologico", "psicologica"),
	),
	THRILLER(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_thriller,
		tags = listOf(Tag(19, "Tone > Thriller")),
		genre = "thriller",
		size = 1897,
		words = listOf("thriller", "suspense", "suspenso"),
	),
	SCI_FI(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_sci_fi,
		tags = listOf(Tag(1, "Settings > Sci-Fi")),
		genre = "sci-fi",
		size = 15323,
		words = listOf("scifi", "sci fi", "science fiction", "ciencia ficcion"),
	),
	HORROR(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_horror,
		tags = listOf(Tag(44, "Themes > Horror")),
		genre = "horror",
		size = 10222,
		words = listOf("horror", "terror"),
	),
	TRAGEDY(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_tragedy,
		tags = listOf(Tag(5, "Themes > Tragedy")),
		genre = "tragedy",
		size = 9488,
		words = listOf("tragedy", "tragic", "tragedia", "tragico"),
	),
	MARTIAL_ARTS(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_martial_arts,
		tags = listOf(Tag(29, "Themes > Martial Arts")),
		genre = "martial_arts",
		size = 5514,
		words = listOf("murim", "wuxia", "martial arts", "artes marciales"),
	),
	SPORTS(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_sports,
		tags = listOf(Tag(30, "Themes > Sports")),
		genre = "sports",
		size = 5556,
		words = listOf("sport", "sports", "deporte", "deportes"),
	),
	MUSIC(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_music,
		tags = listOf(Tag(27, "Themes > Music")),
		size = 3358,
		words = listOf("music", "musica"),
	),
	COOKING(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_cooking,
		tags = listOf(Tag(2, "Themes > Gourmet"), Tag(669, "Activities > Daily Life > Cooking")),
		genreNames = setOf("gourmet"),
		size = 5591,
		words = listOf("cooking", "food", "gourmet", "cocina", "comida"),
	),
	SCHOOL_LIFE(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_school_life,
		tags = listOf(Tag(42, "Themes > Slice of Life > School Life")),
		genre = "school_life",
		size = 30438,
		words = listOf("school", "escolar", "escuela", "colegio", "school life", "vida escolar"),
	),
	HAREM(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_harem,
		tags = listOf(Tag(20, "Relationship > Harem")),
		genre = "harem",
		size = 8631,
		words = listOf("harem", "haren"),
	),
	ECCHI(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_ecchi,
		tags = listOf(Tag(21, "Sexual Content > Intensity > Ecchi")),
		genre = "ecchi",
		size = 12414,
		words = listOf("ecchi"),
	),
	BOYS_LOVE(
		group = Group.GENRE,
		titleResId = R.string.finder_theme_boys_love,
		tags = listOf(Tag(180, "Themes > Boys Love")),
		genreNames = setOf("boys_love", "yaoi", "shounen_ai"),
		size = 27759,
		words = listOf("yaoi", "bl", "boys love", "boy love", "shounen ai", "shonen ai"),
	),
	MARRIED_COUPLE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_married_couple,
		tags = listOf(
			Tag(360, "Themes > Kinship > Marriage"),
			Tag(580, "Narrative Tropes > Romantic Dynamics > Married Couple"),
		),
		size = 2795,
		words = listOf(
			"marriage", "married", "wife", "husband", "matrimonio", "casados", "casado", "casada", "esposa",
			"esposo",
		),
	),
	ARRANGED_MARRIAGE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_arranged_marriage,
		tags = listOf(
			Tag(359, "Themes > Kinship > Marriage > Arranged Marriage"),
			Tag(361, "Themes > Kinship > Marriage > Marriage of Convenience"),
			Tag(3239, "Themes > Kinship > Marriage > Contract Marriage"),
			Tag(3376, "Themes > Kinship > Marriage > Political Marriage"),
		),
		size = 2305,
		words = listOf(
			"arranged marriage", "contract marriage", "matrimonio arreglado", "matrimonio por contrato",
			"matrimonio concertado",
		),
	),
	OFFICE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_office,
		tags = listOf(
			Tag(272, "Narrative Tropes > Romantic Dynamics > Workplace Romance"),
			Tag(1152, "Themes > Romance > Office Romance"),
		),
		size = 1383,
		words = listOf(
			"office", "workplace", "coworkers", "oficina", "trabajo", "office romance", "romance de oficina",
		),
	),
	FRIENDS_TO_LOVERS(
		group = Group.THEME,
		titleResId = R.string.finder_theme_friends_to_lovers,
		tags = listOf(
			Tag(243, "Relationship > Changing Relationship > Friends to Lovers"),
			Tag(98, "Relationship > Changing Relationship > Childhood Friends to Lovers"),
		),
		size = 2196,
		words = listOf(
			"friends to lovers", "childhood friends", "de amigos a pareja", "de amigos a amantes",
			"amigos de la infancia",
		),
	),
	ENEMIES_TO_LOVERS(
		group = Group.THEME,
		titleResId = R.string.finder_theme_enemies_to_lovers,
		tags = listOf(
			Tag(890, "Narrative Tropes > Love Tropes > Enemies Become Lovers"),
			Tag(896, "Narrative Tropes > Love Tropes > Rivals Become Lovers"),
		),
		size = 596,
		words = listOf("enemies to lovers", "rivals to lovers", "de enemigos a pareja", "de enemigos a amantes"),
	),
	NON_HUMAN(
		group = Group.THEME,
		titleResId = R.string.finder_theme_non_human,
		tags = listOf(Tag(308, "Relationship > Interspecies Relationship")),
		size = 1691,
		words = listOf(
			"nonhuman", "interspecies", "non human", "no humano", "monster girl", "monster girls",
			"chica monstruo", "chicas monstruo",
		),
	),
	REINCARNATION(
		group = Group.THEME,
		titleResId = R.string.finder_theme_reincarnation,
		tags = listOf(Tag(126, "Narrative Tropes > Reincarnation")),
		size = 5387,
		words = listOf("reincarnation", "reincarnated", "reencarnacion", "reencarnado", "reencarnada"),
	),
	SECOND_CHANCE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_second_chance,
		tags = listOf(Tag(990, "Themes > Second Chance")),
		size = 1369,
		words = listOf("regression", "second chance", "second life", "segunda oportunidad", "segunda vida"),
	),
	TIME_TRAVEL(
		group = Group.THEME,
		titleResId = R.string.finder_theme_time_travel,
		tags = listOf(Tag(249, "Narrative Tropes > Plot Structure > Time Manipulation > Time Travel")),
		size = 2825,
		words = listOf("time travel", "viaje en el tiempo", "viajes en el tiempo"),
	),
	VILLAINESS(
		group = Group.THEME,
		titleResId = R.string.finder_theme_villainess,
		tags = listOf(
			Tag(266, "Character Archetype > Villains > Villainess"),
			Tag(3174, "Narrative Tropes > Reincarnation > Reincarnated as the Villainess"),
			Tag(3482, "Settings > Fantasy > Isekai > Transmigrated as the Villainess"),
		),
		size = 1775,
		words = listOf("villainess", "villana"),
	),
	NOBILITY(
		group = Group.THEME,
		titleResId = R.string.finder_theme_nobility,
		tags = listOf(Tag(127, "Themes > Social Issues > Nobility")),
		size = 5815,
		words = listOf("nobles", "nobility", "royalty", "royal", "nobleza", "realeza", "princesa", "princess"),
	),
	MAGIC(
		group = Group.THEME,
		titleResId = R.string.finder_theme_magic,
		tags = listOf(Tag(121, "World Building > Magic")),
		size = 8546,
		words = listOf("magic", "magia", "mage", "mago", "maga"),
	),
	GAME_WORLD(
		group = Group.THEME,
		titleResId = R.string.finder_theme_game_world,
		tags = listOf(Tag(399, "Settings > Game Elements")),
		size = 1831,
		words = listOf("litrpg", "game world", "video game", "videojuego", "videojuegos", "mundo de videojuego"),
	),
	SLOW_LIFE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_slow_life,
		tags = listOf(Tag(3170, "Tone > Slow Life"), Tag(346, "Themes > Slice of Life > Iyashikei")),
		size = 1087,
		words = listOf("calm", "healing", "iyashikei", "tranquilo", "relajante", "slow life", "vida tranquila"),
	),
	RAISING_CHILDREN(
		group = Group.THEME,
		titleResId = R.string.finder_theme_raising_children,
		tags = listOf(Tag(269, "Activities > Daily Life > Childcare")),
		size = 1009,
		words = listOf("childcare", "parenting", "crianza", "raising children"),
	),
	STRONG_HEROINE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_strong_heroine,
		tags = listOf(Tag(69, "Character Types > Female Lead > Strong Female Lead")),
		size = 2993,
		words = listOf("strong heroine", "strong female lead", "heroina fuerte", "protagonista fuerte"),
	),
	CROSSDRESSING(
		group = Group.THEME,
		titleResId = R.string.finder_theme_crossdressing,
		tags = listOf(Tag(167, "Activities > Leisure > Crossdressing")),
		size = 4229,
		words = listOf("crossdressing", "crossdresser", "travestismo", "cross dressing"),
	),
	DEMONS(
		group = Group.THEME,
		titleResId = R.string.finder_theme_demons,
		tags = listOf(Tag(160, "Species & Creatures > Supernatural Beings > Demons")),
		size = 5242,
		words = listOf("demon", "demons", "demonio", "demonios"),
	),
	VAMPIRES(
		group = Group.THEME,
		titleResId = R.string.finder_theme_vampires,
		tags = listOf(Tag(252, "Species & Creatures > Non-human > Vampires")),
		size = 1950,
		words = listOf("vampire", "vampires", "vampiro", "vampiros"),
	),
	REVENGE(
		group = Group.THEME,
		titleResId = R.string.finder_theme_revenge,
		tags = listOf(Tag(227, "Themes > Violence > Revenge")),
		size = 3682,
		words = listOf("revenge", "venganza"),
	),
	SURVIVAL(
		group = Group.THEME,
		titleResId = R.string.finder_theme_survival,
		tags = listOf(Tag(265, "Narrative Tropes > Survival")),
		size = 1310,
		words = listOf("survival", "supervivencia"),
	),
	MILITARY(
		group = Group.THEME,
		titleResId = R.string.finder_theme_military,
		tags = listOf(Tag(230, "Themes > Military")),
		size = 4324,
		words = listOf("military", "war", "militar", "guerra"),
	),
	SEINEN(
		group = Group.DEMOGRAPHIC,
		titleResId = R.string.demographic_seinen,
		tags = listOf(Tag(8, "Audience Demographics > Male Oriented > Seinen")),
		genre = "seinen",
		size = 35816,
		words = listOf("seinen"),
	),
	JOSEI(
		group = Group.DEMOGRAPHIC,
		titleResId = R.string.demographic_josei,
		tags = listOf(Tag(43, "Audience Demographics > Female Oriented > Josei")),
		genre = "josei",
		size = 34781,
		words = listOf("josei"),
	),
	SHOUNEN(
		group = Group.DEMOGRAPHIC,
		titleResId = R.string.demographic_shounen,
		tags = listOf(Tag(38, "Audience Demographics > Male Oriented > Shounen")),
		genre = "shounen",
		size = 29672,
		words = listOf("shounen", "shonen"),
	),
	SHOUJO(
		group = Group.DEMOGRAPHIC,
		titleResId = R.string.demographic_shoujo,
		tags = listOf(Tag(40, "Audience Demographics > Female Oriented > Shoujo")),
		genre = "shoujo",
		size = 37455,
		words = listOf("shoujo", "shojo"),
	);

	val genres: Set<String>
		get() = if (genre == null) genreNames else genreNames + genre

	enum class Group {
		GENRE, THEME, DEMOGRAPHIC
	}

	/** @property path the names of this tag and of the ones it is under, which are how to tell what else belongs to it */
	class Tag(val id: Int, val path: String)

	companion object {

		fun of(group: Group): List<FinderTheme> = entries.filter { it.group == group }
	}
}
