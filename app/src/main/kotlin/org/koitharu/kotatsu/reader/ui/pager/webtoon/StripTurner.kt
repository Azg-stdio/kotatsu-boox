package org.koitharu.kotatsu.reader.ui.pager.webtoon

/** Turns a strip a screen at a time, as if it had pages. */
interface StripTurner {

	/** @return whether it did, or at least knows that there is nothing more. Otherwise the strip has to be scrolled */
	fun turn(isForward: Boolean): Boolean

	/** To be called for every scroll, whoever made it. */
	fun onScrolled()

	/** To be called when a page has been loaded and put in its place, which may be after its screen was turned to. */
	fun onPageReady()

	/** To be called when the strip went to another page without scrolling there. */
	fun onJumped() = Unit
}
