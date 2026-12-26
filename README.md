<p align="center">
  <img src="assets/slipstream/banner.webp" width="880" alt="Slipstream">
</p>

<p align="center">
  <b>An Android app for saving YouTube videos and watching them later.</b><br>
  No account, no ads, and what you've saved plays without a connection.
</p>

<p align="center">
  <a href="https://github.com/claudepc42/Slipstream/releases/latest"><img src="assets/slipstream/download-button.webp" width="260" alt="Download for Android"></a><br>
  <sub>For Android 6 and newer</sub>
</p>

<p align="center">
  <picture>
    <source media="(max-width: 700px)" srcset="assets/slipstream/screens-phone.webp">
    <img src="assets/slipstream/screens.webp" width="832" alt="Four screens of the app. The Downloads page, with round pictures of saved videos, lines flowing around them and a ring that shows how much has been watched. The download sheet, with video, audio or captions and five qualities with their sizes. The player, with captions on the video and four bookmarks on the timeline. The page of an online video, with buttons for downloading, playlists, background and popup.">
  </picture>
</p>

<p align="center"><sub>Your downloads, the sheet that opens when you share a video, the player, and the page of an online video</sub></p>

Slipstream is a modified version of [NewPipe](https://github.com/TeamNewPipe/NewPipe). It opens with your downloads, has its own player for them, and comes with a completely new look: lines flow down every page and part around your videos, like air in a wind tunnel.

It's a personal project, shared as it is, and neither affiliated with nor endorsed by TeamNewPipe.

## How it works

1. **Share a video to Slipstream** from the YouTube app, a browser or a chat. You can also search for it in the app or scan its QR code.
2. **Pick a quality.** Each one shows its size. You can also save only the sound, or only the captions.
3. **Watch it whenever you want.** It's on the Downloads page, which is the first thing you see when the app opens.

## What it can do

### Saving

- Up to 1080p, or up to 4K with *Show higher resolutions* switched on in the settings.
- Captions are saved along with the video. Ones written by a person come before automatic ones, and you can still add captions to a finished download.
- Scan a YouTube QR code and pick one of your three presets, for example 720p video or only the sound. With just one preset switched on, the download starts right away.
- *Scan Folder* adds videos and music that are already on your phone.

### Watching what you've saved

- Every video continues where you stopped. The ring around its picture shows how far you got.
- Bookmark a moment and jump back to it later. Your bookmarks sit on the timeline.
- Drag along the timeline and the picture follows.
- Captions in the size and color you like, also from your own `.srt`, `.vtt` or `.ttml` file.
- Speed from 0.25x to 2x.
- A floating window that stays on top of other apps (Android 8 and newer).
- AirPlay to a receiver on the same Wi-Fi, as long as it doesn't ask for a code.

<p align="center">
  <img src="assets/slipstream/player-full-screen.webp" width="832" alt="The player held sideways, in full screen: play, 5 seconds back, 15 seconds forward, and jumps between bookmarks. The timeline at the bottom is colored up to where the video is.">
</p>

### Watching online

- Search YouTube, SoundCloud, PeerTube, Bandcamp and media.ccc.de.
- Keep listening in the background, or watch in a popup window.
- Play queue, chapters, captions, other audio tracks, speed and pitch.
- In full screen, swipe up or down on the left for brightness and on the right for volume. Double-tap a side to skip.

### Playlists and the rest

- Make your own playlists, and save ones from YouTube next to them.
- Themes in dark petrol, black and light.
- For subscriptions, a feed of new videos or your watch history, add their pages under *Settings > Content > Content of main page*.

<p align="center">
  <picture>
    <source media="(max-width: 700px)" srcset="assets/slipstream/more-screens-phone.webp">
    <img src="assets/slipstream/more-screens.webp" width="832" alt="Four more screens. The QR scanner with a code in its window. The presets for QR codes, each with a name, video or audio only, and a quality. Search results in the black theme. A playlist in the light theme.">
  </picture>
</p>

<p align="center"><sub>Scanning a QR code, the presets for it, a search in the black theme, and a playlist in the light one</sub></p>

## Install

1. On your phone, open the [latest release](https://github.com/claudepc42/Slipstream/releases/latest) and download `app-release.apk`.
2. Open the file. Android asks whether your browser may install apps. Allow it.
3. The first time you open Slipstream, it asks for a folder to save to.

It isn't on Google Play or F-Droid.

> [!IMPORTANT]
> Slipstream and NewPipe can't be on the same phone, because both use the same app ID. Android refuses to install Slipstream until NewPipe is uninstalled, and that deletes your NewPipe playlists, subscriptions and history.

<details>
<summary>Check that a download is genuine</summary>
<br>

This is the SHA-256 fingerprint of the certificate that current releases are signed with:

```
26e111bda54d83187d8cba6cacd81d3d6839517d0c14a64bc9e4d8b931507bed
```

You can print the one of your file with `apksigner verify --print-certs app-release.apk`, which is part of the Android SDK.

</details>

### Updates

The app doesn't look for new versions by itself, so check the [releases](https://github.com/claudepc42/Slipstream/releases) now and then. Installing a new version over the old one keeps your downloads, playlists and watch positions.

### Before you uninstall

Your saved videos stay in the folder you picked. Everything else is deleted: playlists, history, bookmarks, watch positions and the list of your downloads.

You can save playlists, history and settings to a file first, under *Settings > Backup and restore > Export database*. After installing again, *Scan Folder* puts your videos back on the Downloads page, but without their pictures, bookmarks and watch positions.

## Good to know

- YouTube changes things from time to time. Videos may then stop loading until there is a new version of Slipstream.
- Comments are left out on purpose.
- Whole playlists can't be downloaded in one go.
- The parts that are new in Slipstream are in English only.

## Privacy

The app has no account and collects nothing about you. It talks directly to YouTube, or to whichever service you use. Your playlists, history and settings stay on your phone. If the app crashes, it shows you a report, and nothing is sent unless you send it yourself.

## Build it yourself

You need JDK 21 and the Android SDK.

```sh
git clone https://github.com/claudepc42/Slipstream.git
cd Slipstream
./gradlew :app:assembleDebug
```

The app ends up in `app/build/outputs/apk/debug/`. It's called "Slipstream Debug" and can be installed next to the normal one.

For a release build, run `./gradlew :app:assembleRelease`. To have it signed, first create a `keystore.properties` in the project folder with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without that file the APK is left unsigned, and Android won't install it.

## Where it comes from

Slipstream is based on NewPipe 0.29.1 and has been changed since October 2026. Getting videos out of YouTube and the other services is still NewPipe's work: Slipstream uses the [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) as it is. If you'd like to support the people behind that, you can [donate to NewPipe](https://newpipe.net/donate).

Slipstream is neither affiliated with nor endorsed by TeamNewPipe or NewPipe e.V., and it isn't connected to YouTube or Google. Please don't report problems with Slipstream to the NewPipe team. "NewPipe" is a registered word mark with [its own trademark policy](https://newpipe-ev.de/policy/trademark/).

## License

Slipstream is free software, like NewPipe. You can use, study, share and change it under the terms of the [GNU General Public License](LICENSE), version 3 or any later version. The source of each release is in this repository under its tag.

The typeface is M PLUS Rounded 1c, under the SIL Open Font License 1.1.
