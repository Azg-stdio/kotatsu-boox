package org.koitharu.kotatsu.reader.ui.pager.webtoon

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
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
import org.koitharu.kotatsu.reader.domain.StripPlanner
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The strip of [WebtoonScreenTurnerTest], but each screen gets a width of its own. Rows are those of the strip at its full
 * width, wherever it is on the screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The app has a build of it for Android, which takes the place of the one for tests and does not run here
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], application = Application::class)
class WebtoonScreenFitterTest {

	private lateinit var activity: Activity
	private lateinit var frame: WebtoonScalingFrame
	private lateinit var strip: WebtoonRecyclerView
	private lateinit var fitter: WebtoonScreenFitter
	private var limits: StripPlanner.Limits? = StripPlanner.Limits.WHOLE_WIDTH
	private var isTurnedAtGaps = true
	private var panels = listOf(0..900, 1100..2300, 2360..6000, 9900..11000)

	/** Where each page starts, and where the last ends. */
	private val pages = listOf(0, 1400, 5200, 7000, 11000)
	private var loaded = pages.size - 1
	private var sides = 0

	@Before
	fun open() {
		activity = Robolectric.buildActivity(Activity::class.java).setup().get()
		frame = WebtoonScalingFrame(activity)
		strip = WebtoonRecyclerView(activity)
		strip.layoutManager = WebtoonLayoutManager(activity)
		strip.itemAnimator = null
		frame.addView(strip, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
		frame.isZoomEnable = true
		val turner = WebtoonScreenTurner(strip) { isTurnedAtGaps && frame.zoom <= 1f }
		strip.addItemDecoration(turner)
		fitter = WebtoonScreenFitter(frame, strip, turner, { limits }, { USUAL_ZOOM })
		strip.screenTurner = fitter
	}

	private fun show() {
		frame.zoom = USUAL_ZOOM
		strip.adapter = PagesAdapter()
		activity.setContentView(frame, ViewGroup.LayoutParams(WIDTH, HEIGHT))
		settle()
		fitter.onPageReady()
		settle()
	}

	@Test
	fun `a screen is as wide as its panels allow`() {
		show()
		assertRow(0, at = 0)
		assertEquals("the first two panels", HEIGHT / (2300f + MARGIN), frame.zoom, 0.01f)
		val picture = draw()
		assertTrue(isPicture(picture, y(2290)))
		for (y in y(2310)..HEIGHT - 1) {
			assertFalse("the third panel shows at $y", isPicture(picture, y))
		}
		turn(isForward = true)
		assertRow(2360 - MARGIN, at = 0)
		assertTrue("${frame.zoom}", frame.zoom > 0.9f)
	}

	@Test
	fun `nothing is laid out to turn a screen`() {
		show()
		assertEquals(HEIGHT * 2, strip.height)
		val zooms = HashSet<Float>()
		repeat(5) {
			turn(isForward = true)
			zooms += frame.zoom
			assertEquals(HEIGHT * 2, strip.height)
		}
		assertTrue("$zooms", zooms.size > 1)
	}

	@Test
	fun `the whole strip is shown and nothing is skipped but blank space`() {
		show()
		var read = 0
		for (i in 0 until 20) {
			val first = row(0f)
			val from = maxOf(first, 0f)
			assertTrue("from $read to $from", (read + 5..from.toInt() - 5).none { row -> panels.any { row in it } })
			val picture = draw()
			var last = HEIGHT - 1
			while (!isPicture(picture, last)) last--
			read = maxOf(read, row(last.toFloat()).toInt())
			val before = frame.zoom to first
			turn(isForward = true)
			if (before == frame.zoom to row(0f)) break
		}
		assertEquals("the last panel was shown to its end", 11000f, read.toFloat(), 10f)
	}

	@Test
	fun `going back shows the same screens`() {
		show()
		val screens = ArrayList<Pair<Float, Float>>()
		repeat(9) {
			screens += frame.zoom to row(0f)
			turn(isForward = true)
		}
		for ((zoom, row) in screens.distinct().dropLast(1).asReversed()) {
			turn(isForward = false)
			assertEquals(zoom, frame.zoom, 0.001f)
			assertEquals(row, row(0f), 8f)
		}
		turn(isForward = false)
		assertRow(0, at = 0)
	}

	@Test
	fun `what does not fill the last screen is in the middle of it`() {
		show()
		repeat(12) { turn(isForward = true) }
		assertEquals(1f, frame.zoom, 0f)
		val above = y(9900)
		val below = HEIGHT - y(11000)
		assertTrue("$above above and $below below", above > 200 && abs(above - below) < 60)
		val picture = draw()
		assertTrue(isPicture(picture, above + 20))
		assertFalse(isPicture(picture, above - 60))
		turn(isForward = false)
		assertTrue("${row(0f)}", row(0f) < 6000f)
	}

	@Test
	fun `moving by hand gives back an ordinary strip`() {
		show()
		turn(isForward = true)
		turn(isForward = true)
		assertTrue("in the middle of a tall page", row(0f) > 2400f && row(0f) < 5000f)
		val zoom = frame.zoom
		val before = row(0f)
		strip.nestedScrollBy(0, 40)
		settle()
		assertFalse(frame.isFitted)
		assertEquals(zoom, frame.zoom, 0.001f)
		assertEquals(before + 40, row(0f), 4f)
		assertEquals(HEIGHT / zoom, strip.height.toFloat(), 4f)
		fitter.onPageReady()
		assertFalse("and it stays that way", frame.isFitted)
		turn(isForward = true)
		assertTrue(frame.isFitted)
		assertTrue(row(0f) > before + 40)
	}

	@Test
	fun `nothing moves when a screen in the middle is taken by hand`() {
		panels = listOf(0..1600, 2400..3300, 4200..7800, 9900..11000)
		show()
		turn(isForward = true)
		assertTrue("in the middle: ${y(2400)}", y(2400) > 200 && isPicture(draw(), y(2420)))
		assertFalse("covered", isPicture(draw(), 4))
		val before = row(HEIGHT / 2f)
		strip.nestedScrollBy(0, -8)
		settle()
		assertFalse(frame.isFitted)
		assertEquals(before - 8, row(HEIGHT / 2f), 6f)
	}

	@Test
	fun `zooming by hand starts from what is on the screen`() {
		show()
		turn(isForward = true)
		val before = row(0f)
		frame.onFitInterrupted?.invoke()
		settle()
		assertFalse(frame.isFitted)
		assertEquals(before, row(0f), 4f)
		turn(isForward = false)
		assertTrue(frame.isFitted)
		assertTrue(row(0f) < before)
	}

	@Test
	fun `going back after moving by hand ends where that was`() {
		show()
		turn(isForward = true)
		strip.nestedScrollBy(0, 8)
		settle()
		turn(isForward = false)
		assertRow(0, at = 0, tolerance = 20)
		assertTrue(isPicture(draw(), y(2290)))
	}

	@Test
	fun `waits for a page as an ordinary strip`() {
		loaded = 1
		show()
		assertFalse(frame.isFitted)
		assertEquals(USUAL_ZOOM, frame.zoom, 0.001f)
		assertEquals(HEIGHT / USUAL_ZOOM, strip.height.toFloat(), 4f)
		turn(isForward = true)
		assertFalse(frame.isFitted)
		assertTrue(row(0f) > 1000f)
		turn(isForward = false)
		assertEquals(0f, row(0f), 4f)
	}

	@Test
	fun `turns at the usual width when that is asked for`() {
		show()
		assertTrue(frame.isFitted)
		limits = null
		fitter.refit()
		settle()
		assertFalse(frame.isFitted)
		assertEquals(USUAL_ZOOM, frame.zoom, 0.001f)
		assertRow(0, at = 0)
		turn(isForward = true)
		assertEquals(USUAL_ZOOM, frame.zoom, 0.001f)
		assertRow(2360 - MARGIN, at = 0, tolerance = 30)
		limits = StripPlanner.Limits.WHOLE_WIDTH
		fitter.refit()
		settle()
		assertTrue(frame.isFitted)
		assertRow(2360 - MARGIN, at = 0, tolerance = 30)
		isTurnedAtGaps = false
		limits = null
		assertFalse("has to be scrolled", fitter.turn(isForward = true))
	}

	@Test
	fun `bigger writing leaves out empty sides`() {
		sides = 300
		limits = StripPlanner.Limits.BIGGER_WRITING
		show()
		assertTrue("${frame.zoom}", frame.zoom > 1.3f)
		val picture = draw()
		assertTrue("the panel is in the middle", isPicture(picture, y(400)))
		val left = strip.translationX + strip.pivotX * (1 - frame.zoom)
		assertTrue("its left side is there", left + sides * frame.zoom >= 0f)
		assertTrue("and its right side", left + (WIDTH - sides) * frame.zoom <= WIDTH)
		// On to the tall panel, which fills the screen
		while (row(0f) < 2300f) turn(isForward = true)
		val before = row(0f)
		assertTrue("${frame.zoom}", frame.zoom > 1.3f)
		assertTrue(isPicture(draw(), HEIGHT - 4))
		strip.nestedScrollBy(0, 40)
		settle()
		assertFalse(frame.isFitted)
		assertTrue("as wide as before", frame.zoom > 1.3f)
		assertEquals(before + 40, row(0f), 6f)
		assertEquals(HEIGHT, strip.height)
	}

	@Test
	fun `fits again when the screen is turned around`() {
		show()
		turn(isForward = true)
		val before = row(0f)
		activity.setContentView(FrameLayout(activity))
		(frame.parent as? ViewGroup)?.removeView(frame)
		activity.setContentView(frame, ViewGroup.LayoutParams(WIDTH, HEIGHT * 3 / 4))
		settle()
		assertTrue(frame.isFitted)
		assertEquals(HEIGHT * 3 / 4 * 2, strip.height)
		assertEquals(before, row(0f), 8f)
	}

	@Test
	fun `tells which pages are on the screen and not only laid out`() {
		val seen = ArrayList<IntRange>()
		strip.addOnPageScrollListener(
			object : WebtoonRecyclerView.OnWebtoonScrollListener {
				override fun onScrollChanged(recyclerView: WebtoonRecyclerView, dy: Int, firstVisiblePosition: Int, lastVisiblePosition: Int) {
					seen += firstVisiblePosition..lastVisiblePosition
				}
			},
		)
		show()
		assertEquals(0..1, seen.last())
		turn(isForward = true)
		assertEquals("the page after it is laid out by now", 1..1, seen.last())
	}

	private fun turn(isForward: Boolean) {
		assertTrue(fitter.turn(isForward))
		settle()
	}

	private fun settle() = repeat(3) {
		shadowOf(Looper.getMainLooper()).idle()
		draw()
		// A device also draws the pages next to the screen, which is what gets them ready
		strip.children.forEach { it.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) }
	}

	/** Which row of the strip is at a height of the screen. */
	private fun row(y: Float): Float {
		val page = strip.children.first { it.bottom > 0 && it.height > 0 }
		val top = strip.translationY + strip.pivotY * (1 - strip.scaleY)
		return pages[strip.getChildAdapterPosition(page)] - page.contentTop() + (y - top) / strip.scaleY
	}

	private fun y(row: Int) = ((row - row(0f)) * frame.zoom).toInt()

	/** The height of a page is rounded down, so where things are is off by a pixel after a few of them. */
	private fun assertRow(expected: Int, at: Int, tolerance: Int = 8) {
		assertEquals(expected.toFloat(), row(at.toFloat()), tolerance.toFloat())
	}

	private fun draw(): Bitmap {
		val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
		bitmap.eraseColor(Color.WHITE)
		frame.draw(Canvas(bitmap))
		return bitmap
	}

	private fun isPicture(bitmap: Bitmap, y: Int) = (580 until 680).map { bitmap[it, y] }.distinct().size > 1

	private fun drawPage(position: Int): Bitmap {
		val top = pages[position]
		val bitmap = Bitmap.createBitmap(WIDTH / 2, (pages[position + 1] - top) / 2, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(Color.WHITE)
		canvas.scale(0.5f, 0.5f)
		canvas.translate(0f, -top.toFloat())
		val paint = Paint()
		for (panel in panels) {
			for (x in sides until WIDTH - sides step 20) {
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
			val page = WebtoonFrameLayout(parent.context)
			page.layoutParams = RecyclerView.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			)
			val image = WebtoonImageView(parent.context)
			image.id = R.id.ssiv
			page.addView(
				image,
				FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
			)
			return object : RecyclerView.ViewHolder(page) {}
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
		const val USUAL_ZOOM = 0.7f
	}
}
