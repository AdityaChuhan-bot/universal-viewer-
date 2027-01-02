# Universal Viewer

A lightweight, fast, local-first Android file viewer built with **Kotlin**, **Jetpack Compose**, **Material 3**, and hardware-accelerated **Liquid Glass** surfaces (`Haze`). Universal Viewer opens and previews documents, presentations, spreadsheets, images, and videos directly from device storage without modifying original files, requiring an account, or uploading user data.

---

## Interface Previews

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/previews/home-dashboard.svg" alt="Home Dashboard Preview" width="220" /><br />
      <sub><strong>Home Dashboard</strong><br />SAF quick actions &amp; format hub</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/previews/file-browser.svg" alt="File Browser Preview" width="220" /><br />
      <sub><strong>File Browser</strong><br />Mounted folders &amp; fidelity badges</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/previews/pdf-viewer.svg" alt="PDF Viewer Preview" width="220" /><br />
      <sub><strong>PDF Viewer</strong><br />Progressive paging &amp; glass dock</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/previews/settings-appearance.svg" alt="Settings and Appearance Preview" width="220" /><br />
      <sub><strong>Settings &amp; Privacy</strong><br />Themes, cache &amp; optional updates</sub>
    </td>
  </tr>
</table>

> *Vector interface previews reflecting the implemented Jetpack Compose Liquid Glass layout and palette (no device screenshots are fabricated).*

---

## Implemented Features (Android)

- **100% Local & Read-Only**: Opens files directly through Android Storage Access Framework (`OpenDocument`, `OpenDocumentTree`) and **Share / Open With** (`ACTION_VIEW`, `ACTION_SEND`) without broad storage permissions (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE`).
- **Multi-Format Viewing Engines**:
  - **PDF**: Native Android `PdfRenderer` with progressive window rendering (visible page + immediate neighbors), continuous scroll, pinch-zoom, fit-width/fit-page, fullscreen, and native password-protected PDF unlocking via a Glass dialog (Android 11+ / SDK extensions).
  - **DOCX**: Structured OOXML rendering supporting headings, styled runs (bold, italic, underline, strikethrough, color), lists, tables, embedded images, text zoom, and in-document search.
  - **PPTX**: Slide-by-slide presentation viewer with an approximate visual layout for positioned text boxes and pictures (including resolved layout placeholders), plus structured fallback with titles, bullet lists, tables, embedded images, collapsible speaker notes, thumbnail slide strip, and previous/next controls.
  - **XLSX / XLS / CSV**: Virtualized spreadsheet viewer with multi-sheet tabs, column headers (`A`, `B`, `C`…), row filtering, cell value inspector, and memory-safe row/column caps.
  - **Images (`JPG`, `JPEG`, `PNG`, `WEBP`, `HEIC`, `HEIF`, `BMP`, `GIF`)**: Native `ImageDecoder` (API 28+) / downsampled `BitmapFactory` (API 24–27) with pinch-zoom, pan, double-tap zoom, 90° rotation, fullscreen, and metadata dialog. GIF previews show a still frame.
  - **Video (`MP4`, `MOV`, `MKV`, `WEBM`, `3GP`, `M4V`)**: **Media3 ExoPlayer** using device codecs with decoder fallback with custom Liquid Glass controls, seek bar, ±10s skip, playback speed selector, mute toggle, fullscreen mode, and automatic lifecycle pause/release.
  - **Audio (`MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, `OPUS`, `AAC`)**: Local playback, seek, playback speed and audio focus; playback pauses on leaving the app. Codec support depends on device.
  - **Text (`TXT`, `MD`, `JSON`, `XML`, logs and common source files)**: Read-only source preview with Unicode/BOM detection, selectable text, line numbers, search and adjustable font size. Preview bounded to 1 MiB / 12,000 rows; no code is executed.
  - **EPUB**: Basic DRM-free chapter text reader honoring package spine order with chapter navigation, adjustable text size, selection and resume. No external resources or scripts are loaded; images and complex styling are not reproduced.
  - **Unsupported Formats**: Clear, honest fallback view with file metadata and quick picker to open another file.
- **Persistent Recent Files & Mounted Folders**: Remembers SAF folder grants and recently opened file URIs locally in Jetpack DataStore, automatically detecting moved, deleted, or permission-expired files.
- **Liquid Glass Appearance System**: Light, Dark, and System themes, 6 accent color presets, and 3 material modes (Liquid Glass, Subtle Tint, Solid). The native glass theme adapts [Liquid Glass UI](https://github.com/AdityaChuhan-bot/liquid-glass) (MIT): frosted Haze cards with luminous rims, responsive glass toolbar buttons, spring-driven selection lenses and draggable floating navigation. The React/WebGL engine is not embedded; native Compose keeps document content sharp and offers a solid fallback. [Bundled third-party notices](app/src/main/assets/liquid_glass_notice.txt).
- **Optional GitHub Release Update Checker**: Disabled offline, never polls in the background, never auto-installs APKs, and links strictly to verified releases on this repository.

## Planned / Future Roadmap

- **Windows Desktop Client**: Shared architectural split between parsing/rendering engines and platform UI shells.
- **iOS Client**: Optional future implementation mirroring the read-only local viewer model.
- **Richer Office Layout Fidelity**: Complex Word floating textboxes/SmartArt, PPTX custom vector shapes/charts, and XLSX formula recalculation.
- **Additional Formats**: Animated GIF playback, legacy Word/PowerPoint files.

---

## Supported File Formats

| Category | Formats | Engine / Capability |
|---|---|---|
| Documents | `PDF` | Native `PdfRenderer` — progressive paging, zoom, fit modes, password prompt |
| Word | `DOCX` | Pure-Kotlin OOXML engine — headings, styled runs, lists, tables, embedded images, search |
| Presentations | `PPTX` | Pure-Kotlin OOXML slide engine — approximate positioned text/images, ordered slides, structured content and speaker notes |
| Spreadsheets | `XLSX`, `XLS`, `CSV` | Streaming CSV + OOXML XLSX + JExcelApi XLS — multi-sheet tabs, virtualized grid, filter, cell inspector |
| Images | `JPG`, `JPEG`, `PNG`, `WEBP`, `HEIC`, `HEIF`, `BMP`, `GIF` (still frame) | Native `ImageDecoder` / `BitmapFactory` — pinch-zoom, pan, rotate, fullscreen, EXIF/metadata |
| Video | `MP4`, `MOV`, `MKV`, `WEBM`, `3GP`, `M4V` | AndroidX Media3 — seek, speed, mute, fullscreen; device codec availability |
| Audio | `MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, `OPUS`, `AAC` | AndroidX Media3 — local playback and audio focus |
| Text | `TXT`, `MD`, `JSON`, `XML`, common source files | Bounded source preview, search, selectable text and line numbering |
| E-books | `EPUB` (DRM-free) | Bounded text-only chapter reader, resume and chapter picker |
| Other | Any other extension | Explicit unsupported-format screen (read-only metadata) |

---

## Installation (APK Download)

When signing secrets are configured, download the latest signed Android APK from GitHub Releases. Otherwise, download the latest debug APK ZIP from a successful [main Actions run](https://github.com/AdityaChuhan-bot/universal-viewer-/actions), then extract it. CI debug builds use ephemeral signing keys, so Android may require a fresh installation instead of an in-place update.

- **Latest Release**: https://github.com/AdityaChuhan-bot/universal-viewer-/releases/latest

1. Download the `.apk` asset onto your Android device (Android 7.0 / API 24 or newer).
2. Open the APK from your device's Files app and approve installation from your browser/file manager if prompted.
3. Launch **Universal Viewer** and tap **Open File** or **Mount Folder** to browse your local storage or SD card.

---

## Building from Source

### Prerequisites

- **JDK 17**
- **Android SDK** (compileSdk 36, minSdk 24)
- **Gradle Wrapper** (bundled in the repository)

### Build & Test Commands

```bash
# Run JVM unit tests (engines, security limits, real-file fixtures, routing)
./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest

# Run Robolectric navigation smoke tests
./gradlew :app:testDebugUnitTest --tests com.example.ExampleRobolectricTest

# Build Debug APK
./gradlew :app:assembleDebug

# Build Signed Release APK (requires keystore env vars)
KEYSTORE_PATH=/path/to/upload.jks \
STORE_PASSWORD=your_store_password \
KEY_PASSWORD=your_key_password \
./gradlew :app:assembleRelease
```

### GitHub Actions Automated Releases

The workflow at `.github/workflows/android-build-release.yml` automatically:

1. Runs JVM engine and real-file tests plus Robolectric navigation smoke tests, generates an ephemeral debug keystore in CI, and builds the Debug APK on every push and pull request to `main` (cleaning up temporary keystores afterward).
2. Builds a signed Release APK when repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` are configured (and skips release signing gracefully when absent).
3. Uploads build APKs as workflow artifacts (including the Debug APK even when release signing secrets are not set).
4. On pushes to `main` (or manual `workflow_dispatch`) when release signing secrets are enabled, publishes a new GitHub Release with version metadata matching the APK tag, retaining previous releases for rollback.

---

## Architecture Overview

The Android codebase keeps parsing/rendering engines strictly decoupled from Jetpack Compose UI screens so future desktop/iOS targets can mirror the same modular boundary:

- `app/src/main/java/com/example/engine/` — Pure parsing & decoding engines (`SafeArchiveSupport`, `DocxDocumentEngine`, `PptxDocumentEngine`, `SpreadsheetEngine`, `ImageDecodeEngine`).
- `app/src/main/java/com/example/pdf/` — Progressive `PdfRenderer` session manager, memory windowing, and native password unlock (`PdfRenderEngine`).
- `app/src/main/java/com/example/data/` — SAF file metadata & availability checks (`FileRepository`), DataStore persistence (`PreferencesRepository`), and optional HTTPS GitHub release checker (`GitHubUpdateChecker`).
- `app/src/main/java/com/example/model/` — Typed immutable models (`ViewerFileItem`, `ViewerKind`, `FormatCategory`, `FidelityStatus`).
- `app/src/main/java/com/example/ui/` — `MainViewModel`, Liquid Glass components (`ui/components/`), Material 3 theming (`ui/theme/`), and per-format Compose screens (`ui/screens/`).

---

## Privacy & Security

- **Local-First & Zero Telemetry**: No accounts, no analytics SDKs, no crash uploaders, no cloud storage, and no ads.
- **Read-Only Access**: Original user files are never written to or altered.
- **Archive & XML Hardening**: OOXML (`DOCX`, `PPTX`, `XLSX`) archives enforce strict entry-count limits (600 entries), per-entry and total uncompressed size caps (10 MB / 35 MB) against zip bombs, reject `..` path traversal segments, and disable XML DTD/entity expansion (`FEATURE_PROCESS_DOCDECL = false`).
- **Backup Exclusion**: `android:allowBackup="false"` with explicit `backup_rules.xml` and `data_extraction_rules.xml` exclusions prevents local recent-file paths or preferences from syncing to external cloud backups.
- **Trusted Update Links**: Optional update checks query only the official GitHub Releases API when online and strictly allowlist release URLs under `https://github.com/AdityaChuhan-bot/universal-viewer-/`.

---

## Known Limitations

- **Complex Office Layouts**: Advanced DOCX/PPTX features (macros, SmartArt, embedded charts, custom floating positioning) and live XLSX formula recalculation render their cached text/values rather than full desktop pagination.
- **Legacy `.xls`**: Supports BIFF8 (Excel 97–2003) workbooks up to 25 MB; older BIFF5 or password-encrypted `.xls` files are not supported.
- **HEIC / HEIF**: Hardware decoding requires Android 9 (API 28) or newer with device codec support.
- **MOV Video**: Playback relies on device/Media3 codecs (H.264/HEVC/AAC work broadly; proprietary ProRes streams may not decode on all Android handsets).
- **Password-Protected PDFs**: Unlocking encrypted PDFs inside the app uses Android's native `PdfRenderer` password API, available on Android 11+ (with SDK extensions) / Android 15+.

---

## Contributing

1. Fork the repository and create a focused feature or bug-fix branch.
2. Keep parsing/rendering engines decoupled from Compose UI and never introduce sample data, editing features, broad storage permissions, or cloud dependencies.
3. Run `./gradlew :app:testDebugUnitTest --tests com.example.ExampleUnitTest` and `./gradlew :app:assembleDebug` before opening a pull request.
