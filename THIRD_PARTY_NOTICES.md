# Third-Party Notices — Kite

**Audit date:** 2026-12-30  
**Scope:** Every dependency and bundled font declared across all 13 Gradle modules in `D:\wps`.

---

## Clean-Room & Copyleft Confirmation

- **Zero GPL, AGPL, LGPL-only, ONLYOFFICE 9.4 Additional Terms, `CC-BY-SA-4.0`** is declared, linked, or copied into KiteOffice.
- **Zero upstream source code** was copied from Artefact, Euro-Office, ONLYOFFICE, Collabora Office, or LibreOffice. All `.kt` sources under `package com.kiteoffice.*` are original clean-room implementations.
- **Zero `WebView` components** and **zero `INTERNET` permission** are used.
- **Note on packaging & notices:** Both `app/build.gradle.kts` and `engine/pdf/build.gradle.kts` exclude root `META-INF/LICENSE*` and `META-INF/NOTICE*` from APK packaging (6 nested `META-INF/androidx/.../LICENSE.txt` files remain inside both APKs, and `assets/licenses/OFL-Manrope.txt` + `OFL-Newsreader.txt` were verified present in both `app-debug.apk` and `app-release-unsigned.apk`). Ensure full license texts (including Bouncy Castle Licence) are surfaced in-app before public redistribution.
- **Note on project license:** No root `LICENSE` file is currently present in `D:\wps`. Add an explicit license for first-party KiteOffice source before publishing binaries or source.

---

## 1. Declared Runtime & Build Dependencies (Apache License 2.0)

Licensed under the **Apache License, Version 2.0** (`https://www.apache.org/licenses/LICENSE-2.0`).

| Component / Artifact | Declared Version | Module(s) | Copyright / Maintainer |
| --- | --- | --- | --- |
| **Android Gradle Plugin** (`com.android.application`, `com.android.library`) | `8.10.1` | Root (`build.gradle.kts`) | The Android Open Source Project (Google) |
| **Kotlin Gradle Plugins & Stdlib** (`org.jetbrains.kotlin.android`, `.jvm`, `.plugin.compose`) | `2.1.20` | Root + all Kotlin/Android modules | JetBrains s.r.o. and contributors |
| **Kotlin Symbol Processing (KSP)** (`com.google.devtools.ksp`) | `2.1.20-1.0.32` | Root, `:core:data` | Google LLC |
| **Kotlinx Coroutines Android** (`org.jetbrains.kotlinx:kotlinx-coroutines-android`) | `1.10.2` | `:app`, `:core:data`, `:core:storage`, `:engine:pdf`, all `:feature:*` | JetBrains s.r.o. and contributors |
| **Jetpack Compose BOM** (`androidx.compose:compose-bom`) | `2025.05.00` | `:app`, `:core:design`, all `:feature:*` | The Android Open Source Project |
| **Jetpack Compose UI, Foundation, Material 3, Material Icons Extended, UI Tooling Preview / Tooling (`debugImplementation`)** | Managed by BOM `2025.05.00` | `:app`, `:core:design`, all `:feature:*` | The Android Open Source Project |
| **AndroidX Activity Compose** (`androidx.activity:activity-compose`) | `1.10.1` | `:app` | The Android Open Source Project |
| **AndroidX Navigation Compose** (`androidx.navigation:navigation-compose`) | `2.9.0` | `:app` | The Android Open Source Project |
| **AndroidX Lifecycle Runtime Compose** (`androidx.lifecycle:lifecycle-runtime-compose`) | `2.9.0` | `:app`, all `:feature:*` | The Android Open Source Project |
| **AndroidX Lifecycle ViewModel Compose** (`androidx.lifecycle:lifecycle-viewmodel-compose`) | `2.9.0` | `:app`, all `:feature:*` | The Android Open Source Project |
| **AndroidX Core KTX** (`androidx.core:core-ktx`) | `1.16.0` | `:app`, `:core:design`, `:core:storage` | The Android Open Source Project |
| **AndroidX CameraX** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) | `1.5.3` | `:feature:home` | The Android Open Source Project |
| **AndroidX Room** (`room-runtime`, `room-ktx`, `ksp` `room-compiler`) | `2.7.1` | `:core:data` | The Android Open Source Project |
| **PDFBox-Android** (`com.tom-roush:pdfbox-android`) | `2.0.27.0` | `:engine:pdf` | Tom Roush / The Apache Software Foundation |

> **Removed dependency:** `androidx.work:work-runtime-ktx:2.7.1` was removed from `app/build.gradle.kts` (verified absent from merged manifest, `aapt2 dump permissions` on both APKs, and release R8 `mapping.txt` with `0` `androidx.work.*` classes).

---

## 2. Transitive Runtime Dependencies — Bouncy Castle Licence (MIT-Equivalent)

Verified from `com.tom-roush:pdfbox-android:2.0.27.0`'s POM, local Gradle cache POMs, `app/build/outputs/mapping/release/mapping.txt` (**`353` `org.bouncycastle.*` classes** retained in release R8), and both built APKs (7 `org/bouncycastle/*` `.properties` files present in `app-debug.apk` and `app-release-unsigned.apk`, including ~8 MB uncompressed of `org/bouncycastle/pqc/crypto/{picnic,sike}/*.properties`):

| Component / Artifact | Resolved Version | Source | License | Copyright / Maintainer |
| --- | --- | --- | --- | --- |
| `org.bouncycastle:bcprov-jdk15to18` | `1.72` | Transitive via `pdfbox-android:2.0.27.0` | **Bouncy Castle Licence** (`http://www.bouncycastle.org/licence.html`, permissive MIT-equivalent) | The Legion of the Bouncy Castle Inc. |
| `org.bouncycastle:bcpkix-jdk15to18` | `1.72` | Transitive via `pdfbox-android:2.0.27.0` | **Bouncy Castle Licence** | The Legion of the Bouncy Castle Inc. |
| `org.bouncycastle:bcutil-jdk15to18` | `1.72` | Transitive via `pdfbox-android:2.0.27.0` | **Bouncy Castle Licence** | The Legion of the Bouncy Castle Inc. |

*(Note: `org.bouncycastle:{bcprov,bcpkix,bcutil}-jdk18on:1.79` also exist in the host Gradle cache as separate build/tooling artifacts; `pdfbox-android:2.0.27.0` specifically pulls the `jdk15to18:1.72` artifacts above.)*

---

## 3. Bundled Fonts (SIL Open Font License 1.1)

Bundled font binaries live in `D:\wps\core\design\src\main\res\font\`; their full SIL OFL 1.1 license texts are bundled in `D:\wps\core\design\src\main\assets\licenses\` and **verified present inside both `app-debug.apk` and `app-release-unsigned.apk`** (`OFL-Manrope.txt`: `4,387` B; `OFL-Newsreader.txt`: `4,394` B; copies also exist in `D:\wps\licenses\fonts\`):

| Font Family | Bundled Files | License | Copyright Statement & License File |
| --- | --- | --- | --- |
| **Manrope** | `core/design/src/main/res/font/manrope.ttf` (164,700 bytes) | **SIL Open Font License, Version 1.1** | Copyright 2018 The Manrope Project Authors (`https://github.com/googlefonts/manrope`). Full text: [`core/design/src/main/assets/licenses/OFL-Manrope.txt`](core/design/src/main/assets/licenses/OFL-Manrope.txt). |
| **Newsreader** | `core/design/src/main/res/font/newsreader.ttf` (451,664 bytes), `core/design/src/main/res/font/newsreader_italic.ttf` (495,684 bytes) | **SIL Open Font License, Version 1.1** | Copyright 2020 The Newsreader Project Authors (`http://github.com/productiontype/Newsreader`). Full text: [`core/design/src/main/assets/licenses/OFL-Newsreader.txt`](core/design/src/main/assets/licenses/OFL-Newsreader.txt). |

**OFL 1.1 Conditions Summary:** Neither font software nor individual components may be sold by themselves; copyright notice and OFL 1.1 text must accompany redistributed copies; modified versions must not use Reserved Font Names (if any are specified) without permission; documents *created* with these fonts are not subject to OFL. (The bundled `OFL-Manrope.txt` and `OFL-Newsreader.txt` files list no Reserved Font Name clause after their copyright statements.)

---

## 4. Test-Only Dependencies (Not Shipped in APK)

| Component / Artifact | Declared Version | Scope / Module(s) | License |
| --- | --- | --- | --- |
| **JUnit 4** (`junit:junit`) | `4.13.2` | `testImplementation` in `:core:common`, `:core:document`, `:engine:office`, `:engine:pdf` | **Eclipse Public License 1.0 (EPL-1.0)** |

---

## 5. Google ML Kit

`com.google.mlkit:text-recognition` is used under the [ML Kit terms](https://developers.google.com/ml-kit/terms). It is a proprietary Google library.

## 6. Texts inside the app

`assets/licenses/NOTICES.txt` holds the Apache License 2.0 and the Bouncy Castle licence, next to the two font licences.
