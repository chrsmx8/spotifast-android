# Spotifast for Android

A small native Android app that browses your Spotify library and controls
playback on your other Spotify devices. It is a separate Kotlin app, not a
build of the Rust desktop app in the rest of this repository: the desktop code
depends on desktop-only libraries (windowing, tray, single instance) that
cannot run on a phone.

## What it does

- Signs in with your own Spotify app (the same flow as the desktop Spotifast).
- Library: your playlists and Liked Songs, with their songs.
- Search: songs, albums and playlists.
- Now playing: play, pause, next, previous, seek, shuffle.
- Devices: pick which Spotify device plays, such as the Spotify app on this
  phone, a computer or a speaker.

## What it does not do

- It plays no audio itself. Spotify must be open and signed in on a device.
- No offline use, lyrics, equalizer, visualizers or queue editing.
- Controlling playback needs Spotify Premium.

## Set up Spotify once

1. Open the [Spotify developer dashboard](https://developer.spotify.com/dashboard)
   and create an app. Any name works.
2. Add this redirect URI exactly: `spotifast://login`
3. Tick **Web API**, save, and copy the **Client ID**.
4. Open the app and paste the Client ID, then tap **Sign in with Spotify**.

An app in Spotify's Development Mode allows at most five accounts, which is
plenty for personal use.

## Build

GitHub Actions builds a debug APK on every push to the `android-app` branch and
on a manual run of the **Android APK** workflow. Download it from the run's
**Artifacts** section and install it on your phone (allow installs from your
browser or file manager when Android asks).

To build locally you need JDK 17 and the Android SDK (API 35):

```sh
cd android
./gradlew assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`.

## Layout

| File | What it holds |
|---|---|
| `Auth.kt` | PKCE sign-in with Spotify |
| `SpotifyApi.kt` | Web API calls, token renewal |
| `Models.kt` | Songs, playlists, devices and their JSON parsing |
| `AppViewModel.kt` | App state and actions |
| `Ui.kt` | All screens (Jetpack Compose) |
| `MainActivity.kt` | Entry point and the sign-in redirect |

## What it does now

- Spotify-inspired dark look: Home (shortcuts, recently played, your playlists), Search, Your Library.
- Library filters for playlists, albums and followed artists, plus Liked Songs.
- Artist pages with popular songs and albums; song menus (like, queue, add to playlist, go to artist/album).
- Now Playing with seek, shuffle, repeat, volume, queue view and device picker.
- Playback is remote control only (Premium). Lyrics, radio, "Made for you", offline and on-phone audio are not available through the Web API.
- Scopes changed: sign in again after updating.
