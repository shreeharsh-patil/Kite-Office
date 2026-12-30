# Kite

An Android app for documents, spreadsheets, presentations and PDFs, with a document scanner and on-device text recognition. Written in Kotlin and Jetpack Compose (Material 3).

- Application ID `com.kiteoffice.app` (debug builds add `.debug`), shown to people as **Kite**
- `minSdk 26`, `targetSdk 36`, JDK 17, AGP 8.10.1, Kotlin 2.1.20, Gradle 8.13
- No internet permission and no WebView. Google's scanner downloads its own module once through Play services.

What each format can and cannot do: [docs/CAPABILITIES_AND_LIMITATIONS.md](docs/CAPABILITIES_AND_LIMITATIONS.md). Libraries and fonts: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Why it is built this way: [docs/ADR-001-ENGINE-ARCHITECTURE.md](docs/ADR-001-ENGINE-ARCHITECTURE.md).

## Modules

| Module | What it holds |
| --- | --- |
| `:app` | Activity, navigation, opening files from other apps |
| `:core:common`, `:core:document`, `:core:data`, `:core:storage` | File names, format limits, the Room database, safe saving with backups and drafts |
| `:core:design` | Theme, shared components, chart drawing, and `ObjectHandles.kt`: the frame and gestures for moving, resizing and turning objects in every editor |
| `:engine:office` | Reads and writes Word, Excel and PowerPoint files. Plain Kotlin, no Android and no third-party code, own XML tree in `xml/Tree.kt` |
| `:engine:pdf` | PDF rendering, markup, page tools, text recognition |
| `:feature:home` | Home, files on the phone, scanner, templates, tools, settings |
| `:feature:word`, `:feature:sheet`, `:feature:slides`, `:feature:pdf` | The four editors |

An editor saves edited parts into the original file and leaves parts it does not understand as they were.

## Building and testing

There is no Gradle wrapper in the folder; use an installed Gradle 8.13 with JDK 17.

```powershell
gradle :engine:office:test
gradle :engine:pdf:testDebugUnitTest
gradle :app:assembleDebug
```

The office tests write their results to `engine/office/build/{docs,decks,sheets}`, so that they can also be opened in Microsoft Office. A release build is signed when `keystore.properties` exists.

## Notes for publishing

- "All files access" (`MANAGE_EXTERNAL_STORAGE`) lists the documents on the phone. Google Play reviews apps that ask for it.
- Licence texts are inside the app under `assets/licenses`.
