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

To build locally you need JDK 17, the Android SDK (API 35) and Gradle 8.10:

```sh
cd android
gradle assembleDebug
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
