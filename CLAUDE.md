# CLAUDE.md: Plume handoff

This file is everything a new Claude Code session needs to keep working on Plume. Read it in full before changing anything. When something here becomes untrue, update this file in the same change.

---

## 1. Who you are working with

- **Owner:** Bruno Battestin (GitHub `Battestin`). He lives in São Paulo, Brazil.
- **Language:** always talk to Bruno in **Brazilian Portuguese**. Everything inside the project is **English**: code, identifiers, UI text, comments, commit messages. **Exception:** the public docs exist in both languages (see rule 1 in §2).
- **Experience:** he is new to GitHub and new to Claude Code.
  - Until now he uploaded files by hand on github.com (Add file › Upload files) and published releases in the browser.
  - Explain git and GitHub steps plainly. Never assume he knows a command.
- **Device:** Samsung Galaxy Tab S10 FE with an S Pen, using the **3-button navigation bar**.
  - He draws by copying from paper or from reference images.
  - Test thinking always targets this tablet in both landscape and portrait, then phones.
- **His PC:** Ubuntu, device name `mortifera`. The local project folder is `~/Documentos/Projetos/android-apps/plume/`:
  - `source/`: the current code, the same as this repo.
  - `releases/vX.Y.Z/`: `plume-vX.Y.Z.zip` (source snapshot) and, when he downloads it, `plume-vX.Y.Z.apk`.
  - `archive/`: older builds and unreleased snapshots (`archive/v7/v0.7.1-unreleased`).
  - `notes/`, `patches/`: free use.
  - Keep this layout: when a version is ready, put its zip in `releases/vX.Y.Z/` and update `source/`.

## 2. Bruno's rules (non-negotiable)

1. **English in the project, Portuguese in chat.**
   - The public docs come in pairs, English first: `README.md` / `README.pt-BR.md`, `SECURITY.md` / `SECURITY.pt-BR.md`, `RELEASING.md` / `RELEASING.pt-BR.md`. Always change both files of a pair together, and keep the language links on their first line.
   - In the Portuguese docs, name menus and tools exactly as in `res/values-pt-rBR/strings.xml`.
   - `LICENSE` stays in English (only the original GPL text is legally valid), and so does this file.
2. **No accessibility soft-locks, ever.**
   - Every screen and panel closes with Back **and** a visible button.
   - Every gesture has a button alternative.
   - Touch targets are ≥ 48 dp, with TalkBack labels and headings.
   - Nothing tappable may sit under the status bar, the navigation bar (bottom **or side**) or the camera cutout. Use `ui/SafeArea.kt` (`SafeArea.top/bottom/sides/all`) with `Modifier.windowInsetsPadding(...)`.
   - Rows of buttons must wrap (`FlowRow`) or scroll on narrow screens instead of pushing a button off the edge.
   - Content that can be taller than the screen scrolls.
   - Full-screen layers are drawn **inside the app's window** (a `Box` overlay with `BackHandler`), not as a Compose `Dialog` window: in dialog windows the navigation-bar inset was reported as 0, which hid the Export button (bug fixed in 0.8.0).
3. **The app is a guest of Android.**
   - It never imposes or changes system settings: no forced orientation, the theme follows the system light/dark setting, no system UI changes behind the user's back.
   - It applies its own settings only when the user turns them on.
   - Temporary, scoped exceptions are fine only if they are restored, like light status-bar icons while a dark full-screen layer is open.
4. **Security and privacy first** (see §7).
   - No permissions, no internet, no analytics, no accounts.
   - Never remove a feature or add a limit without asking Bruno first.
   - Use current best practices.
5. **Ask before:**
   - adding any feature he did not ask for, even a small extra setting;
   - moving any UI element or changing how something looks.
   - Pure bug fixes that keep the layout (for example, padding to clear a system bar) don't need asking.
   - When you ask, use short multiple-choice questions with a recommended option first.
6. **ALWAYS give ready-to-copy texts.** This was said emphatically.
   - For every upload or file removal: a **commit message** and an **extended description**.
   - For every release, all fields: **tag** (`vX.Y.Z`), **target** (`main`), **release title** (`Plume vX.Y.Z`) and **description**, with `**New** / **Changed** / **Fixed** / **Notes**` sections.
   - Give a short browser step-by-step for GitHub (which files to drag, which button to click), or the exact git commands if he works from the terminal.
7. **One big feature per version.** For every version:
   - bump `versionCode` and `versionName` in `app/build.gradle.kts`;
   - update `README.md` and `README.pt-BR.md` (title version, features table, code map, known limits);
   - add the notes at the top of the release notes in `RELEASING.md` and `RELEASING.pt-BR.md`;
   - update this file's status.
8. **Signing:** do NOT set up a signed release build. Remind Bruno only when he talks about publishing on Google Play (SECURITY.md has the note).
9. Commit and push only when Bruno asks. Never commit secrets.

## 3. What Plume is

An original, offline drawing app for Android, made for tablets with a stylus and also usable on phones. It is written in Kotlin with Jetpack Compose. "Plume" is a working name.

- Repo: `Battestin/Plume` (public, open source under GPL-3.0-or-later; full text in `LICENSE`, notice at the end of `README.md`). Package / applicationId: `app.plume.draw`.
- **Build:** AGP 8.7.3, Gradle 8.11.1 (wrapper), Kotlin 2.0.21 (K2), Compose BOM 2024.12.01, Material3 + material-icons-extended, lifecycle 2.8.7.
- **SDK:** minSdk 29 (Android 10), targetSdk/compileSdk 35 (edge-to-edge is enforced).
- **Signing:** `app/debug.keystore` is committed on purpose, so every debug APK has the same signature and installs **over** the previous version without losing artworks.
- **CI:** `.github/workflows/build.yml`.
  - Builds `assembleDebug` on every push and uploads the artifact `plume-debug-apk`.
  - On a published release, a small job with `contents: write` attaches `plume-vX.Y.Z.apk` to it.
  - Everything else runs read-only, and Dependabot is on.
- **Local build works** on Bruno's PC (checked in the 0.9.1 session). Run it before handing anything over:
  `JAVA_HOME=~/.jdks/jbr-21.0.11 ANDROID_HOME=~/Android/Sdk bash ./gradlew assembleDebug --offline -q`
  (`gradlew` is not executable, so use `bash`; the APK lands in `app/build/outputs/apk/debug/`). Actions stays the final check.
- **Releases from the terminal:** `gh` is logged in as `Battestin`. After the Actions build for the commit is green, `gh release create vX.Y.Z --target main --title "Plume vX.Y.Z" --notes "..."` publishes it, and CI attaches the APK. Only do it when Bruno asks. Then save `releases/vX.Y.Z/plume-vX.Y.Z.zip` with `git archive --format=zip --prefix=plume/ -o <path> HEAD`.
- **Never `git add` a whole folder like `app`.** The repo has **no `.gitignore`**, and `app/build/` once went to GitHub that way (fixed by rewriting the commit in 0.9.1). Add files by name, and check `git status` first. Bruno's clone hides `.gradle/` and `app/build/` through `.git/info/exclude`; a real `.gitignore` is still missing and would need Bruno's OK.
- Without the SDK, at least syntax-check with the Kotlin compiler (catches parse errors, not type errors):
  `java -cp <kotlin-compiler-embeddable + stdlib + reflect + daemon + trove4j + annotations + coroutines jars> org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -d /tmp/kout $(find app/src/main/java -name "*.kt")`
  Then look only at errors mentioning `expecting|syntax|redeclaration|unexpected|unclosed|missing`.

### Features today (details in README.md)

- **Brushes:** 14 original brushes and a brush studio, plus a separate "brush bench" screen to try brushes and colors on paper. Pressure, stabilizer, scatter and symmetry.
- **Drawing tools:** eraser, fill, gradient (editable handles with Apply/Cancel), lasso and magic-wand selection, and transform (free, perspective, mesh).
- **Layers:** 17 blend modes, opacity, locks, clipping, folders and masks.
- **Copying from references:** reference window (floating or split), light table, copy grids. Also guides and rulers.
- **New canvas screen:** sizes in px/mm/cm/in, papers and textures, lines, start from a photo, Display P3, per-artwork time-lapse.
- **Saving and sharing:**
  - autosave;
  - PNG/JPG export to Pictures/Plume;
  - layered PSD export;
  - `.plume` project files;
  - share with framing;
  - a signature placed freely on export and share.
- **Home screen:** two illustrated home screens with seasons and a hidden garden with two cats.
- **Languages:** 8: en, pt-BR, es, fr, de, it, ja, zh-CN.

## 4. Architecture

```
app/src/main/java/app/plume/draw/
  MainActivity.kt        edge-to-edge activity; gallery <-> editor; autosave on stop; screenshot blocking (opt-in)
  AppViewModel.kt        projects: create/open/save/close, export PNG/JPG/PSD, share, time-lapse, signature flow
                         (pendingExport → SignaturePlacer → confirmSigned), canvas changes, safe start
  AppSettings.kt         every user setting (Compose state + SharedPreferences "updateX(...)" functions)
  engine/                no Compose here
    Document.kt Layer.kt Folder   model; Layer.bitmap is the source of truth; masks; LayerBlendMode (17, ordinal = GPU id)
    Compositor.kt        CPU flattening, dirty rects, clipping groups (base + following clipping layers), masks
    StrokeRenderer.kt Brush.kt BrushStore.kt   dabs; brushes saved to filesDir/brushes.json
    History.kt           undo entries (pixel rects with before/after, structure, masks, strokes); MemoryBudget sizes it
    ProjectIO.kt         project folders, .plume zip import/export (hardened), MediaStore export, image import
    PsdWriter.kt         layered PSD v1 writer (RLE, groups via lsct, luni names, lspf locks, masks, sRGB)
    Signature.kt         filesDir/signature.png; draw/import/trim/clear light background; stamp(art, sig, stamp)
    Selection.kt Transform.kt FloodFill.kt CanvasOps.kt CanvasSpec.kt PaperTextures.kt Timelapse.kt SocialShare.kt PaletteStore.kt
  ui/SafeArea.kt         insets helper; use it for every control near an edge
  ui/theme/Theme.kt      colors; defines ALL M3 surface roles (missing ones showed a purple tint)
  ui/editor/
    EditorController.kt  editor state and tools; render pipeline (see below)
    CanvasView.kt        android.view.View: input, view matrix, overlays; draws the art itself only in CPU mode
    EditorScreen.kt      Compose layout: top bar, side rail, dock, panels, dialogs, signature overlay
    Controls.kt          GroupCard (the card used by every menu), OptionRow, SegmentedChoice, ...
    Settings.kt ExtraPanels.kt Panels.kt BrushEditor.kt LayersPanel.kt ShareDialog.kt SignatureUi.kt ...
    gpu/                 ArtSurface (GLSurfaceView under CanvasView), GlArtRenderer (GL thread), GpuLink (main thread)
  ui/gallery/            GalleryScreen (home scene host, gallery grid, menus), NewCanvasScreen (cards, snap)
  ui/atelier/            ClassicScene/ClassicView, StudioScene/AtelierView, GardenScene/GardenView, palettes, seasons
  ui/bench/BrushBench.kt the brush bench
  ui/hints/HoverHints.kt stylus/mouse hover tooltips ("Title\nDetail")
```

### Rendering pipeline (important)

- `EditorController.render(rect?)` merges dirty rects. One per frame, `renderNow(rect)` runs.
- **GPU mode** (default; `AppSettings.gpuRendering`):
  - `GpuLink.submit()` sends to `GlArtRenderer` only the changed pixels: a copy of the rect for layers whose `Bitmap.generationId` changed, plus live previews from `contentOf()`/`maskOf()` during a stroke or transform.
  - Then it posts a `Composite(rect, stack)` op.
  - The GL thread blends the stack into an "art" texture with W3C/Skia blend formulas (verified against the formulas on a software GPU). It then draws that texture with the view matrix, the paper shadow and the checkerboard.
  - The CPU flattened image is **not** updated every frame. `cpuPending` accumulates, and **`composite()`** brings it up to date when needed: eyedropper, fill and wand "all layers", saving, sharing, time-lapse.
  - **Never read `compositor.output` directly; call `composite()`.**
- **CPU mode:** the original path. Used when the setting is off, there is no GLES 3, the artwork is Display P3 (wide color), the GPU memory estimate exceeds ¼ of RAM, or GL reports an error (`gpuLost()`, automatic). `CanvasView` then draws `composite()` itself.
- GL context loss → `onGpuLostTextures` → `resendToGpu()`.
- Strokes are still rasterized on the CPU, inside the stroke's rect only.

### Data on the device (app-private storage)

- `filesDir/projects/<uuid>/`: `manifest.json`, `layer_N.png`, `mask_N.png`, `thumb.png`, `reference.png`.
  - A `.plume` file is that folder zipped.
  - Import is hardened: allowed names only, size caps, zip-bomb caps, validated manifest.
- `filesDir/brushes.json`, palettes, `signature.png`, and SharedPreferences for settings.
- Backup rules: cloud backup keeps settings, brushes, palettes and sizes; device transfer also carries the artworks. Never caches or time-lapse frames.

### Strings

- `res/values*/strings.xml` in 8 folders: `values` (en), `values-pt-rBR`, `-es`, `-fr`, `-de`, `-it`, `-ja`, `-zh-rCN`. **These XML files are now the source of truth.** The old generator script lived outside the repo and is retired.
- Every new key must be added to all 8 files, with the same `%1$s` placeholders.
- Escape `'` as `\'` and `"` as `\"`. Keys are sorted alphabetically (keep it tidy, not required).
- UI copy style: short, plain and friendly. Settings descriptions say what changes and what happens when off.

## 5. Decisions already made (don't reopen without Bruno)

- **Home screen:** two scenes, picked in Settings › Home screen.
  - **Classic atelier** (default): wire-grid "work wall" of artworks (paper sheets with clips, true aspect ratios) opens the gallery; the easel opens a new canvas; the window opens the garden.
  - **Glass studio**, seen by an adult seated at the table (perspective camera in `StudioLayout`):
    - the taped paper on the green cutting mat = new canvas;
    - the paints = brush bench;
    - the easel = continue the latest artwork;
    - the wooden crate under the table = gallery.
  - Labels are objects in the room (brass plaque, paper tag, wood), never over artworks; they can be turned off.
  - Cheap realism: fine grain overlay and an out-of-focus garden rendered at ¼ size. Photoreal backgrounds would need pre-rendered images from Bruno (+3–8 MB): offered, not done.
  - In landscape, the crate's lower edge sits behind the nav bar. Bruno chose to leave it.
- **Easter egg:** two sitting cats in the garden with an 11 s interaction loop. Indi Maria is dark with a **white belly**.
- **Menus:** every panel is grouped into `GroupCard`s by topic, like the New canvas screen. The main options always stay on top.
- **Hover hints:** "Tool name" on one line, then a smaller, dimmer description.
- **Gradient:** drag to place, then move the end handles; Apply/Cancel chips. Switching tool applies it; Back and undo cancel it.
- **Signature:** a transparent pad (pressure, 4 inks, thickness, undo) or a PNG with optional light-background removal. On export or share the user places it freely: drag, pinch, size slider, corner buttons. Gallery-menu export does **not** sign (only editor export and share do).
- **PSD:** written via the system file picker (`CreateDocument`), so no permission is needed. Wide color is converted to sRGB.
- **Cloud = no internet.** Backup and sync go to a folder the user picks (Drive, OneDrive… through SAF). The manifest removes INTERNET. Keep it so.
- **GPU:** OpenGL ES 3.0, not Vulkan: it is simpler, works on every Android 10+ device, and gives the same gain for 2D. The automatic CPU fallback is intentional (anti-soft-lock), not a hack.
- 0.7.1 was never published; its fixes shipped in 0.8.0.

## 6. Versions

| Version | Content | State |
| --- | --- | --- |
| ≤0.4.1 | Core app: brushes, layers, selection, transform, copy aids, gallery, atelier, i18n | published |
| 0.5.0 / 0.5.1 | Safe start after crashes; new-canvas crash fix (init-order NPE); cat easter egg | published |
| 0.6.0 | Two home scenes, brush bench, editable gradient, New canvas cards, hover hints, stronger snap | published |
| 0.7.0 | Signature, menus in cards, grain and blurred garden, scene labels, studio table, theme surface fix | published |
| 0.8.0 | Layered PSD export; every control clear of the system bars; signature placer fix | Bruno went straight from 0.7.0 to this; publish status not confirmed |
| 0.9.1 | Fix: smudge tool Blur mode (smooth multi-step blur, correct blending) in `ui/editor/Smudge.kt` | published; Actions build green; **not yet tested on the tablet** |
| 0.9.0 | GPU compositor (`ui/editor/gpu/`) and its setting | published; Actions build green (type errors none); **GPU not yet tested on the tablet** |

## 7. Security model (keep all of it)

- The manifest removes INTERNET, network state and storage/media permissions. Photo picker and MediaStore are used for images; SAF for files.
- Only the launcher activity is exported. `taskAffinity=""`. Cleartext is off.
- `.plume` imports are treated as untrusted: name whitelist, byte caps, dimension and layer-count checks.
- Shared files: a private cache, FileProvider with a one-time read grant, cleaned on the next start.
- No EXIF or metadata on export. Optional screenshot blocking.
- Release builds would be minified with logs stripped (not used yet).
- CI: least-privilege permissions; wrapper validation; Dependabot.

## 8. Next steps (in order)

1. ~~Confirm 0.9.0 builds~~ Done: 0.9.0 and 0.9.1 both build on Actions and locally.
2. **Test the GPU on the tablet with Bruno:**
   - a 4096 px canvas with many layers, blend modes, a mask and a clipping group;
   - zoom out (mipmaps) and zoom in (nearest);
   - rotate, flip, transform, gradient preview, undo;
   - leave and return to the app (context loss);
   - setting on vs off.
   - Ask for screenshots of any difference.
3. **0.10.0: custom brush import/export.** Ask Bruno first which formats: Plume's own brush file (JSON + tip PNG in a zip, via SAF), PNG tip images, maybe .abr (Photoshop) or Procreate brushes (complex).
4. **0.11.0: backup and restore to a user-picked folder.**
   - Use `ACTION_OPEN_DOCUMENT_TREE` plus a persisted URI permission. No INTERNET.
   - Back up the `.plume` files, brushes, palettes, settings and signature.
   - Restore without overwriting silently.
   - Ask about automatic vs manual backups.
5. **0.12.0: animation.** Ask the scope first: frame-by-frame timeline, onion skin, fps, GIF/MP4 export (MediaCodec, already used by the time-lapse).
6. **Later:**
   - brush strokes on the GPU (stage 2);
   - Display P3 on the GPU (EGL P3 surface);
   - reading PSD files (import), if Bruno wants it.

## 9. Pitfalls already hit

- **No `vararg` of a value class** such as `Offset`: build error. Use `List<Offset>` plus fixed-arity overloads.
- **Kotlin initializes properties top to bottom.** An `init {}` that renders must come after every field it touches. This caused the 0.5.0 new-canvas crash.
- When adding imports by script, check the full line `import x\n`, not a substring: `statusBars` matched `statusBarsPadding` and the build broke.
- Compose `Dialog(decorFitsSystemWindows = false)` doesn't report the nav-bar inset on the tablet: use in-window overlays (§2.2).
- M3 surface roles not set in the theme fall back to purple defaults: define them in `Theme.kt`.
- `Bitmap.createBitmap(src, x, y, w, h)` can return `src` itself for an immutable full-size source: never recycle it then.
- Scenes are expensive: they are cached in `graphicsLayer`/bitmaps and must not redraw every frame. The editor should stay smooth at 120 Hz on the S10 FE.
- Material icons come from `material-icons-extended`; check that an icon exists before using it.
