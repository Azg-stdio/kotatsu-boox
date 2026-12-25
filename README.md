# Kotatsu Boox

A fork of [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo), a free and open-source manga reader for Android,
set up for black and white e-ink readers with page buttons. It is made for the Onyx Boox Go 7 and installs next to the
original app.

This is a personal project and has no connection to the Kotatsu-Redo team. Please report problems with this app here, not
to them.

## What is different

**For the screen**

- A black and white theme: no tints, no shadows, no blurred covers
- Buttons and dialogs that stay readable with the app optimisation of Boox on, which paints wide buttons black
- No animations
- Page buttons turn pages in the reader and move a whole screen in lists, menus and sheets
- Contrast presets for pages, and cropped margins (for pages, not for webtoons)
- The optional flash that clears ghosting waits until the page has settled
- Three tabs: history, favourites and sources

**For finding something to read**

*Content filters* open from the sources, browse and search screens, and from Settings:

- **Languages**, in order of preference. Search goes through the sources in your first language before the next. It starts
  with Spanish, then English
- **Hide titles with no chapters**, on by default. The app asks the source about each new title once and remembers the
  answer. If the source does not answer, the title is shown
- **Block adult content**, off by default

Favourites and history are never filtered by language.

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

The release build is signed with the debug key of the computer it is built on, so an update has to be built on the same
one to install over it. The app does not look for updates by itself.

Fixes for sources are downloaded from the Kotatsu-Redo project and checked against its key, as in the original app. To turn
that off, build with `parsers_bundle_key=none` in `local.properties`.

## Credits

- [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo), which is nearly all of this app, and
  [kotatsu-parsers-redo](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo) for the sources
- [Futon](https://github.com/AppFuton/Futon) for the way the screen flash waits for a page to settle

## License

[GNU GPLv3](LICENSE), as the original. You may copy, distribute and modify the software as long as you track changes and
dates in source files. Any modifications to, or software including (via compiler), GPL-licensed code must also be made
available under the GPL along with build and install instructions.

## Disclaimer

The developers of this application have no affiliation with the content available in it, and do not store or distribute any
content. It should be considered a web browser: all content that can be found with it is freely available on the Internet.
Takedown requests should be sent to the owners of the website where the content is hosted.
