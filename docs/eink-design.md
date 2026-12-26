# Screens for e-ink

How the screens of this app are made for a black and white Boox, and what the Boox does to them. Read it before adding or
changing a screen. Paths are under `app/src/main/res` for resources and `app/src/main/kotlin/org/koitharu/kotatsu` for
code.

## The device

Onyx Boox Go 7, Android 13. The screen is 1264 x 1680 pixels at 300 dpi, which is 674 x 896 dp upright. That is as wide
as a small tablet, so a single column of text or buttons looks stretched. The device is set to a text size of 0.85.

## Colours

There are four, in `values/colors_eink.xml`. The dark version in `values-night` swaps them.

| Colour | Light | For |
| --- | --- | --- |
| `eink_ink` | `#000000` | Text, icons, outlines, the background of the main button |
| `eink_paper` | `#FFFFFF` | Every surface, and text on ink |
| `eink_fill` | `#D6D6D6` | What has to read as filled in with text on it: a selected item, a tonal button |
| `eink_line` | `#555555` | Disabled text, hints, secondary outlines |

Use theme attributes and not these names, because the other colour schemes still work. `values/themes_eink.xml` maps every
Material colour to one of the four:

- `colorPrimary` is ink and `colorOnPrimary` is paper. `colorSecondaryContainer` is fill, with ink on it.
- All the `colorSurface...` attributes are the same white. One surface on another cannot be seen without a line.
- `colorError` is ink as well, so an error needs an icon or words.
- `colorRating` and `colorCurrentChapter` are ours, for what used to be a fixed yellow or green.

## Lines instead of shades

- Cards and buttons: `?attr/surfaceStrokeWidth` with `?attr/colorOutline`. It is 1dp here and 0dp in the other schemes.
- Sheets and dialogs: `@dimen/eink_sheet_stroke`, 2dp. The theme and `BaseAdaptiveSheet` add it by themselves.
- No elevation, shadows, ripples, gradients or blur.

## Movement

- Nothing may need an animation to be understood or to finish. Ask `Context.isAnimationsEnabled` first. `EInkMode` makes
  all animators of the app end at once.
- Go to a place in a list at once, not with `smoothScrollToPosition`.
- Every change on the screen is a visible flash. Put changes together, and do not update a list for each small one.

## Page buttons

`ScreenPager` moves the largest list on a screen by a screenful, and stops at a whole row unless a row is taller than half
the screen. `BaseActivity` and `BaseAdaptiveSheet` call it, so a screen or sheet made from those needs nothing more. It
takes the page keys, and the volume keys too if those are set to turn pages, which they are by default.

It only knows `RecyclerView`, `NestedScrollView` and `ScrollView`. A list made with Compose does not turn.

The strip of a webtoon has its own: `WebtoonScreenTurner` ends each screen at a gap between two panels and covers what is
after it, which comes next. `StripScreen` looks for that gap in a small copy of the screen. `WebtoonScreenFitter` is used
instead of it when the width can change from screen to screen: `StripPlanner` chooses the ends and widths of several screens
at once, and the strip is laid out two screens tall to see that far. Turning only moves and scales it, so that the Boox draws
once. Code that asks for the height of the strip mostly wants `heightOnScreen`. All of this only works with animations off. A
strip jumps and does not glide, as each step of the movement would leave a ghost.

## What the Boox does to an app

These were found on a Go 7 and cannot be seen on a phone.

**It paints wide shapes black.** The "app optimisation" of the Boox is on by default. It replaces the colour filter of
every filled rectangle, with round corners or without, that is at least an eighth of the screen wide (158 pixels, 84dp) or
tall (210 pixels, 112dp). Android colours a tinted background with that filter, so the tint is lost and the colour below
it shows. For a Material button that is black, under black text.

| You are making | Do this |
| --- | --- |
| A button in a layout | Nothing. `EInkViewInflater` takes care of it |
| A `MaterialButton` or floating button in code | Call `EInkShapes.protect(button)`, after setting its corners |
| A background | Put the colour in the `<solid>` of the drawable. No `backgroundTint`, unless it always stays small |
| A card or a chip | Nothing. They are not coloured with a filter. Do not use `EInkShapes` on a card: it needs its shape to clip what is in it |

**It does not dim the screen behind a dialog**, so a dialog without an outline runs into the page. Make dialogs with
`buildAlertDialog` or `BigButtonsAlertDialog`, which have one.

**It freezes apps.** The app was frozen after it was first installed and after a restart. It then has no screen to open,
and `adb` says "No activities found". `adb shell pm enable io.github.kotatsu.boox` brings it back.

## Checking a screen

1. Add it to `ScreensTest` with `assertLooksRight(view, name)`. The test draws like a Boox does (`BooxCanvas`) and fails if
   anything has a tint, or if text does not stand out from what is behind it.
2. Look at the picture in `app/build/screens`. The test does not see text that is cut off, things that are not aligned, or
   two surfaces with no line between them.
3. On the device, `adb exec-out screencap -p > screen.png` shows what the Boox drew, black buttons included. It does not
   show ghosting or how the greys look on the real screen.

## Not known yet

- Which keys the page buttons of the Go 7 send. They seem to be the volume keys, but no press has been recorded.
- How the contrast presets look on real pages.
- Whether opening the app from the Apps screen of the Boox is enough to unfreeze it.
