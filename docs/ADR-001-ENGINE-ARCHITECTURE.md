# ADR-001: KiteOffice Engine Architecture

- **Status:** Accepted (build, unit tests, and emulator/runtime verification pending — see [CAPABILITIES_AND_LIMITATIONS.md](CAPABILITIES_AND_LIMITATIONS.md))
- **Date:** 2026-12-30
- **Context:** KiteOffice (`D:\wps`, `com.kiteoffice.app`) aims to be a clean-room, offline-first, zero-WebView, zero-`INTERNET` Android document and PDF suite reproducible on a Windows 11 host (`JDK 17`, cached `gradle-8.13`, `Android SDK 36/37`, `NDK 27/28`, 15.7 GB RAM, ~4.85 GB free at audit time, no WSL Linux distro, no `rustc`/`cargo`/`cargo-ndk`).

---

## Decision

Build KiteOffice as a **13-module, clean-room Kotlin + Jetpack Compose** application with:

1. **Zero `WebView`** and **zero `INTERNET` permission** (strictly local, on-device processing).
2. **Pure-Kotlin JVM `:engine:office`** using JDK DOM XML (XXE-hardened) and bounded ZIP streaming (`ZipIo`) with zero third-party runtime dependencies for `DOCX`, `ODT`, `RTF`, `TXT`, `MD`, `XLSX`, `ODS`, `CSV`, `TSV`, `PPTX`, and `ODP`.
3. **Android-native `:engine:pdf`** pairing platform `android.graphics.pdf.PdfRenderer` (bounded `PdfBitmapCache`, mutex-serialized rendering) with Apache-2.0 `com.tom-roush:pdfbox-android:2.0.27.0` (structural manipulation, text extraction, search, annotations, AcroForms, AES-256 protect/unlock, blank & image-to-PDF creation, PNG export).
4. **Decoupled engine interfaces (`:core:document`)** — `DocumentEngine<T>` and `PdfOperations` — so feature UI modules never couple directly to concrete parsers and higher-fidelity engines can be swapped in later.
5. **Defensive local storage (`:core:storage`)** — bounded 64 MB SAF imports/exports, same-directory temp + `fsync` + atomic rename, conflict detection (`FileFingerprint` SHA-256), recovery drafts/backups, and process-wide `MemoryTrimRegistry` / `PdfMemoryRegistry` hooks wired into `KiteApplication.onTrimMemory` and `onLowMemory`.

---

## 13-Module Architecture Diagram

Matches `D:\wps\settings.gradle.kts` exactly (`:app`, 5 `:core:*`, 2 `:engine:*`, 5 `:feature:*`):

```mermaid
flowchart TD
    APP[":app (Android App, Compose, NavHost, FileProvider)"]

    subgraph FEATURES["Feature UI Modules (Jetpack Compose + Material 3)"]
        FH[":feature:home"]
        FW[":feature:word"]
        FS[":feature:sheet"]
        FSL[":feature:slides"]
        FP[":feature:pdf"]
    end

    subgraph ENGINES["Document Engines"]
        EO[":engine:office (Pure Kotlin JVM, zero 3rd-party runtime deps)"]
        EP[":engine:pdf (PdfRenderer + pdfbox-android 2.0.27.0)"]
    end

    subgraph CORE["Core Modules"]
        CDES[":core:design (Theme, Manrope & Newsreader OFL-1.1, Components)"]
        CDAT[":core:data (Room 2.7.1 + KSP, kite.db)"]
        CST[":core:storage (WorkspaceStore, SAF, Atomic Save, MemoryTrimRegistry)"]
        CDOC[":core:document (DocumentEngine, PdfOperations, MimeTypes, Limits)"]
        CCOM[":core:common (TextFormats)"]
    end

    APP --> FH
    APP --> FW
    APP --> FS
    APP --> FSL
    APP --> FP
    APP --> EO
    APP --> EP
    APP --> CDES
    APP --> CDAT
    APP --> CST
    APP --> CDOC
    APP --> CCOM

    FH --> EO
    FW --> EO
    FS --> EO
    FSL --> EO
    FP --> EP

    FH --> CDES
    FH --> CDAT
    FH --> CST
    FH --> CDOC
    FH --> CCOM

    FW --> CDES
    FW --> CDAT
    FW --> CST
    FW --> CDOC
    FW --> CCOM

    FS --> CDES
    FS --> CDAT
    FS --> CST
    FS --> CDOC
    FS --> CCOM

    FSL --> CDES
    FSL --> CDAT
    FSL --> CST
    FSL --> CDOC
    FSL --> CCOM

    FP --> CDES
    FP --> CDAT
    FP --> CST
    FP --> CDOC
    FP --> CCOM

    EO --> CDOC
    EO --> CCOM
    EP --> CDOC
    EP --> CCOM
    CST --> CDOC
    CST --> CCOM
```

---

## Rationale & Alternatives Rejected

Full factual matrix and commit SHAs are documented in [UPSTREAM_COMPARISON.md](UPSTREAM_COMPARISON.md).

### 1. Why Collabora Office Android (`online.mirror`) was excluded
- **WebView coupling:** The entire document UI runs inside Android System `WebView` (`COWebView` loading `file:///android_asset/dist/cool.html`) with a hard floor of **Chromium >= 92**, violating KiteOffice's zero-WebView requirement and exposing native Chromium heap allocations alongside in-process `coolwsd` + LibreOffice core.
- **APK bloat:** Published `26.04.6.4` `arm64-v8a` APK is **249.57 MB** (universal **804.21 MB**).
- **Build infeasibility on Windows:** Official Collabora docs state native Android parts cannot be built on Windows; requires Linux/macOS, NDK `29.0.14206865`, SDK `37`, and 20–40 GB+ disk. No standalone Maven/AAR artifact exists.

### 2. Why Euro-Office Android (`MobileEditors` / `core` / `sdkjs`) was excluded
- **Strong copyleft + restrictive Section 7 addendum:** Although Euro-Office editors are native UI over V8 `sdkjs` (NOT WebView), the distributed app links `core` and `sdkjs` under **`AGPL-3.0` + ONLYOFFICE 9.4 Additional Terms (Section 7)** (requiring full source disclosure incl. AGPL §13, dated `MODIFICATIONS.txt`, mandatory UI attribution notices, and strict trademark exclusion).
- **Mixed copyleft/ShareAlike assets & deps:** ~70 icons are **`CC BY-SA 4.0`**, `en_US` dictionary is **`GPL-2.0`**, `djvulibre` is **`GPL-2.0-or-later`**, `libheif`/`libde265` are **`LGPL-3.0-or-later`**, and `documents-app-android` still compiles `facebook-login` (non-OSD license) and `hcaptcha-android-sdk`. (Euro-Office's own `licenses.html` also omits the 9.4 addendum.)
- **Windows build infeasibility & immaturity:** Requires multi-hour Linux/Docker cross-compilation of V8 14.6 + ~30 C++ libraries (NDK r30). `MobileEditors` is `0.1.0-alpha.1` with open Enter-key (#20), scroll-flicker (#26), and Mobile View (#29) bugs, plus overlapping legacy DI/UI stacks (Moxy + Dagger + Koin + RxJava2 + Coroutines + Compose + ViewBinding).

### 3. Why LibreOffice Viewer Android (`LibreOffice/core`) was excluded
- Uses native OpenGL ES 2 (no WebView), **but** editing is disabled by default and officially *"not yet suited to production use"*.
- Cross-compiling from Windows is unsupported/impractical (`README.cross`), requires Linux + 16 GB RAM + 20–40 GB disk, produces ~80–85 MB `arm64-v8a` APKs, and mixes `MPL-2.0` / `LGPL-3.0+` / `GPL-3.0` / `Apache-2.0`.

### 4. Why Artefact's Rust Engine (`libartefact.so`, `da4a9294`) was NOT built on this host
- Artefact is technically strong and permissively licensed (`MIT OR Apache-2.0`, zero WebView, zero `INTERNET`), **but**:
  - **Missing Rust toolchain:** This Windows host has **no `rustc`, `cargo`, `rustup`, or `cargo-ndk`** on `PATH` and no `C:\Users\shree\.cargo\bin\` directory (only 4 orphaned/unshimmed Windows toolchains exist under `.rustup\toolchains`, with no Android targets inspectable).
  - **Heavy toolchain & build footprint:** Pins Rust `1.99.0`, `cargo-ndk 4.1.2`, NDK `29.0.14206865`, `compileSdk 37`, and `material3:1.5.0-beta02`; initial thin-LTO release build takes ~20 min and produces ~**95 MB** signed `arm64-v8a` APKs (`libartefact.so` ~58 MB).
  - **ShareAlike assets:** Committed `Ocrs` `.rten` OCR models (11.66 MB) are **`CC-BY-SA-4.0`**.
  - **Host RAM constraint:** With 15.7 GB total (~4.85 GB free during audit), compiling a 709-package Rust workspace alongside Android/Gradle would risk severe thrashing.

### 5. Why pure-Kotlin `:engine:office` + `PdfRenderer`/`pdfbox-android` `:engine:pdf` was chosen
- **Permissive & clean-room:** 100% first-party Kotlin engine code + Apache-2.0 libraries + SIL OFL 1.1 fonts (zero GPL/AGPL/ONLYOFFICE 9.4/CC-BY-SA-4.0/proprietary SDKs).
- **Windows-reproducible right now:** Uses only installed `JDK 17`, cached `gradle-8.13`, and `Android SDK 36` — zero NDK/Rust/Docker required.
- **Privacy & security by construction:** Zero `INTERNET` permission, zero `WebView`, XXE-hardened DOM XML parsers (`disallow-doctype-decl`, external entities disabled), bounded `ZipIo` (4,000 entries, 24 MB/entry, 160 MB total), bounded 64 MB SAF reads/writes, `allowBackup="false"`, and atomic save + recovery drafts.
- **Small footprint & low maintenance:** Zero native `.so` libraries in `:engine:office` or `:engine:pdf`.

---

## Consequences & Trade-Offs

- **Accepted limitation — fidelity subset:** `:engine:office` implements clean, editable XML/text subsets rather than desktop-grade layout engines. Complex DOCX/XLSX/PPTX features (charts, SmartArt, macros, pivot tables, advanced CJK/RTL shaping, transitions, embedded DOCX images rendered inline) and legacy binary `.doc`/`.xls`/`.ppt` files are simplified or rejected with actionable messages. See [CAPABILITIES_AND_LIMITATIONS.md](CAPABILITIES_AND_LIMITATIONS.md).
- **Accepted limitation — PDF text encoding:** `pdfbox-android` content-stream text draws (`stampText`, sticky-note badge labels, `PDTextField` values) use `PDType1Font.HELVETICA` with WinAnsi sanitization rather than full Unicode font subsetting.
- **Accepted limitation — `pdfbox-android` maintenance:** `com.tom-roush:pdfbox-android:2.0.27.0` is mature but was last pushed in March 2024; GC overhead is higher on very large PDFs than native C/Rust engines.
- **Compliance note:** `:app` and `:engine:pdf` Gradle scripts currently exclude `META-INF/LICENSE*` and `META-INF/NOTICE*` during APK packaging; keep [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) and the in-app open-source notices screen synchronized, and consider adding a root `LICENSE` file before public distribution.

---

## Future Upgrade Path

Because all feature screens depend on `:core:document` interfaces (`DocumentEngine<T>`, `PdfOperations`) rather than raw parsers, upgrades can land incrementally without rewriting the UI:

1. **PDF viewing & annotations:** Adopt `androidx.pdf` (`1.0.0-beta01+`, Apache-2.0, `minSdk 28`, sandboxed `PdfRenderer` + `pdf-ink`) if native ink/highlight/selection parity improves over custom overlays.
2. **Native structural PDF ops:** Add `qpdf` (`Apache-2.0`) via existing SDK NDK `28.2` + CMake `3.22.1` for faster decryption, linearization, and large-file merge/split without ART heap pressure.
3. **Unicode PDF font embedding:** Bundle an OFL-1.1 Unicode TTF subset in `:engine:pdf` (`PDType0Font.load`) to replace WinAnsi `PDType1Font.HELVETICA` for non-Latin stamps, notes, and form fields, plus Word/Sheet/Slides -> PDF export.
4. **Rust-accelerated office fidelity (when Rust toolchain is installed):** Introduce an optional `:engine:office-rust` implementation behind `DocumentEngine<T>` using permissive MIT/Apache-2.0 crates (`calamine` for fast XLSX/XLS/ODS reads, `lopdf`, or selective `wordcraft`/`deckcraft`/`gridcraft`/`pdfcraft` modules).
5. **Offline OCR (optional dynamic/flavor module):** Integrate `Tesseract4Android` (`Apache-2.0` + `IJG` notice) or `PaddleOCR` (LiteRT/ONNX, `Apache-2.0`) if scanned-PDF OCR becomes a requirement, keeping default APK size small.
6. **Project hygiene:** Add Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`), remove or upgrade unused `androidx.work:work-runtime-ktx:2.7.1`, add a root `LICENSE`, and enable Room `exportSchema = true`.
