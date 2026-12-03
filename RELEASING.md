# Releasing Plume

Each release is a Git tag (`v0.1.0`, `v0.2.0`, …) with an APK attached.
From v0.2.0 on, the **Build APK** workflow attaches the APK by itself when a release is published.

## Before a release

1. Raise `versionCode` (+1) and `versionName` in `app/build.gradle.kts`.
2. Push the code and wait for a green build in **Actions**.

## Publish

1. **Releases › Draft a new release**.
2. **Choose a tag**: type the new tag (for example `v0.3.0`) and pick **Create new tag on publish**.
3. **Target**: `main` (or the exact commit for an older version).
4. **Release title**: `Plume v0.3.0`.
5. Paste the notes, then **Publish release**.
6. Wait about 5–10 minutes: `plume-v0.3.0.apk` appears under **Assets**.

## Release notes

### v0.3.0

**New**
- Atelier home: artworks hang on a studio wall as stretched canvases, with a day and a night look.
- New canvas on an easel: the preview takes the chosen proportions; presets include A4.
- Reference image: floating window (move, resize, minimize) or split screen; pinch to zoom; pick colors from it.
- Stroke eraser that removes whole strokes, next to the pixel eraser (default).
- S Pen button actions: tap to toggle the eraser (default), hold to erase, hold to pick color, tap to undo.
- Smudge and blur tool; image adjustments (hue, saturation, brightness, contrast, blur).
- Hold to make a shape (line, circle, ellipse) and hold to pick a color; both on by default and easy to turn off.
- Grid and one- or two-point perspective guides, with a perspective ruler.
- Text tool, layer folders, saved palettes (also from the reference), pressure curve.
- Canvas: flip, rotate, resize, canvas size, crop to selection.
- Time-lapse recording and MP4 export; JPG export and sharing.
- Autosave every 2 minutes; type exact size and opacity; gesture tips on first use.

**Changed**
- Hue ring triangle is the default color picker; palm rejection on; "S Pen only" on for devices with a pen.
- Fixed hard-to-read text and icons in dark mode.

### v0.2.0

**New**
- Brush studio: create, duplicate, edit, rename, delete and reset brushes, with a live preview and a try pad.
- Color picker: hue ring with triangle, switchable with the square picker.
- Languages: English, Português (Brasil), Español, Français, Deutsch, Italiano, 日本語, 简体中文.
- S Pen only mode and palm rejection.
- Status messages after every action; clearer layer options.
- Tapping outside a panel closes it.

**Changed**
- Cleaner floating interface; undo and redo moved to the side rail.
- Brush size preview on the canvas while the size slider moves.

### v0.1.0

First version.
- Brushes with pen pressure, stabilizer, rulers and symmetry.
- Layers with blend modes, clipping, locks and transparency lock.
- Color picker, eyedropper, fill and gradient.
- Lasso, magic wand and transform.
- Gallery with autosave, PNG export and image import.
