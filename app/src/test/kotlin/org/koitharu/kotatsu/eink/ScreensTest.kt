package org.koitharu.kotatsu.eink

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.graphics.get
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.search.SearchView
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.MangaSource
import org.koitharu.kotatsu.core.nav.AppRouter
import org.koitharu.kotatsu.core.nav.ReaderIntent
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.prefs.ReaderMode
import org.koitharu.kotatsu.core.ui.BaseActivityEntryPoint
import org.koitharu.kotatsu.core.ui.dialog.BigButtonsAlertDialog
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.filter.ui.content.ContentFilterSheet
import org.koitharu.kotatsu.finder.data.FinderStorage
import org.koitharu.kotatsu.finder.domain.FinderMatch
import org.koitharu.kotatsu.finder.domain.FinderQuery
import org.koitharu.kotatsu.finder.domain.FinderStatus
import org.koitharu.kotatsu.finder.domain.FinderTheme
import org.koitharu.kotatsu.finder.domain.FinderTitle
import org.koitharu.kotatsu.finder.domain.FinderType
import org.koitharu.kotatsu.finder.domain.RomanceLevel
import org.koitharu.kotatsu.finder.ui.FinderActivity
import org.koitharu.kotatsu.finder.ui.FinderAdapter
import org.koitharu.kotatsu.finder.ui.FinderFilterSheet
import org.koitharu.kotatsu.finder.ui.FinderProfileSheet
import org.koitharu.kotatsu.finder.ui.FinderTitleModel
import org.koitharu.kotatsu.finder.ui.FinderViewModel
import org.koitharu.kotatsu.list.ui.model.EmptyState
import org.koitharu.kotatsu.local.data.input.LocalMangaParser
import org.koitharu.kotatsu.main.ui.MainActivity
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.reader.data.BiggerWritingStorage
import org.koitharu.kotatsu.reader.ui.ReaderActivity
import org.koitharu.kotatsu.reader.ui.ReaderViewModel
import org.koitharu.kotatsu.reader.ui.config.ReaderConfigSheet
import org.koitharu.kotatsu.reader.ui.pager.webtoon.WebtoonRecyclerView
import org.koitharu.kotatsu.search.ui.suggestion.adapter.SearchSuggestionAdapter
import org.koitharu.kotatsu.search.ui.suggestion.model.SearchSuggestionItem
import org.koitharu.kotatsu.settings.EInkSettingsFragment
import org.koitharu.kotatsu.settings.SettingsActivity
import org.koitharu.kotatsu.settings.sources.catalog.SourcesCatalogActivity
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/**
 * Opens the screens this fork changes, at the size of a Boox Go 7, and leaves pictures of them in build/screens. There is
 * no network here, so they only have what the app itself comes with.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The app has a build of it for Android, which takes the place of the one for tests and does not run here
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], qualifiers = "w674dp-h896dp-port-notnight-300dpi")
class ScreensTest {

	private val context: Context
		get() = ApplicationProvider.getApplicationContext()

	private val settings: AppSettings
		get() = EntryPointAccessors.fromApplication(context, BaseActivityEntryPoint::class.java).settings

	@Before
	fun skipIntroductions() {
		context.getSharedPreferences("community", Context.MODE_PRIVATE).edit(commit = true) {
			putBoolean("onboarded", true)
		}
	}

	@Test
	fun `the main screen has the three tabs and nothing but greys`() {
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				val welcome = activity.supportFragmentManager.fragments.filterIsInstance<DialogFragment>()
				welcome.forEach { sheet ->
					assertLooksRight(checkNotNull(sheet.dialog?.window).decorView, "welcome")
					sheet.dismissNow()
				}
				val nav = activity.findViewById<com.google.android.material.navigation.NavigationBarView>(R.id.bottomNav)
				assertEquals(
					listOf(R.id.nav_history, R.id.nav_favorites, R.id.nav_sources),
					List(nav.menu.size()) { nav.menu.getItem(it).itemId },
				)
				nav.selectedItemId = R.id.nav_sources
			}
			settle()
			scenario.onActivity { assertLooksRight(it.window.decorView, "main") }
		}
	}

	@Test
	fun `the content filters can be opened and changed`() {
		ActivityScenario.launch(SourcesCatalogActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				assertLooksRight(activity.window.decorView, "catalog")
				assertEquals(listOf("es", "en"), settings.contentLanguages)
				activity.router.showContentFilterSheet()
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<ContentFilterSheet>().single()
				val root = sheet.requireView()
				assertLooksRight(checkNotNull(sheet.dialog?.window).decorView, "content_filters")
				assertFalse(settings.isNsfwContentDisabled)
				assertTrue(settings.isEmptyMangaHidden)
				root.findViewById<View>(R.id.switch_adult).performClick()
				assertTrue(settings.isNsfwContentDisabled)
				root.findViewById<View>(R.id.switch_empty).performClick()
				assertFalse(settings.isEmptyMangaHidden)
				root.findViewById<ViewGroup>(R.id.chips_languages).getChildAt(0).performClick()
				assertEquals(listOf("en"), settings.contentLanguages)
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<ContentFilterSheet>().single()
				sheet.requireView().findViewById<ViewGroup>(R.id.chips_languages).getChildAt(0).performClick()
				assertEquals("picked last, so it goes last", listOf("en", "es"), settings.contentLanguages)
			}
			settle()
		}
	}

	@Test
	fun `the finder can be filled in`() {
		ActivityScenario.launch(FinderActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				assertLooksRight(activity.window.decorView, "finder")
				val list = activity.findViewById<RecyclerView>(R.id.recyclerView)
				checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView.performClick()
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<FinderFilterSheet>().single()
				val root = sheet.requireView()
				val draft = ViewModelProvider(activity)[FinderViewModel::class.java].draft
				assertEquals("nothing is picked for anybody", FinderQuery(), draft.value)
				root.findViewById<ViewGroup>(R.id.chips_romance).getChildAt(RomanceLevel.PAYS_OFF.ordinal).performClick()
				root.findViewById<View>(R.id.switch_adult_cast).performClick()
				val genres = root.findViewById<ViewGroup>(R.id.chips_genres)
				val themes = FinderTheme.of(FinderTheme.Group.GENRE)
				genres.getChildAt(themes.indexOf(FinderTheme.ISEKAI)).performClick()
				repeat(2) { genres.getChildAt(themes.indexOf(FinderTheme.HORROR)).performClick() }
				val expected = FinderQuery(
					romance = RomanceLevel.PAYS_OFF,
					isAdultCast = true,
					wanted = setOf(FinderTheme.ISEKAI),
					unwanted = setOf(FinderTheme.HORROR),
				)
				assertEquals(expected, draft.value)
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<FinderFilterSheet>().single()
				val window = checkNotNull(sheet.dialog?.window)
				assertLooksRight(window.decorView, "finder_filters")
				sheet.requireView().findViewById<NestedScrollView>(R.id.scrollView).run { scrollTo(0, getChildAt(0).height) }
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<FinderFilterSheet>().single()
				assertLooksRight(checkNotNull(sheet.dialog?.window).decorView, "finder_filters_end")
				sheet.requireView().findViewById<View>(R.id.button_reset).performClick()
				assertEquals(FinderQuery(), ViewModelProvider(activity)[FinderViewModel::class.java].draft.value)
				sheet.dismissNow()
			}
		}
	}

	@Test
	fun `the tastes of the reader go into every new search`() {
		ActivityScenario.launch(FinderActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { it.router.showFinderProfileSheet() }
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<FinderProfileSheet>().single()
				val genres = sheet.requireView().findViewById<ViewGroup>(R.id.chips_genres)
				val themes = FinderTheme.of(FinderTheme.Group.GENRE)
				genres.getChildAt(themes.indexOf(FinderTheme.FANTASY)).performClick()
				repeat(2) { genres.getChildAt(themes.indexOf(FinderTheme.HORROR)).performClick() }
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<FinderProfileSheet>().single()
				assertLooksRight(checkNotNull(sheet.dialog?.window).decorView, "finder_profile")
				sheet.dismissNow()
				val viewModel = ViewModelProvider(activity)[FinderViewModel::class.java]
				assertEquals(setOf(FinderTheme.FANTASY), viewModel.profile.value.loved)
				viewModel.editFilters()
				assertEquals(FinderQuery(unwanted = setOf(FinderTheme.HORROR)), viewModel.draft.value)
				viewModel.save("Something calm", FinderQuery(wanted = setOf(FinderTheme.SLOW_LIFE)))
			}
			settle()
			scenario.onActivity { assertLooksRight(it.window.decorView, "finder_with_tastes") }
		}
	}

	/** With no network and no sources nothing is found, so the titles are put there by hand. */
	@Test
	fun `what the finder finds can be read at a glance`() {
		val query = FinderQuery(
			romance = RomanceLevel.PAYS_OFF,
			wanted = setOf(FinderTheme.ISEKAI, FinderTheme.ADVENTURE),
			isAnyEnough = true,
			unwanted = setOf(FinderTheme.HAREM),
		)
		val intent = Intent(context, FinderActivity::class.java)
			.putExtra(AppRouter.KEY_QUERY, FinderStorage.json.encodeToString(FinderQuery.serializer(), query))
		ActivityScenario.launch<FinderActivity>(intent).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				assertLooksRight(activity.window.decorView, "finder_no_sources")
				val list = activity.findViewById<RecyclerView>(R.id.recyclerView)
				val state = (list.adapter as FinderAdapter).items.single() as EmptyState
				assertEquals("nothing says what is missing", R.string.no_manga_sources, state.textPrimary)
				(list.adapter as FinderAdapter).items = List(8) { i -> finderTitle(i, query) }
			}
			settle()
			scenario.onActivity { activity ->
				assertLooksRight(activity.window.decorView, "finder_results")
				val list = activity.findViewById<RecyclerView>(R.id.recyclerView)
				val start = list.computeVerticalScrollOffset()
				activity.press(KeyEvent.KEYCODE_PAGE_DOWN)
				assertTrue("the page buttons do nothing", list.computeVerticalScrollOffset() > start)
			}
		}
	}

	private fun finderTitle(i: Int, query: FinderQuery) = FinderTitleModel(
		title = FinderTitle(
			id = i.toLong(),
			title = if (i % 3 == 1) "A Title That Is Long Enough to Need a Second Line of Its Own on a Screen of This Size" else "Title $i",
			names = emptyList(),
			coverUrl = null,
			description = "Two people meet on the road and decide to go on together. ".repeat(6),
			authors = emptyList(),
			year = 2015 + i,
			type = FinderType.MANHWA,
			status = FinderStatus.COMPLETED,
			rating = 84f,
			chapters = 103,
			isExplicit = false,
			genres = setOf("romance", "fantasy", "adventure", "josei", "drama"),
			tags = emptyList(),
		),
		match = if (i == 2) {
			null
		} else {
			FinderMatch(
				manga = Manga(
					id = i.toLong(),
					title = "Title $i",
					altTitles = emptySet(),
					url = "",
					publicUrl = "",
					rating = 0f,
					contentRating = null,
					coverUrl = null,
					tags = emptySet(),
					state = null,
					authors = emptySet(),
					source = MangaSource("MANGADEX"),
				),
				chapters = if (i == 0) 98 else 110,
				language = "es",
			)
		},
		wanted = query.wanted,
	)

	@Test
	fun `words that are filters lead from the search bar to the finder`() {
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				activity.supportFragmentManager.fragments.filterIsInstance<DialogFragment>().forEach { it.dismissNow() }
				activity.findViewById<SearchView>(R.id.search_view).show()
			}
			settle()
			scenario.onActivity { activity ->
				assertEquals(listOf(null), activity.finderSuggestions())
				activity.findViewById<SearchView>(R.id.search_view).editText.setText("isekai romance terminado")
			}
			settle()
			scenario.onActivity { activity ->
				val expected = FinderQuery(
					wanted = setOf(FinderTheme.ISEKAI, FinderTheme.ROMANCE),
					statuses = setOf(FinderStatus.COMPLETED),
				)
				assertEquals(listOf(expected), activity.finderSuggestions())
				// Without the page it covers
				assertLooksRight(activity.findViewById(R.id.search_view), "search_finder")
				activity.findViewById<SearchView>(R.id.search_view).editText.setText("Horimiya")
			}
			settle()
			scenario.onActivity { assertEquals(emptyList<FinderQuery?>(), it.finderSuggestions()) }
		}
	}

	private fun MainActivity.finderSuggestions(): List<FinderQuery?> {
		val adapter = findViewById<RecyclerView>(R.id.recyclerView_search).adapter as SearchSuggestionAdapter
		return adapter.items.filterIsInstance<SearchSuggestionItem.Finder>().map { it.query }
	}

	@Test
	fun `the page buttons turn a list by a screen and back`() {
		ActivityScenario.launch(SourcesCatalogActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				val list = activity.findViewById<RecyclerView>(R.id.recyclerView)
				assertTrue("nothing to scroll", list.canScrollVertically(1))
				val start = list.computeVerticalScrollOffset()
				activity.press(KeyEvent.KEYCODE_PAGE_DOWN)
				val turned = list.computeVerticalScrollOffset() - start
				assertTrue("moved by $turned of ${list.height}", turned in list.height / 2..list.height)
				activity.press(KeyEvent.KEYCODE_PAGE_UP)
				assertEquals(start, list.computeVerticalScrollOffset())
			}
		}
	}

	@Test
	fun `the settings open`() {
		ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				assertLooksRight(activity.window.decorView, "settings")
				activity.openFragment(EInkSettingsFragment::class.java, null, isFromRoot = true)
			}
			settle()
			scenario.onActivity { activity ->
				assertLooksRight(activity.window.decorView, "settings_eink")
				assertNotNull(settings.eInkContrast)
			}
		}
	}

	@Test
	fun `the page buttons turn pages in the reader`() {
		read(comic(pages = 5, width = 800, height = 1200)) { scenario ->
			scenario.onActivity { activity ->
				assertEquals(0, activity.page)
				activity.press(KeyEvent.KEYCODE_PAGE_DOWN)
			}
			settle()
			scenario.onActivity { activity ->
				assertEquals(1, activity.page)
				activity.press(KeyEvent.KEYCODE_PAGE_DOWN)
			}
			settle()
			scenario.onActivity { activity ->
				assertEquals(2, activity.page)
				assertLooksRight(activity.window.decorView, "reader")
				activity.press(KeyEvent.KEYCODE_PAGE_UP)
			}
			settle()
			scenario.onActivity { assertEquals(1, it.page) }
		}
	}

	@Test
	fun `the page buttons go down a webtoon at once`() {
		read(comic(pages = 3, width = 800, height = 8000)) { scenario ->
			scenario.onActivity { activity ->
				val strip = activity.findViewById<View>(R.id.recyclerView)
				assertTrue("opened as $strip", strip is WebtoonRecyclerView)
				strip as WebtoonRecyclerView
				strip.isFocusable = true
				strip.requestFocus()
				val start = strip.computeVerticalScrollOffset()
				val height = strip.height
				activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN))
				activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN))
				assertEquals("not an animation", RecyclerView.SCROLL_STATE_IDLE, strip.scrollState)
				// A part of the last screen stays, to go on reading from
				assertEquals(height * 9 / 10, strip.computeVerticalScrollOffset() - start)
			}
		}
	}

	@Test
	fun `bigger writing is chosen for one webtoon`() {
		read(comic(pages = 3, width = 800, height = 8000)) { scenario ->
			scenario.onActivity { it.router.showReaderConfigSheet(ReaderMode.WEBTOON) }
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<ReaderConfigSheet>().single()
				assertLooksRight(checkNotNull(sheet.dialog?.window).decorView, "reader_options")
				val switch = sheet.requireView().findViewById<CompoundButton>(R.id.switch_bigger_writing)
				assertTrue(switch.isShown)
				assertFalse(switch.isChecked)
				val storage = BiggerWritingStorage(context)
				val mangaId = checkNotNull(ViewModelProvider(activity)[ReaderViewModel::class.java].getMangaOrNull()).id
				switch.performClick()
				assertTrue(storage.isEnabledFor(mangaId))
				assertFalse(storage.isEnabledFor(mangaId + 1))
				switch.performClick()
				assertFalse(storage.isEnabledFor(mangaId))
				sheet.requireView().findViewById<View>(R.id.button_vertical).performClick()
				assertFalse("only a webtoon is turned like that", switch.isShown)
			}
		}
	}

	@Test
	fun `dialogs can be read`() {
		ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				val dialog = buildAlertDialog(activity) {
					setTitle(R.string.content_filters)
					setMessage(R.string.suggestions_summary)
					setPositiveButton("A long answer to the question") { _, _ -> }
					setNegativeButton(android.R.string.cancel, null)
				}
				dialog.show()
				shadowOf(Looper.getMainLooper()).idle()
				assertLooksRight(checkNotNull(dialog.window).decorView, "dialog")
				dialog.dismiss()
				val actions = BigButtonsAlertDialog.Builder(activity)
					.setTitle(R.string.suggestions_enable_prompt)
					.setPositiveButton(R.string.enable) { _, _ -> }
					.setNegativeButton(R.string.no_thanks)
					.setNeutralButton(android.R.string.cancel)
					.create()
				actions.show()
				shadowOf(Looper.getMainLooper()).idle()
				val decor = checkNotNull(ShadowDialog.getLatestDialog().window).decorView
				assertLooksRight(decor, "dialog_big_buttons")
				actions.dismiss()
			}
		}
	}

	private val ReaderActivity.page: Int?
		get() = ViewModelProvider(this)[ReaderViewModel::class.java].getCurrentState()?.page

	private fun read(file: File, block: (ActivityScenario<ReaderActivity>) -> Unit) {
		val manga = runBlocking { LocalMangaParser(file).getManga(withDetails = true).manga }
		val intent = ReaderIntent.Builder(context).manga(manga).build().intent
		ActivityScenario.launch<ReaderActivity>(intent).use { scenario ->
			settle()
			block(scenario)
		}
	}

	/** A folder and not an archive: the library that reads those does not take the path separators of Windows. */
	private fun comic(pages: Int, width: Int, height: Int): File {
		val folder = File(checkNotNull(context.getExternalFilesDir("manga")), "Test $width x $height")
		folder.mkdirs()
		for (i in 1..pages) {
			val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
			val canvas = Canvas(bitmap)
			canvas.drawColor(Color.WHITE)
			canvas.drawText("Page $i", 100f, 300f, Paint().apply { textSize = 100f })
			File(folder, "%03d.png".format(i)).outputStream().use {
				bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
			}
		}
		return folder
	}

	private fun AppCompatActivity.press(keyCode: Int) {
		dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
		dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
		shadowOf(Looper.getMainLooper()).idle()
	}

	/** Work goes back and forth between the main thread and others, which the main thread here does not wait for. */
	private fun settle() {
		repeat(SETTLE_STEPS) {
			shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(SETTLE_STEP_MS))
			Thread.sleep(SETTLE_STEP_MS)
		}
		shadowOf(Looper.getMainLooper()).idle()
	}

	private fun assertLooksRight(view: View, name: String) {
		val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
		val metrics = view.resources.displayMetrics
		view.draw(BooxCanvas(bitmap, metrics.widthPixels, metrics.heightPixels))
		val file = File("build/screens/$name.png")
		file.parentFile?.mkdirs()
		file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
		var tinted = 0
		for (x in 0 until bitmap.width step 3) {
			for (y in 0 until bitmap.height step 3) {
				val color = bitmap[x, y]
				val r = color shr 16 and 0xff
				val g = color shr 8 and 0xff
				val b = color and 0xff
				if (maxOf(r, g, b) - minOf(r, g, b) > MAX_TINT) tinted++
			}
		}
		assertEquals("tinted points on $name", 0, tinted)
		val unreadable = view.texts().filter { bitmap.contrastIn(it.firstLineIn(view)) < MIN_CONTRAST }
		assertEquals("text that does not stand out on $name", emptyList<String>(), unreadable.map { "${it.text}" })
	}

	private fun View.texts(): List<TextView> = when {
		visibility != View.VISIBLE || alpha == 0f -> emptyList()
		this is TextView -> if (text.isNullOrBlank() || width == 0 || height == 0) emptyList() else listOf(this)
		this is ViewGroup -> children.flatMap { it.texts() }.toList()
		else -> emptyList()
	}

	/** Only the line and not the whole view, as what is around a button would stand out from the button. */
	private fun TextView.firstLineIn(root: View): Rect {
		val visible = Rect()
		val lines = layout
		if (lines == null || !getLocalVisibleRect(visible)) return Rect()
		// Both of these count from where the text is scrolled to
		val left = totalPaddingLeft
		val top = totalPaddingTop
		val isInSight = visible.intersect(
			left + lines.getLineLeft(0).toInt(),
			top + lines.getLineTop(0),
			left + lines.getLineRight(0).toInt(),
			top + lines.getLineBottom(0),
		)
		if (!isInSight) return Rect()
		val own = IntArray(2).also(::getLocationInWindow)
		val base = IntArray(2).also(root::getLocationInWindow)
		visible.offset(own[0] - base[0] - scrollX, own[1] - base[1] - scrollY)
		return visible
	}

	/** How far apart the lightest and the darkest points are, or as far as can be if there is nothing in sight. */
	private fun Bitmap.contrastIn(bounds: Rect): Int {
		if (!bounds.intersect(0, 0, width, height) || bounds.height() < MIN_TEXT_HEIGHT) return 0xff
		var darkest = 0xff
		var lightest = 0
		for (x in bounds.left until bounds.right) {
			for (y in bounds.top until bounds.bottom) {
				val green = Color.green(this[x, y])
				darkest = minOf(darkest, green)
				lightest = maxOf(lightest, green)
			}
		}
		return lightest - darkest
	}

	companion object {

		private const val SETTLE_STEPS = 15
		private const val SETTLE_STEP_MS = 100L
		private const val MAX_TINT = 8
		private const val MIN_CONTRAST = 100
		private const val MIN_TEXT_HEIGHT = 16

		@JvmStatic
		@BeforeClass
		fun setUpEnvironment() {
			// The reader asks its activity for the display, which there is none of here otherwise
			System.setProperty("robolectric.createActivityContexts", "true")
			// No network
			for (scheme in arrayOf("http", "https")) {
				System.setProperty("$scheme.proxyHost", "127.0.0.1")
				System.setProperty("$scheme.proxyPort", "1")
			}
		}
	}
}
