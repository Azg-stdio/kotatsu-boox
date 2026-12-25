package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.graphics.get
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.davemorrissey.labs.subscaleview.ImageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koitharu.kotatsu.R
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * Turns a strip like those of a webtoon: cut into pages wherever it happened to be, with a panel that does not fit on the
 * first screen, one taller than the screen, and a long stretch of nothing. Pages are shown at twice their size.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The app has a build of it for Android, which takes the place of the one for tests and does not run here
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], application = Application::class)
class WebtoonScreenTurnerTest {

	private lateinit var activity: Activity
	private lateinit var strip: WebtoonRecyclerView
	private lateinit var turner: WebtoonScreenTurner
	private var isEnabled = true
	private val panels = listOf(0..900, 1100..2300, 2360..6000, 9900..11000)

	/** Where each page starts, and where the last ends. */
	private val pages = listOf(0, 1400, 5200, 7000, 11000)
	private var loaded = pages.size - 1

	@Before
	fun open() {
		activity = Robolectric.buildActivity(Activity::class.java).setup().get()
		strip = WebtoonRecyclerView(activity)
		strip.layoutManager = WebtoonLayoutManager(activity)
		strip.itemAnimator = null
		turner = WebtoonScreenTurner(strip) { isEnabled }
		strip.screenTurner = turner
		strip.addItemDecoration(turner)
	}

	private fun show() {
		strip.adapter = PagesAdapter()
		repeat(2) {
			strip.measure(exactly(WIDTH), exactly(HEIGHT))
			strip.layout(0, 0, WIDTH, HEIGHT)
			draw()
		}
	}

	@Test
	fun `each screen starts at a panel`() {
		show()
		turn(isForward = true)
		assertAt(1100 - MARGIN)
		turn(isForward = true)
		assertAt(2360 - MARGIN)
	}

	@Test
	fun `what comes next is covered until it is turned to`() {
		show()
		assertTrue("before", isPicture(draw(), 1300))
		turner.onPageReady()
		val first = draw()
		assertTrue(isPicture(first, 800))
		assertFalse("the next panel is covered", isPicture(first, 1300))
		turn(isForward = true)
		val second = draw()
		assertTrue(isPicture(second, 1300 - offset()))
		assertFalse(isPicture(second, 2500 - offset()))
		assertFalse("nothing is repeated, so there is no mark", hasMark(second))
	}

	@Test
	fun `a panel taller than the screen goes on where a mark is`() {
		show()
		repeat(2) { turn(isForward = true) }
		val before = offset()
		assertFalse(hasMark(draw()))
		turn(isForward = true)
		assertAt(before + HEIGHT * 9 / 10)
		val picture = draw()
		assertTrue("not covered", isPicture(picture, HEIGHT - 10))
		assertTrue(hasMark(picture, before + HEIGHT - offset()))
	}

	@Test
	fun `a stretch of nothing is skipped`() {
		show()
		var turns = 0
		while (offset() < 5000 && turns++ < 10) {
			turn(isForward = true)
		}
		turn(isForward = true)
		// The strip ends before the panel gets to the top
		assertAt(11000 - HEIGHT)
		assertTrue(isPicture(draw(), 9950 - offset()))
	}

	@Test
	fun `going back shows the same screens`() {
		show()
		val offsets = ArrayList<Int>()
		repeat(5) {
			offsets += offset()
			turn(isForward = true)
		}
		for (expected in offsets.distinct().asReversed()) {
			turn(isForward = false)
			assertAt(expected)
		}
	}

	@Test
	fun `going back after moving by hand starts at a panel`() {
		show()
		repeat(2) { turn(isForward = true) }
		strip.nestedScrollBy(0, 100)
		turn(isForward = false)
		assertAt(1100 - MARGIN)
	}

	@Test
	fun `moving by hand shows everything`() {
		show()
		turner.onPageReady()
		assertFalse(isPicture(draw(), 1300))
		strip.nestedScrollBy(0, 40)
		assertTrue(isPicture(draw(), 1300))
		turner.onPageReady()
		assertTrue("and it stays that way", isPicture(draw(), 1300))
		turn(isForward = true)
		assertAt(1100 - MARGIN)
		assertTrue("the panel was seen in part", hasMark(draw(), 40 + HEIGHT - offset()))
	}

	@Test
	fun `a page that has not loaded is not a gap`() {
		loaded = 1
		show()
		turn(isForward = true)
		assertAt(HEIGHT * 9 / 10)
	}

	@Test
	fun `covers nothing when turned off`() {
		isEnabled = false
		show()
		turner.onPageReady()
		assertTrue(isPicture(draw(), 1300))
	}

	@Test
	fun `zoomed out, the strip fills the screen and nothing covered shows at its sides`() {
		val frame = WebtoonScalingFrame(strip.context)
		frame.addView(strip, FrameLayout.LayoutParams(WIDTH, FrameLayout.LayoutParams.MATCH_PARENT))
		frame.isZoomEnable = true
		// The setting is read before the screen has been laid out
		frame.zoom = 0.7f
		strip.adapter = PagesAdapter()
		activity.setContentView(frame, ViewGroup.LayoutParams(WIDTH, HEIGHT))
		repeat(3) {
			shadowOf(Looper.getMainLooper()).idle()
			draw()
		}
		assertEquals(HEIGHT / 0.7f, strip.height.toFloat(), 5f)
		assertTrue("the second panel fits by now", isPicture(draw(frame), 2290 * 7 / 10))
		val left = (WIDTH - WIDTH * frame.zoom) / 2
		assertEquals("a side is not in the middle of a pixel", left.roundToInt().toFloat(), left, 0.01f)

		// Ends after the second panel, and the third one goes on to the bottom of the screen
		turn(isForward = true)
		turn(isForward = false)
		val picture = draw(frame)
		assertTrue(isPicture(picture, 2290 * 7 / 10))
		// The height of the strip is rounded down, so the last row of the screen is a little lighter or darker
		for (y in 2350 * 7 / 10 until HEIGHT - 1) {
			for (x in left.roundToInt() - 2..left.roundToInt() + 2) {
				assertEquals("$x, $y", Color.WHITE, picture[x, y])
				assertEquals("${WIDTH - x}, $y", Color.WHITE, picture[WIDTH - x, y])
			}
		}
	}

	@Test
	fun `stays at the end`() {
		show()
		repeat(12) { turn(isForward = true) }
		assertAt(11000 - HEIGHT)
		turn(isForward = false)
		assertTrue("${offset()}", offset() < 11000 - HEIGHT)
	}

	private fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)

	private fun turn(isForward: Boolean) {
		turner.turn(isForward)
		draw()
	}

	/** The height of a page is rounded down, so where things are is off by a pixel after a few of them. */
	private fun assertAt(expected: Int, tolerance: Int = pages.size) {
		assertTrue("expected $expected but was ${offset()}", offset() in expected - tolerance..expected + tolerance)
	}

	private fun offset(): Int {
		val page = strip.children.first { it.bottom > 0 } as WebtoonFrameLayout
		return pages[strip.getChildAdapterPosition(page)] - page.top + page.target.getScroll()
	}

	private fun draw(view: View = strip): Bitmap {
		val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
		bitmap.eraseColor(Color.WHITE)
		view.draw(Canvas(bitmap))
		// A device also draws the pages next to the screen, which is what gets them ready
		strip.children.forEach { it.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) }
		return bitmap
	}

	private fun isPicture(bitmap: Bitmap, y: Int) = (300 until 400).map { bitmap[it, y] }.distinct().size > 1

	/** The picture has no black in it. */
	private fun hasMark(bitmap: Bitmap, y: Int) = bitmap[4, y] == Color.BLACK && bitmap[WIDTH - 5, y] == Color.BLACK

	private fun hasMark(bitmap: Bitmap) = (0 until HEIGHT).any { hasMark(bitmap, it) }

	private fun drawPage(position: Int): Bitmap {
		val top = pages[position]
		val bitmap = Bitmap.createBitmap(WIDTH / 2, (pages[position + 1] - top) / 2, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(Color.WHITE)
		canvas.scale(0.5f, 0.5f)
		canvas.translate(0f, -top.toFloat())
		val paint = Paint()
		for (panel in panels) {
			for (x in 0 until WIDTH step 20) {
				paint.color = if (x / 20 % 2 == 0) Color.rgb(200, 60, 60) else Color.rgb(90, 160, 220)
				canvas.drawRect(x.toFloat(), panel.first.toFloat(), x + 20f, panel.last.toFloat(), paint)
			}
		}
		return bitmap
	}

	private inner class PagesAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

		override fun getItemCount() = pages.size - 1

		override fun getItemViewType(position: Int) = position

		override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
			val frame = WebtoonFrameLayout(parent.context)
			frame.layoutParams = RecyclerView.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			)
			val image = WebtoonImageView(parent.context)
			image.id = R.id.ssiv
			frame.addView(
				image,
				FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
			)
			return object : RecyclerView.ViewHolder(frame) {}
		}

		override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
			if (position < loaded) {
				(holder.itemView as WebtoonFrameLayout).target.setImage(ImageSource.bitmap(drawPage(position)))
			}
		}
	}

	private companion object {

		const val WIDTH = 1264
		const val HEIGHT = 1680
		const val MARGIN = HEIGHT / 4 / 50 * 4
	}
}
