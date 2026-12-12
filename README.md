**English** · [Português (Brasil)](README.pt-BR.md)

# Plume — drawing app for Android (v0.9.1)

Plume is a native Android drawing app written in Kotlin and Jetpack Compose. "Plume" is a working name; rename it in `settings.gradle.kts`, `app/build.gradle.kts` (`applicationId`) and `res/values/strings.xml`.

Requirements: Android 10 (API 29) or newer. Built for tablets with a stylus; works on phones.

## Download

Get the latest `plume-vX.Y.Z.apk` from [Releases](https://github.com/Battestin/Plume/releases/latest), under **Assets**, and open it on the tablet or phone (allow installs from unknown sources when asked). New versions install over the old one and keep your artworks.

## Build and install

1. Install [Android Studio](https://developer.android.com/studio) (Ladybug 2024.2 or newer).
2. **File › Open** and pick this folder. Let Gradle sync; it downloads the Android SDK 35, Gradle 8.11.1 and the libraries.
3. On the tablet, turn on **Developer options › USB debugging**, plug it in, and press **Run**.
   Or use **Build › Build App Bundle(s) / APK(s) › Build APK(s)** and copy `app/build/outputs/apk/debug/app-debug.apk` to the device.

### Build on GitHub (no Android Studio needed)

Push this folder to a GitHub repository. The workflow in `.github/workflows/build.yml` builds the APK on every push. Open the repository's **Actions** tab, pick the latest run, and download **plume-debug-apk** under Artifacts. Unzip it and install `app-debug.apk` on the tablet (allow installs from unknown sources when asked). You can also start a build by hand with **Run workflow**.

## Features

| Area | Features |
| --- | --- |
| Brush studio | Create, duplicate, edit, rename, delete and reset brushes; live stroke preview and a pressure-aware try pad; saved across artworks |
| Brushes | 14 original presets (pencil, inks, paint, airbrush, textures, pixel); pen pressure on size and opacity; size 1–500 px; opacity, flow, hardness, spacing, scatter; stabilizer 0–10; anti-alias toggle; search and categories |
| Eraser | Uses any brush tip; the stylus eraser end erases automatically |
| Layers | Add, duplicate, delete, merge down, clear, rename, reorder; 17 blend modes; opacity; hide/show; lock; lock transparency; clipping to the layer below; folders; drag to reorder; masks (brush hides, eraser reveals); select several layers to delete, hide, show or move at once |
| Color | Square or hue-ring triangle picker (switch inside the Color panel or in Settings), saturation/brightness square, hue/saturation/brightness sliders, hex input, primary and secondary color with swap, recent colors, palette, eyedropper |
| Fill | Flood fill with tolerance, current layer or all layers, edge cover; fill or erase a selection |
| Signature | Your signature, drawn in the app on a transparent pad or chosen as a PNG (a photo on paper is made transparent), placed freely on saved and shared images |
| Gradient | Linear, fade out (color to transparent) or two colors, drawn by dragging; stays inside the selection |
| Selection | Lasso (exact outline with a live preview), magic wand (tolerance, sample all layers), new/add/subtract, select all, invert, deselect |
| Transform | Free (move, scale, rotate), Perspective (drag each corner) and Mesh (bend with a 5×5 grid of points); flip horizontal/vertical, rotate 90°, apply or cancel; works on the selection or the whole layer |
| Assist | Symmetry (left-right, top-bottom, four-way, radial 2–16); straight-line ruler with 15° snap; parallel-line ruler |
| Canvas | Pinch zoom, pan, rotate (snaps level near 0°); two-finger tap undo, three-finger tap redo; palm rejection while the stylus draws; "stylus only" mode; flip view; fit to screen; brush cursor on stylus hover; button and tool names on stylus or mouse hover |
| Atelier | Two illustrated home screens, chosen in Settings (spring afternoon by day, summer night in dark mode, or the season of your region). Classic atelier (default): tap the wall of works for the gallery, the easel for a new canvas, the window for the garden. Glass studio, seen from the chair at the work table: the paper starts a new canvas, the paints open the brush bench, the easel continues the latest artwork, the crate under the table opens the gallery. Only the things themselves react to a tap; small labels say what each does |
| Brush bench | A workbench of its own to try, create and adjust brushes and colors on a sheet of paper |
| New canvas | Drag the corners to resize; size in px, mm, cm or in at 72–600 DPI; presets and saved sizes; white, cream, transparent, colored or kraft paper; paper textures (fine grain, cold-press watercolor, linen canvas, kraft), optionally also over the drawing; lined, grid or dotted paper; start from a photo; starting layers; Display P3 wide color; time-lapse per artwork |
| Copying | Reference window (floating or split), light table to trace the reference over the canvas, matching labeled copy grid on the canvas and the reference |
| Files | Autosave when leaving or switching apps and every 2 minutes; export PNG/JPG to Pictures/Plume; save as a layered PSD (layers, folders, masks, blend modes, clipping, locks) for Photoshop, Krita, GIMP, Procreate and others; share; import an image as a layer; save and open whole projects as .plume files |
| Settings | Language (system default, English, Português (Brasil), Español, Français, Deutsch, Italiano, 日本語, 简体中文), S Pen only, palm rejection, color picker style, left-handed layout, haptics |
| Feedback | Every action shows a short status pill (e.g. "Clipped to the layer below"), toggles animate and show their state, tapping outside a panel closes it, brush size previews on the canvas while the slider moves |
| Performance | Layers composited on the GPU (OpenGL ES 3.0) with every blend mode, mask and clipping group; only the changed area is sent and redrawn; falls back to the CPU on its own if the GPU is unavailable or short of memory, and can be turned off in Settings |
| History | Undo/redo for strokes, fills, transforms, selections and layer changes (memory budget sized to the device, 100 steps) |

## Design rules followed

- **Nothing traps the user.** Every panel has a visible Close button. Back closes the top-most panel, then cancels a transform, then leaves focus mode, then returns to the gallery. Focus mode always shows an "Exit focus" button.
- **The app sits under Android.** No forced orientation, theme follows the system dark/light setting, no system settings are changed.
- **Accessible.** Touch targets are at least 48 dp; icon buttons have TalkBack labels; the vertical sliders support TalkBack adjustments; every gesture has a button alternative (undo/redo, fit view).

## Code map

```
app/src/main/java/app/plume/draw/
  MainActivity.kt          gallery <-> editor switch, autosave on stop
  AppViewModel.kt          create/open/save/export/import projects
  engine/
    Document.kt Layer.kt   canvas and layer model, blend modes
    Compositor.kt          flattens layers (dirty-rect, clipping groups)
    Brush.kt               brush presets and stamp generation
    StrokeRenderer.kt      dabs, pressure, stabilizer, rulers, symmetry
    FloodFill.kt           fill and magic-wand region search
    Selection.kt           selection masks and combine modes
    Transform.kt           floating pixels for the Transform tool (free, perspective, mesh)
    PaperTextures.kt       tileable paper textures, made in code
    MemoryBudget.kt        undo memory sized to the device
    History.kt             undo/redo entries
    ProjectIO.kt           project files, PNG export, image import
    PsdWriter.kt           layered Photoshop (.psd) export
    CanvasSpec.kt          new-canvas options, paper, starting layers, saved sizes
  ui/editor/               canvas view, controller, toolbar, panels
  ui/editor/gpu/           GPU compositing: GL renderer, change tracking, canvas surface
  ui/atelier/              the two illustrated home scenes (classic atelier, glass studio), the garden outside, palettes and seasons
  ui/bench/                the brush bench
  ui/hints/                names shown on stylus or mouse hover
  ui/gallery/              atelier home, gallery wall, new-canvas screen
  ui/theme/                colors (light and dark)
  ui/SafeArea.kt           keeps every control clear of the status bar, navigation bar and cutout
```

## Known limits and next steps

- The layers are composited on the GPU (OpenGL ES 3.0); brush strokes are still drawn by the CPU, into the stroke's small area only. Next step: strokes on the GPU too. Wide-color (Display P3) artworks are still composited on the CPU.
- Not yet built: custom brush import, animation, and backup to a folder of your choice (Drive, OneDrive…) without internet access.

## More documentation

- [Security and privacy](SECURITY.md)
- [Releasing and release notes](RELEASING.md)

## License

Copyright (C) 2026 Bruno Battestin

Plume is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

Plume is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the [LICENSE](LICENSE) file for the full text.
