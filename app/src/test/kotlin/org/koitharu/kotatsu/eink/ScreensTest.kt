package org.koitharu.kotatsu.eink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.graphics.get
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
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
import org.koitharu.kotatsu.core.nav.ReaderIntent
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BaseActivityEntryPoint
import org.koitharu.kotatsu.filter.ui.content.ContentFilterSheet
import org.koitharu.kotatsu.local.data.input.LocalMangaParser
import org.koitharu.kotatsu.main.ui.MainActivity
import org.koitharu.kotatsu.reader.ui.ReaderActivity
import org.koitharu.kotatsu.reader.ui.ReaderViewModel
import org.koitharu.kotatsu.reader.ui.pager.webtoon.WebtoonRecyclerView
import org.koitharu.kotatsu.settings.EInkSettingsFragment
import org.koitharu.kotatsu.settings.SettingsActivity
import org.koitharu.kotatsu.settings.sources.catalog.SourcesCatalogActivity
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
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
					assertGreyscale(checkNotNull(sheet.dialog?.window).decorView, "welcome")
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
			scenario.onActivity { assertGreyscale(it.window.decorView, "main") }
		}
	}

	@Test
	fun `the content filters can be opened and changed`() {
		ActivityScenario.launch(SourcesCatalogActivity::class.java).use { scenario ->
			settle()
			scenario.onActivity { activity ->
				assertGreyscale(activity.window.decorView, "catalog")
				assertEquals(listOf("es", "en"), settings.contentLanguages)
				activity.router.showContentFilterSheet()
			}
			settle()
			scenario.onActivity { activity ->
				val sheet = activity.supportFragmentManager.fragments.filterIsInstance<ContentFilterSheet>().single()
				val root = sheet.requireView()
				assertGreyscale(checkNotNull(sheet.dialog?.window).decorView, "content_filters")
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
				assertGreyscale(activity.window.decorView, "settings")
				activity.openFragment(EInkSettingsFragment::class.java, null, isFromRoot = true)
			}
			settle()
			scenario.onActivity { activity ->
				assertGreyscale(activity.window.decorView, "settings_eink")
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
				assertGreyscale(activity.window.decorView, "reader")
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
				activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN))
				activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN))
				assertEquals("not an animation", RecyclerView.SCROLL_STATE_IDLE, strip.scrollState)
				// A part of the last screen stays, to go on reading from
				assertEquals(strip.height * 9 / 10, strip.computeVerticalScrollOffset() - start)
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

	private fun assertGreyscale(view: View, name: String) {
		val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
		view.draw(Canvas(bitmap))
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
	}

	companion object {

		private const val SETTLE_STEPS = 15
		private const val SETTLE_STEP_MS = 100L
		private const val MAX_TINT = 8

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
