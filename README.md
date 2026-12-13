# NOVA Browser (v0.1, first milestone)
Android browser built with Kotlin, Compose and GeckoView. **Not yet built or tested.**

## Architecture
GeckoView was chosen over WebView because WebView has no extension support.
`Browser.kt` holds the engine and tabs; `MainActivity.kt` holds the UI.

## Features (written, untested)
Tabs, private tabs, session restore, address/search, bookmarks, strict tracking
protection with a per-page blocked count, clear data, extension install/enable/disable/remove.

## Extensions
Firefox WebExtensions only (not Chrome extensions). uBlock Origin installs from the menu.
API support is Gecko's Android support, and some APIs need app-side code not yet written
(tabs.create/update, toolbar buttons, options pages).

## Build and download
Push to `main`, open Actions, download the `nova-apk` artifact (arm64 phones only).
Push a tag such as `v0.1.0` to create a release.
Locally (JDK 17, Android SDK, Gradle 8.14.3): `gradle assembleDebug`.
No Gradle wrapper is committed yet; run `gradle wrapper` once to add it.

## Release signing
Add secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Never commit the keystore.

## Screenshots
None yet.

## Roadmap / not implemented
Downloads, site permission prompts, history, bookmark folders, homepage customisation,
settings screen, accent colours, reader/focus mode, find in page, translation, QR,
offline pages, workspaces, tab groups and sleep, gestures, Command Center, extension updates.
