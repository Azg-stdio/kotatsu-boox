<h1 align="center"><img src=".github/assets/banner.svg" alt="Kotatsu Boox" width="640"></h1>

A fork of [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo), a free and open-source manga reader for Android,
set up for black and white e-ink readers with page buttons. It is made for the Onyx Boox Go 7 and installs next to the
original app.

This is a personal project and has no connection to the Kotatsu-Redo team. Please report problems with this app here, not
to them.

## Install

Download the newest APK from the [latest release](https://github.com/Azg-stdio/kotatsu-boox/releases/latest) on your device,
open it, and allow the installation if Android asks. It needs Android 6 or later and an ARM processor, which nearly every
e-reader and phone has.

- It has only been tried on an Onyx Boox Go 7
- To update, install the newer APK over the app. Your library and settings stay. The app does not look for updates by
  itself, so look at the releases now and then
- If the app closes or has no icon after you install it on a Boox, the Boox may have frozen it: see if it is on the list of
  frozen apps

## What is different

**For the screen**

- A black and white theme: no tints, no shadows, no blurred covers
- Buttons and dialogs that stay readable with the app optimisation of Boox on, which paints wide buttons black
- No animations
- Page buttons turn pages in the reader and move a whole screen in lists, menus and sheets
- Manhwa and other long strips turn like pages: each screen ends at a gap between two panels, so speech bubbles are not
  cut. When a panel is taller than the screen, a mark at both sides shows where the last screen ended
- Each of those screens gets the width at which it starts and ends between two panels, from the whole screen down to half of
  it. With that turned off in the e-ink settings, strips are zoomed out by 30%, to about the width of a phone
- *Bigger writing*, in the options of the reader, is for a strip with letters too small to read. It is remembered for that
  title. The page is made wider than the screen, and what is lost at the sides is never writing
- Contrast presets for pages, and cropped margins (for pages, not for webtoons)
- The optional flash that clears ghosting waits until the page has settled
- Three tabs: history, favourites and sources

**For finding something to read**

The *Finder* looks for a story by what it is about, and then for a source to read it in. It opens from the search bar, from
the menu of the sources and from the menu of a search:

- **Filters** for genres and themes, wanted or left out, and for who it is written for, status, type, length, rating and
  year. Nothing is left out until you say so
- **Romance** that does not only tease: leave out the stories known for never getting anywhere, or keep only those known to
  have a real couple. *Between adults* asks for main characters who are grown-ups
- **Only what you can read**: each title is looked for in your sources, in your first language before the next, and is shown
  with how many of its chapters are there. The answers are kept, so it is faster the second time
- **Words in the search bar** work too, in English and Spanish: “finished isekai romance”, “aventura o fantasía sin harén”
- **My tastes**, where you mark what you love, to have it come first, and what to leave out of every new search
- **Saved searches**, to come back to

What titles are about comes from [MangaBaka](https://mangabaka.org), which is sent the filters of a search and nothing about
you or what you read. Your tastes and saved searches stay on the device, though what you leave out is one of the filters.
The tags are made by readers, so now and then a title is missing or out of place.

*Content filters* open from the sources, browse and search screens, and from Settings:

- **Languages**, in order of preference. Search goes through the sources in your first language before the next. It starts
  with Spanish, then English
- **Hide titles with no chapters**, on by default. The app asks the source about each new title once and remembers the
  answer. If the source does not answer, the title is shown
- **Block adult content**, off by default

Favourites and history are never filtered by language.

**Tags on any source.** A list can ask for several tags, and leave some out, even where the source takes only one tag at a
time. The source is asked for the first, and the app checks the others, opening the page of a title when its list does not
say. That is slower and asks the site for more, so it stops after a few pages and offers to keep looking. Tapping a tag of a
title found in a list offers to add it to that list, or to leave it out, as one goes from tag to tag on a website.

**Private space**, in the menu of the main screen: a library of its own. While it is open, history, favourites, bookmarks,
updates and search show only what was read or saved in it, and it has its own choice about adult content, which starts as
shown. While it is closed, its titles are nowhere to be seen, not even in widgets, shortcuts or notifications. A title goes
in when it is first read, saved or bookmarked with the space open, or from *Move to private space* in its menu. A PIN is
optional, and with one the space closes when you leave the app. Its titles stay on the device and are not synced, though
those that were synced before they were moved in stay on the server and on the phone until removed there. Backups made on
the device include them, as ordinary titles.

**For using it next to a phone**

- History and favourites also sync when the app is opened, since an e-reader is asleep most of the time

## Sharing progress with another device

The app syncs with the same server as Kotatsu-Redo. Sign in to the same account on both, under *Settings → Accounts and
sync*. Chapters read on one show up on the other after it syncs.

## Building

You need JDK 21 and the Android SDK with platform 37.

```sh
./gradlew :app:assembleRelease
```

Your build is signed with the debug key of your computer, so an update has to be built on the same one to install over it.
To use a key of your own, put `signing_properties` in `local.properties`, with the path to a file that has `storeFile`,
`storePassword` and `keyAlias`. A build of your own cannot be installed over the APK from the releases, or the other way
round, without uninstalling first.

Fixes for sources are downloaded from the Kotatsu-Redo project and checked against its key, as in the original app. To turn
that off, build with `parsers_bundle_key=none` in `local.properties`.

## Credits

- [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo), which is nearly all of this app, and
  [kotatsu-parsers-redo](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo) for the sources
- [MangaBaka](https://mangabaka.org), the catalogue of the Finder, under
  [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)
- [Futon](https://github.com/AppFuton/Futon) for the way the screen flash waits for a page to settle

## License

[GNU GPLv3](LICENSE), as the original. You may copy, distribute and modify the software as long as you track changes and
dates in source files. Any modifications to, or software including (via compiler), GPL-licensed code must also be made
available under the GPL along with build and install instructions.

## Disclaimer

The developers of this application have no affiliation with the content available in it, and do not store or distribute any
content. It should be considered a web browser: all content that can be found with it is freely available on the Internet.
Takedown requests should be sent to the owners of the website where the content is hosted.
