# My Library — Fire TV (0.1.0)

A standalone local-media player for **Android-based Fire OS**, separate from AuroraTV. Browse your own hard drive with a dark cinematic TV interface: artwork, always-visible titles, focused title backdrops, Continue Watching, movies, TV seasons, genre collections, favorites and search. No Plex server is required.

## Download and install

- [Latest GitHub release](https://github.com/Bmay0000/Media-Player/releases/latest): download MyLibrary-FireTV.apk after a successful build.
- [Build status](https://github.com/Bmay0000/Media-Player/actions): the Build Fire TV APK workflow runs on pushes to main/master and can be dispatched manually. It runs filename parser tests, builds the debug APK and publishes it to Releases. The APK is also saved as a workflow artifact.

This is an initial personal test build, not a device-certified application. The TV must run Android-based Fire OS (not Vega OS). A USB drive attached to a television is not automatically accessible to a separate Fire TV Stick.

On the Fire TV, go to Settings → My Fire TV (or Device & Software) → About. If Developer Options is hidden, select the device name seven times. Enable ADB debugging. Get the device IP under About → Network. Connect a Mac on the same network and install [Android platform tools](https://developer.android.com/tools/releases/platform-tools), then run:

    adb connect FIRE_TV_IP:5555
    adb install -r MyLibrary-FireTV.apk

Accept the TV's debugging authorization prompt. Alternatively, sideload the release APK with Downloader on compatible devices. Launch My Library from Your Apps. Disable ADB debugging when not needed.

## First launch

1. Connect the drive to the Fire TV itself; a Stick may require a powered OTG adapter. Filesystem and power support depend on the hardware.
2. Settings → Add USB / media folder; grant read permission. If the picker is unavailable, try Find mounted USB drives / enter path. Raw paths require permission and may be blocked by the OS.
3. Add movie and TV folders separately if needed; avoid overlapping folders. Scans never modify video files.
4. Get a personal [TMDB developer API key or read access token](https://www.themoviedb.org/settings/api) and enter it in Settings → Set TMDB API key / read token. It stays in private app preferences and is sent to TMDB for metadata requests. Without a key the app uses filenames and still plays files.
5. The initial import enumerates files, then identifies unique titles and downloads artwork and season information. The filename-based library becomes available after enumeration and refreshes after metadata processing. Completed matches survive restarts.
6. Use Scan for new files to import additions, Retry unmatched titles for ambiguous titles, or hold Select on a tile (or use Options) to fix a match.

## Naming examples

    Movies/Interstellar (2014)/Interstellar.2014.2160p.mkv
    Movies/1917 (2019)/1917.2019.mp4
    TV Shows/Breaking Bad/Season 01/Breaking.Bad.S01E01.mkv
    TV Shows/Severance/Season 1/Episode 01.mkv

The parser recognizes S01E02, 1x02 and Season 1/Episode 02 naming. Release tags are removed. Ambiguous matches remain unmatched. Multi-episode files, absolute anime episode numbering, nonstandard folders and embedded tag identification are not fully implemented.

## Persistent library

- Private SQLite database stores sources, files, title matches, favorites, progress and season metadata.
- Artwork is stored in persistent app files rather than temporary cache.
- Previously matched titles are reused; the app loads saved records immediately and checks sources asynchronously for new files on launch. Missing files are marked unavailable only after successful enumeration. Network failures leave unfinished matches pending.
- Images are decoded in a small background pool with a bounded memory cache; pages are limited to 60 tiles and Home shelves to 18 each.
- Offline browsing and playback work after import. New metadata needs an internet connection.
- Portable hard-drive backup is not implemented yet. Uninstalling, clearing app data or factory resetting deletes the saved library. File renames may reset file-level history, though matching metadata can be reused.

## Playback

Media3 ExoPlayer handles content URIs and mounted paths. Progress is saved every five seconds and upon exit; the next available episode plays automatically. Codec, HDR, audio and subtitle support varies by device. External subtitle support, dedicated track-selector UI, alternative playback engine and 4K/HDR verification are not included in the initial release.

## Build locally

Java 17, Gradle 8.9, Android SDK 35. Run:

    bash tests/run.sh
    gradle :app:assembleDebug

The output is app/build/outputs/apk/debug/app-debug.apk. No Gradle wrapper is bundled; Android Studio or a local Gradle installation can generate one.

## Signing and updates

Published APKs now require the permanent My Library signing key stored in the private GitHub Actions secret `MYLIBRARY_DEBUG_KEYSTORE_B64`. CI verifies the keystore certificate and the finished APK certificate before publishing. Builds fail safely if the secret is absent or a different key is supplied; they never publish another randomly signed APK.

The owner must add the original base64-encoded keystore to [Actions secrets](https://github.com/Bmay0000/Media-Player/settings/secrets/actions), retain a private offline backup, then run the Build Fire TV APK workflow. Never commit the private key, credentials, or a keystore to this public repository.

Public certificate SHA-256: `2458e25052d3b8f02042c70ce21673e06cacb6dadada02b0b9225a27666dc481`.

The application ID remains `com.mylibrary.tv`. Future version codes must increase and APKs must use this same certificate to preserve app data during installation. Older builds published before this change used ephemeral keys. Android cannot update those builds with the new certificate; a one-time uninstall/reinstall may be required. Back up app data first if the device permits ADB run-as. Uninstalling without a backup deletes the app's database, artwork and preferences but not its media files. USB permissions may need to be granted again after a migration. 

## Testing and attribution

The standalone Java parser and source syntax checks were performed locally; full Android compilation is handled by the workflow. Physical Fire TV USB access, playback, TMDB matching and remote navigation remain to be verified.

This product uses the TMDB API but is not endorsed or certified by TMDB. Movie information and artwork are provided by TMDB subject to its terms. No video files or API credentials are bundled. Review official TMDB attribution requirements, including the approved logo, before distributing outside personal testing.
