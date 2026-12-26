# Kotatsu Boox

A personal fork of [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo), an Android manga reader, for the Onyx
Boox Go 7: a black and white e-ink screen with page buttons. It installs next to the original and shares reading progress
with it through the same sync server. [README.md](README.md) lists what the fork changes for the reader.

## Commands

JDK 21 and Android SDK platform 37. If Gradle picks the wrong Java, set `JAVA_HOME`.

```sh
./gradlew :app:compileDebugKotlin                                      # quickest check that it compiles
./gradlew :app:testDebugUnitTest --tests "*DiscoverRankingTest"        # one test class
./gradlew :app:testDebugUnitTest --tests "*eink.ScreensTest"           # opens the real screens, see below
./gradlew :app:testDebugUnitTest                                       # everything
./gradlew :app:assembleRelease                                         # app/build/outputs/apk/release/app-release.apk
```

- Releases are signed with a key outside the repository, which `signing_properties` in `local.properties` points to. Without
  it a release build gets the debug key of the computer, and cannot update an app that was signed with the other one.
- `ScreensTest` runs the app in Robolectric at the size of a Go 7 and draws it like a Boox does. It fails if anything on a
  screen has a tint or if text does not stand out, and leaves pictures in `app/build/screens`. Look at them after changing a
  screen, and add new screens to it with `assertLooksRight`. There is no network in it, and it cannot decode comic pages
  ("Unsupported image format").

## Working in a fork

Changes from upstream (`git remote upstream`, branch `devel`) have to go on merging. The fork is on the branch `boox`.

- Prefer a new file over editing one from upstream, and keep edits to upstream files small. No reformatting: some files are
  indented with tabs and some with spaces, so do as the file does.
- Strings of the fork go in `strings_boox.xml`, in both `values` and `values-es`. Leave `strings.xml` to upstream.
- Do not add tables to `MangaDatabase`: they would get in the way of upstream's migrations. Make a separate database, as
  `emptymanga/data/ChapterChecksDatabase.kt` does. Room schemas in `app/schemas` are committed.
- The application id is `io.github.kotatsu.boox` (`.debug` for debug builds), but the code package and namespace are still
  `org.koitharu.kotatsu`.
- Avoid new dependencies. Performance comes before elegance (`CONTRIBUTING.md`).
- Comments say why, in plain sentences. Match the ones that are there.

## Where things are

One module, `app`. Kotlin, Hilt, coroutines and Flow, Room, OkHttp, Coil. Screens are view binding with RecyclerView
adapter delegates. Compose is used on a few of them only. Below, paths are under
`app/src/main/kotlin/org/koitharu/kotatsu`. Most features are split into `data`, `domain` and `ui`.

| Package | What it does |
| --- | --- |
| `core/eink` | E-ink mode: `EInkMode` (on or off, animations), `ScreenPager` (page buttons), `EInkShapes` (buttons), contrast presets |
| `core/prefs` | `AppSettings`, every setting and its key. `ContentFilter`: languages, adult content, empty titles |
| `core/nav/AppRouter.kt` | Opens every screen and sheet |
| `core/parser` | `MangaRepository`: the one way to a source. `bundle` replaces the parsers with newer ones at run time |
| `filter` | The filter of one source (`FilterCoordinator`), saved filters, and the app-wide `ContentFilterSheet` |
| `search` | Search in all sources by text, author or tag. Every source is asked through `SearchV2Helper` |
| `finder` | Finds titles by genre, romance, status and so on in the MangaBaka catalogue, then a source to read each in |
| `discover` | The Explore screen: charts and rows built from several sources. `DiscoverRanking` is pure and well tested |
| `emptymanga` | Finds out once whether a title has chapters, and hides those with none |
| `reader` | Reads pages and strips. `WebtoonScreenFitter` gives each screen of a strip its own width, planned by `StripPlanner`. `WebtoonScreenTurner` keeps the width and ends at the gaps found by `StripScreen` |
| `remotelist` | The list of titles of one source |
| `scrobbling` | Trackers: AniList, MyAnimeList, MangaBaka, Kitsu and others |
| `sourcescore` | Upstream's community server, and how reliable each source is (`SourceRanker`) |
| `alternatives` | Finds a title in other sources |
| `privatespace` | A library of its own (`PrivateSpace`), kept in a database of its own. Lists of the library add its `LibraryScope` |
| `filter/domain` | `TagSplit` and `TagMatchFilter`: several tags, and tags left out, on sources that cannot do it, checked on the device |

The sources themselves are not here. They are in
[kotatsu-parsers-redo](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo), pinned as `parsers` in
`gradle/libs.versions.toml`, so what a source can filter by cannot be changed in this repository.

## Rules that are easy to break

**Screens.** Read [docs/eink-design.md](docs/eink-design.md) before adding or changing one. Only black, white and the two
greys in `colors_eink.xml`. Tell things apart with lines and not with shades or shadows, and take colours from theme
attributes. Nothing may depend on an animation: check `Context.isAnimationsEnabled`. Lists have to turn with the page
buttons, which `BaseActivity` and `BaseAdaptiveSheet` take care of. Redrawing flashes on e-ink, so do not update a list for
every small change.

The Boox paints wide tinted shapes black, which cannot be seen on a phone. Buttons in a layout are taken care of, but a
`MaterialButton` or floating button made in code needs `EInkShapes.protect(button)` after its corners are set, and a
background needs its colour in the drawable and not in `backgroundTint`. It does not dim the screen behind a dialog either,
so make dialogs with `buildAlertDialog` or `BigButtonsAlertDialog`, which have an outline.

**Finding titles.** Anything that lists titles from sources has to go through both:

- `settings.contentFilter`, for which sources to ask and in what order (`accepts`, `languageRank`). The first language is
  exhausted before the second. Refresh on `settings.observeContentFilter()`.
- `EmptyMangaFilter`, to hide titles with no chapters. It costs a request for each new title, so use `filterFirst` when
  only a few are shown. If a source does not answer, the title is shown.

Favourites and history are never filtered by language.

**The private space.** Anything that lists the reader's own titles (history, favourites, bookmarks, updates, search in the
library) has to keep to `PrivateSpace.libraryScope`: in SQL with `LibraryScope` as a filter option, where there is a limit,
or in Kotlin with `accepts`. Widgets, shortcuts, notifications and anything worked out in the background use
`outsideScope`, which never shows the space. The sync leaves its titles out both ways.

**Sources are other people's websites.** Limit how many requests run at once, set a timeout for each, and let one failing
source cost only its own results. `DiscoverRepository` is a good example. Use `runCatchingCancellable`, since plain
`runCatching` swallows cancellation.

**Tags are not reliable.** Each source spells genres its own way, and many give none. Compare them with
`DiscoverRanking.canonicalTag` and `findTag`. Check `MangaRepository.filterCapabilities` and `getFilterOptions()` before
filtering.

**Settings.** A setting about the screen or the device, or one only this fork has, belongs in `DEVICE_PREFERENCE_KEYS` in
`AppSettings`. Otherwise restoring a backup from the phone overwrites it.

**The Finder.** `FinderPlanner` turns a search into one question for the catalogue and checks here what does not fit in it.
The catalogue has to be credited on the screen, takes 30 searches a minute, and answers 400 to a parameter it does not know.
The names in `FinderTheme` and the other enums of `FinderQuery` are kept in saved searches, so do not rename them. Nothing is
left out by default: this is for any reader, and personal tastes go in `FinderProfile`, on the device.

**Privacy.** The repository is public: no personal details, keys or tokens in code or commits. What the reader likes stays
on the device and is not sent to a server.
