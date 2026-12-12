**English** · [Português (Brasil)](SECURITY.pt-BR.md)

# Security and privacy

Plume is built so that the artwork stays with the artist.

## What the app can and cannot do

- **No internet.** The app has no network permission; the manifest removes it even if a library tried to add it.
- **No permissions at all.** Pictures come in through the system photo picker (only the one picture chosen), and exports go to Pictures/Plume and Movies/Plume through MediaStore.
- **Project files (.plume) are untrusted input.** Only known flat file names are read (no folders, so nothing lands outside the new project), real byte counts are capped against zip bombs, the manifest is checked before the project appears, and every layer picture is checked again when it opens. Saving and opening go through the system file picker; no storage permission.
- **No location.** "Follow my region" in Atelier seasons reads only the date and the device time zone.
- **No tracking.** No analytics, ads, crash reporters or accounts.
- **No hidden metadata.** Imported pictures are decoded to pixels only, so location and camera data (EXIF) are dropped. Exported and shared files carry no metadata.
- **Private storage.** Artworks live in the app's private folder, which Android encrypts with the device (file-based encryption) and other apps cannot read.
- **Sharing is temporary and read-only.** Shared files are written to a private cache folder, handed out through a FileProvider with a one-time read grant, and removed on the next start.
- **Screenshots (optional).** Settings › Privacy can block screenshots, screen recording and the recent-apps preview.

## Hardening

- Only the launcher screen is exported; the share provider and the language service are not.
- `taskAffinity=""` on the activity against task-hijacking attacks.
- Cleartext traffic is disabled.
- Files are checked before loading: canvas size, layer count and layer file names, image type and dimensions, so damaged or crafted files cannot crash the app or exhaust memory.
- Backups: cloud backup (end-to-end encrypted, only when the device has a screen lock) keeps settings, brushes, palettes and saved canvas sizes; device-to-device transfer also carries the artworks. Caches and time-lapse frames are never backed up.
- Release builds are shrunk and obfuscated, not debuggable, and drop all log calls.

## Build pipeline

- GitHub Actions run with read-only permission; only the release job can write, and only to attach the APK.
- The Gradle wrapper is verified on every build.
- Dependabot proposes updates for libraries and Actions every week.

## Before publishing on Google Play

Set up a signed release build (a private signing key kept in GitHub Secrets) instead of the debug APK.

## Reporting a problem

Open a private security advisory in the repository's **Security** tab.
