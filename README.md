<div align="center">

# Kite Office

**Offline-first, clean-room Android office & PDF suite built with Kotlin and Jetpack Compose.**

[![Platform](https://img.shields.io/badge/Android-API%2026%2B%20(target%2036)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Architecture](https://img.shields.io/badge/Modules-13%20Clean--Room-0F172A)](#architecture)
[![Privacy](https://img.shields.io/badge/Network-Zero%20INTERNET%20Permission-10B981)](#privacy--security-by-construction)
[![Release](https://img.shields.io/github/v/release/shreeharsh-patil/Kite-Office?label=Release&color=2563EB)](https://github.com/shreeharsh-patil/Kite-Office/releases)

[Features](#features) · [Supported Formats](#supported-formats) · [Architecture](#architecture) · [Privacy & Security](#privacy--security-by-construction) · [Build & Test](#building-signing--testing) · [Documentation](#documentation)

</div>

---

## Overview

**Kite** (`com.kiteoffice.app`) is a native Android productivity suite for editing **documents, spreadsheets, presentations, and PDFs**, paired with an on-device **document scanner and Latin-script OCR** — designed from the ground up with:

- **Zero `WebView`** — 100% native Jetpack Compose (Material 3) UI and custom canvas rendering.
- **Zero `INTERNET` permission** — network permissions and analytics transport services are explicitly stripped from the merged Android manifest.
- **Zero third-party dependencies in `:engine:office`** — pure Kotlin JVM OOXML, ODF, RTF, Markdown, and formula engine with its own XML tree (`xml/Tree.kt`).
- **Non-destructive round-trip editing** — edits are patched back into the original OOXML archive so unknown parts (SmartArt, macros, pivot tables, animations, comments, tracked changes) remain intact.

---

## Features

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Word Editor (<code>:feature:word</code>)</h3>
      <ul>
        <li>Paragraph styles, headings, lists, hyperlinks, and inline formatting</li>
        <li>Tables, embedded pictures (align, resize, rotate, reorder between paragraphs)</li>
        <li>Headers &amp; footers, page setup, find &amp; replace</li>
        <li>Native Android print &amp; PDF export</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Spreadsheet Editor (<code>:feature:sheet</code>)</h3>
      <ul>
        <li>Interactive formula engine with built-in function catalog &amp; cell reference parser</li>
        <li>Number formats, borders, merged cells, frozen panes, sorting, and filters</li>
        <li>Embedded pictures and native Compose charts (move, resize, rotate pictures)</li>
        <li>Up to 5,000 rows &times; 120 columns per sheet</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Presentation Editor (<code>:feature:slides</code>)</h3>
      <ul>
        <li>Slide layouts, themes, text boxes, vector shapes, pictures, tables, and charts</li>
        <li>Unified direct-manipulation handles (move, resize, rotate, two-finger gestures)</li>
        <li>Speaker notes and full-screen presentation mode</li>
        <li>Up to 250 slides per deck</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>PDF Suite &amp; Scanner (<code>:feature:pdf</code>, <code>:feature:home</code>)</h3>
      <ul>
        <li>Highlight, freehand ink, sticky notes, image signatures, and AcroForm fields</li>
        <li>Merge, split, rotate, extract, reorder, watermark, page numbers, compress</li>
        <li>AES-256 protect/unlock, images-to-PDF, PDF-to-PNG, and PDF-to-Word export</li>
        <li>Document scanner that finds the page and takes the picture by itself, with on-device Latin-script text recognition into searchable PDFs</li>
      </ul>
    </td>
  </tr>
</table>

---

## Supported Formats

| Format | Open | Save | Round-Trip Behavior |
| --- | :---: | :---: | --- |
| **DOCX, XLSX, PPTX** | Yes | Yes | Patches edited XML/media parts back into the original ZIP; preserves unsupported OOXML parts untouched |
| **ODT, ODS, ODP** | Yes | Yes | Reads and writes core structure and text; advanced styling may simplify on save |
| **RTF, TXT, MD, CSV, TSV** | Yes | Yes | Full plain-text / delimited / rich-text editing |
| **PDF** | Yes | Yes | Rendering, annotations, forms, and page manipulation (existing page text is not rewritten in place) |
| **DOC, XLS, PPT** | Yes | No | Opened as a new DOCX, XLSX or PPTX copy with text and data; pictures and most formatting are not carried over, and the original is never changed |

> Full capability matrix and known boundaries: [docs/CAPABILITIES_AND_LIMITATIONS.md](docs/CAPABILITIES_AND_LIMITATIONS.md)

---

## Architecture

Kite is structured as a **13-module clean-room Gradle workspace** separating UI features, format engines, and storage/design primitives behind stable contracts in `:core:document`.

### Module Dependency Graph

```mermaid
flowchart TD
    APP[":app<br/>MainActivity · NavHost · Intent Router · FileProvider"]

    subgraph FEATURES["Feature UI Layer (Jetpack Compose · Material 3)"]
        direction LR
        FH[":feature:home<br/>Files · Templates · Scanner"]
        FW[":feature:word<br/>Word Editor"]
        FS[":feature:sheet<br/>Sheet Editor"]
        FSL[":feature:slides<br/>Slides Editor"]
        FP[":feature:pdf<br/>PDF Viewer & Tools"]
    end

    subgraph ENGINES["Document Engine Layer"]
        direction LR
        EO[":engine:office<br/>Pure Kotlin JVM · Zero 3rd-Party Deps"]
        EP[":engine:pdf<br/>PdfRenderer + PDFBox-Android + ML Kit OCR"]
    end

    subgraph CORE["Core Foundation Layer"]
        direction LR
        CDES[":core:design<br/>Theme · Charts · ObjectHandles"]
        CDAT[":core:data<br/>Room 2.7.1 + KSP"]
        CST[":core:storage<br/>WorkspaceStore · SAF · Atomic Save"]
        CDOC[":core:document<br/>DocumentEngine · PdfOperations"]
        CCOM[":core:common<br/>TextFormats · Utilities"]
    end

    APP --> FH & FW & FS & FSL & FP
    APP --> EO & EP
    APP --> CDES & CDAT & CST & CDOC & CCOM

    FH & FW & FS & FSL --> EO
    FP --> EP
    FH --> EP

    FH & FW & FS & FSL & FP --> CDES & CDAT & CST & CDOC & CCOM
    EO --> CDOC & CCOM
    EP --> CDOC & CCOM
    CST --> CDOC & CCOM
```

### Pure-Kotlin Office Engine (`:engine:office`)

`:engine:office` runs as a pure JVM module with zero Android framework or third-party runtime dependencies, making codec and formula tests fast and deterministic on any JDK 17 host.

```mermaid
flowchart LR
    subgraph IO["Bounded Archive & XML Layer"]
        ZIP["ZipIo<br/>4,000 entries · 24 MB/entry<br/>160 MB total cap"]
        XML["SafeXml & OoxmlDom<br/>XXE-Hardened DOM"]
        TREE["xml/Tree.kt<br/>Custom Editable XML Tree"]
    end

    subgraph CODECS["Format Codecs"]
        DOCX["DocxCodec · RtfCodec<br/>MarkdownCodec"]
        XLSX["XlsxCodec · ChartXml<br/>NumberFormats"]
        PPTX["PptxReader · PptxWriter"]
    end

    subgraph DOMAIN["Domain Engines & Evaluators"]
        WE["WordEngine<br/>WordModels"]
        SE["SpreadsheetEngine<br/>SheetGrid · FormulaRefs<br/>FormulaFunctions"]
        PE["PresentationEngine<br/>PresentationModels"]
    end

    ZIP --> XML --> TREE
    TREE --> DOCX & XLSX & PPTX
    DOCX --> WE
    XLSX --> SE
    PPTX --> PE
```

### Safe Document Lifecycle (Open → Edit → Atomic Save)

External files opened from Android storage or other apps are copied into Kite's isolated workspace before editing so external documents are never corrupted mid-edit.

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant SAF as Android SAF / Storage
    participant Store as WorkspaceStore (:core:storage)
    participant Engine as DocumentEngine (:engine:*)
    participant UI as Compose Editor (:feature:*)

    User->>SAF: Open file (VIEW / EDIT intent or picker)
    SAF->>Store: Bounded stream import (<= 64 MB)
    Store->>Store: Compute SHA-256 FileFingerprint & open tab lock
    Store->>Engine: Parse archive / PDF into domain model
    Engine-->>UI: Immutable state snapshot + object handles

    User->>UI: Edit text, formulas, objects, or markup
    UI->>Store: Auto-save recovery draft in app workspace

    User->>UI: Save document
    UI->>Engine: Patch modified parts into original container
    Engine->>Store: Write to same-directory temp file + fsync()
    Store->>Store: Atomic rename + backup previous revision
    opt User chooses "Save over original"
        Store->>SAF: Check fingerprint & write back via ContentResolver
    end
```

---

## Module Breakdown

| Module | Type | Responsibility |
| --- | --- | --- |
| `:app` | Android App | `KiteApplication`, `MainActivity`, Compose `NavHost`, intent filters, `FileProvider`, license notices |
| `:core:common` | Kotlin JVM | Shared text formatting and common utilities |
| `:core:document` | Kotlin JVM | Engine-agnostic contracts (`DocumentEngine<T>`, `PdfOperations`), MIME types, format limits |
| `:core:data` | Android Lib | Room 2.7.1 + KSP local metadata database (`kite.db`) for recents, pins, and workspace state |
| `:core:storage` | Android Lib | `WorkspaceStore`, bounded 64 MB SAF I/O, atomic save + `fsync`, SHA-256 conflict detection, recovery drafts, `OpenTabsRegistry`, `PictureImport` |
| `:core:design` | Android Lib | Material 3 theme, Manrope & Newsreader fonts (SIL OFL 1.1), `EditorChrome`, `ChartPainter`, `KiteControls`, and unified `ObjectHandles` |
| `:engine:office` | Kotlin JVM | Pure-Kotlin DOCX/ODT/RTF/MD/TXT, XLSX/ODS/CSV/TSV (with formula evaluator & charts), and PPTX/ODP read/write engine |
| `:engine:pdf` | Android Lib | Platform `PdfRenderer` + bounded `PdfBitmapCache`, `pdfbox-android` structural tools/markup/AES-256/forms, and on-device ML Kit OCR |
| `:feature:home` | Android Lib | Home shell, device file browser, template gallery, document scanner, tools hub, and settings |
| `:feature:word` | Android Lib | Word editor screen, paginated view, dock panels, block controls, and print helper |
| `:feature:sheet` | Android Lib | Spreadsheet grid, formula bar, chart/format dialogs, and sheet actions |
| `:feature:slides` | Android Lib | Slide canvas, vector painter, inspector panels, export utilities, and full-screen presentation mode |
| `:feature:pdf` | Android Lib | PDF page viewer, annotation/signature overlays, page manager dialogs, and print helper |

---

## Privacy & Security by Construction

- **No network access:** `android.permission.INTERNET`, `android.permission.ACCESS_NETWORK_STATE`, and `com.google.android.datatransport.runtime.backends.TransportBackendDiscovery` are explicitly removed via `tools:node="remove"` in [AndroidManifest.xml](app/src/main/AndroidManifest.xml).
- **No cloud backup leakage:** `android:allowBackup="false"` and `android:fullBackupContent="false"`.
- **No WebView attack surface:** Every document view and editor is rendered with native Jetpack Compose and Android `Canvas` / `PdfRenderer`.
- **XXE & ZIP-bomb defenses:** `SafeXml` disables DOCTYPE declarations and external entities; `ZipIo` caps extraction at 4,000 entries, 24 MB per entry, and 160 MB total; SAF imports are capped at 64 MB.
- **Crash-safe persistence:** Edits flush to a same-directory temporary file with `fsync` before atomic rename, paired with SHA-256 file fingerprinting and automatic recovery drafts.
- **Google Play note:** `MANAGE_EXTERNAL_STORAGE` is declared solely so users can browse and open existing local documents on Android 11+. The scanner is Kite's own and needs only the camera permission.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Language & Runtime** | Kotlin `2.1.20` · JDK `17` · Kotlinx Coroutines `1.10.2` |
| **UI & Navigation** | Jetpack Compose BOM `2025.05.00` · Material 3 · Navigation Compose `2.9.0` |
| **Build System** | Android Gradle Plugin `8.10.1` · Gradle `8.13` · KSP `2.1.20-1.0.32` |
| **SDK Targets** | `minSdk 26` (Android 8.0) · `compileSdk 36` · `targetSdk 36` · ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64` |
| **Persistence** | AndroidX Room `2.7.1` · Atomic local workspace storage |
| **PDF & Scanning** | Android `PdfRenderer` · `pdfbox-android 2.0.27.0` · CameraX 1.5.3 with Kite's own page finder · Google ML Kit Text Recognition |
| **Typography** | Manrope & Newsreader (SIL Open Font License 1.1) |

---

## Building, Signing & Testing

### Prerequisites

- **JDK 17**
- **Gradle 8.13** (no Gradle wrapper is checked into the repository)
- **Android SDK** with platform **API 36** (configured via `local.properties` or `ANDROID_HOME`)

### Run Unit Tests

```powershell
# Pure-Kotlin office engine tests (writes verification artifacts to engine/office/build/{docs,decks,sheets})
gradle :engine:office:test

# PDF engine unit tests
gradle :engine:pdf:testDebugUnitTest
```

### Build APKs

| Variant | Application ID | Purpose | Command |
| --- | --- | --- | --- |
| `debug` | `com.kiteoffice.app.debug` | Local development with Compose tooling | `gradle :app:assembleDebug` |
| `phone` | `com.kiteoffice.app.debug` | R8-minified performance build signed with debug key (installs alongside release) | `gradle :app:assemblePhone` |
| `release` | `com.kiteoffice.app` | R8-minified, resource-shrunk production APK | `gradle :app:assembleRelease` |

### Signing a Release Build

Create a `keystore.properties` file in the project root (ignored by `.gitignore`):

```properties
storeFile=kite-release.jks
storePassword=<your-store-password>
keyAlias=<your-key-alias>
keyPassword=<your-key-password>
```

Then run `gradle :app:assembleRelease` to produce a signed APK at `app/build/outputs/apk/release/app-release.apk`.

---

## Documentation

| Document | Description |
| --- | --- |
| [ADR-001: Engine Architecture](docs/ADR-001-ENGINE-ARCHITECTURE.md) | Architectural rationale for the 13-module clean-room Kotlin + PdfRenderer/PDFBox design and alternatives evaluated |
| [Capabilities & Limitations](docs/CAPABILITIES_AND_LIMITATIONS.md) | Per-format support matrix, manipulation gestures, and explicit feature boundaries |
| [Upstream Comparison](docs/UPSTREAM_COMPARISON.md) | Comparative audit against open-source Android office engines |
| [Third-Party Notices](THIRD_PARTY_NOTICES.md) | Complete dependency, Bouncy Castle, ML Kit, and SIL OFL 1.1 font licensing notices (also bundled in `assets/licenses/`) |
