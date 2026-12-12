**English** · [Português (Brasil)](RELEASING.pt-BR.md)

# Releasing Plume

Each release is a Git tag (`v0.1.0`, `v0.2.0`, …) with an APK attached.
From v0.2.0 on, the **Build APK** workflow attaches the APK by itself when a release is published.

## Before a release

1. Raise `versionCode` (+1) and `versionName` in `app/build.gradle.kts`.
2. Push the code and wait for a green build in **Actions**.

## Publish

1. **Releases › Draft a new release**.
2. **Choose a tag**: type the new tag (for example `v0.7.0`) and pick **Create new tag on publish**.
3. **Target**: `main` (or the exact commit for an older version).
4. **Release title**: `Plume v0.7.0`.
5. Paste the notes, then **Publish release**.
6. Wait about 5–10 minutes: `plume-v0.7.0.apk` appears under **Assets**.

## Release notes

### v0.9.1

**Fixed**
- The Blur mode of the smudge tool now gives a smooth, soft blur. Before, it looked blocky and barely changed opaque paint.
- Blur now follows the Strength slider and the soft brush edge, and it respects selections and locked transparency.

### v0.9.0

**New**
- The layers are now composited on the GPU (OpenGL ES 3.0). Large canvases with many layers stay smooth while you draw, move layers, or change a layer's opacity, blend mode or visibility. Only the area that changed is sent to the GPU and redrawn.
- Everything looks the same as before: the same 17 blend modes, masks, clipping groups, folder opacity, checkerboard and paper shadow.
- Settings › Layout and feedback › Draw with the graphics chip (GPU), on by default. If the GPU is unavailable, runs short of memory or reports an error, the app goes back to the CPU on its own, without losing anything.

**Notes**
- Brush strokes are still drawn by the CPU, in the stroke's area only; drawing them on the GPU is the next step.
- Wide-color (Display P3) artworks are composited on the CPU for now.

### v0.8.0

**New**
- Save as PSD: Canvas and export › Save as PSD (layers), or Export as PSD in an artwork's menu in the gallery. You choose where (Files, Drive…). Every layer keeps its pixels, name, visibility, opacity, blend mode, clipping, lock and mask; folders stay folders. Opens in Photoshop, Krita, GIMP, Procreate, Affinity and others. Wide-color artworks are converted to sRGB.

**Fixed**
- The screen to place your signature had its Cancel and Export buttons under the navigation bar on devices that use the three navigation buttons, so they could not be tapped. It now keeps clear of the bars, like the rest of the app.

**Changed**
- Every control in the app now keeps clear of the status bar, the navigation bar (at the bottom or at a side) and the camera cutout: the editor's top bar, side rail, tool dock and panels, the home screens, the gallery, the garden, and messages at the bottom. Art and backgrounds still run edge to edge.
- The floating reference window and its bubble can no longer be dragged under a system bar, and come back into view after the screen turns.
- On narrow screens, the buttons of the signature pad and of the signature placer move to a second line instead of being pushed off the edge. The signature pad scrolls on short screens.

### v0.7.0

**New**
- Signature: sign right in the app on a small pad (pen pressure, ink color, thickness; the background stays transparent), or choose a PNG of it (a photo on paper works too: the paper turns transparent). When you save or share an image, you can place it anywhere on the artwork, drag it, pinch or use the slider to size it, or send it to a corner.

**Changed**
- The labels on the home screens are now part of the room: a brass plaque, a paper tag, letters burned into the crate. They sit on the thing they name and never over an artwork.
- More photographic home screens: a fine grain over the room, and in the glass studio the garden is softly out of focus. Both are drawn once, so drawing stays as fast as before.
- Menus are organized into cards by topic, like the new canvas screen: Settings, Canvas and export, Assist, brush settings and Share.
- The glass studio's table: a cutting mat with a fresh sheet taped at the corners, a real pencil and paint tubes.

### v0.6.0

**New**
- Two home screens, chosen in Settings › Home screen. The classic atelier stays the default, now with a wall of works: the latest artworks clipped to a wire grid, each in its own proportions. The new glass studio is seen from your seat at the work table, with the garden all around: the paper on the table starts a new canvas, the paints and brushes open the brush bench, the easel shows and continues your latest artwork, and the crate under the table holds the gallery.
- Small, quiet labels show what you can tap on the home screen (they can be turned off in Settings).
- Brush bench: a workbench of its own to try brushes on a sheet of paper, pick colors from paint pots or the color wheel, and create, duplicate and adjust brushes.

**Changed**
- Gradient: drag to place it, then drag its two ends to adjust it, change colors or mode, and Apply or Cancel. A tap or a tiny movement no longer changes the canvas.
- New canvas: options are grouped into cards (size, paper, photo, layers and recording, print and color), with the name and size always at the top.
- Hover names show the tool name and, below it in smaller text, what it does.
- The color triangle and square are smaller, leaving more room in the color panel.
- Resizing a new canvas snaps more firmly to common proportions and keeps them exactly.

### v0.5.1

**Fixed**
- The app closed when creating a new canvas or opening an artwork.

**Changed**
- The garden behind the atelier window is new: Haru and Indi Maria sit side by side under the sky. Indi pats Haru's cheek with her paw, then they lean in and nuzzle while fireflies swirl around them (motes of light by day).
- Indi Maria now has her white chest, belly and paws, with tabby on her back, head and tail.

### v0.5.0

**New**
- Names on hover: hold the S Pen (or a mouse) over a button or tool without touching, and its name and what it does appear.
- Transform has three shapes: Free (move, scale, rotate), Perspective (drag each corner on its own) and Mesh (bend the piece with a grid of points).
- Paper textures for new canvases: fine grain, cold-press watercolor, linen canvas and kraft. They can also sit over the drawing, so the grain shows through the paint.
- In the atelier, tap the window to look out at the garden.

**Changed**
- The atelier has softer, more natural light (light on the wall, sunlight on the floor, soft shadows) and sits below the title bar instead of under it.
- Only the things themselves react to a tap: the wall opens the gallery, the easel starts a canvas, the window opens the garden. Furniture, the floor and the curtains do nothing.
- Clearer names, as other drawing apps call them: Clipping mask, QuickShape, Fade out / Two colors (gradient), Whole-stroke eraser, Fit to screen, and others. Many Portuguese texts were reviewed.
- Starting layers on the new canvas screen are a clear list ("Sketch, ink and color").

**Fixed**
- Gradient: tapping the canvas no longer freezes or crashes the app. The gradient is drawn only while you drag, and only inside the selection.
- If the app ever closes by itself right after opening, the next start opens the home screen in a simpler form, so it cannot keep crashing.
- Lasso: the selection follows the drawn outline exactly, with a preview while drawing.
- Falling petals and fireflies now stay outside, behind the window frames.
- Moving and drawing are smoother: the screen updates once per frame, autosave waits until you pause, the home screen is fully stopped while you draw, and undo memory adapts to the device.

### v0.4.1

**Fixed**
- v0.4.0 did not build (four compile errors: the wide-color constant, a drawing helper, and two size checks on the new canvas screen).

**New**
- Light table: lay the reference over the canvas, at the opacity you choose, and trace it. It is never saved into the artwork.
- Copy grid: the same labeled grid (A1, B2…) on the canvas and on the reference, to copy one square at a time.
- Drag layers by their handle to reorder them; drop on a folder to put a layer inside it.
- Layer masks: hide parts of a layer without erasing them. On the mask the brush hides and the eraser brings back. Invert, switch off, apply or delete a mask; add one from a selection.
- Project files: save a whole artwork (layers, masks, folders, reference) as a .plume file to Drive or Files, and open it again later.
- Choose which works hang in the atelier (up to three) from each work's menu in the gallery.

### v0.4.0

**New**
- The atelier home is now an illustrated backyard studio: ivory boiserie, oak parquet, French doors to the garden, brass picture lights. Your three latest works hang on the wall.
- Tap the wall to step into the gallery, where every work hangs framed and lit. Tap the easel to start a canvas.
- Light mode is a spring afternoon and dark mode a warm summer night. In Settings › Atelier seasons, the scene can follow your region's season (from the date and time zone, no location access) or stay in one season.
- New canvas screen: drag the canvas corners to resize (with snapping to common proportions), type the size in px, mm, cm or in at 72–600 DPI, or pick a preset. Save your own sizes.
- Canvas options: white, transparent, colored, kraft or watercolor paper; lined, grid or dotted paper on a separate locked layer; start from a photo (as a layer, as the reference, or both); starting layers (Sketch, Ink, Color or a custom count); Display P3 wide color; time-lapse on or off for each artwork.
- Layers: select several layers to delete, hide, show or move into a folder at once (one undo brings them back).

**Changed**
- Layers panel: more room for the list, larger thumbnails, a slim bar for blend mode, opacity and quick actions, and "More" for all layer options. Wider on tablets.
- The new canvas screen stays above the keyboard in landscape.
- "Stretch canvas" is now "Create canvas".
- Time-lapse in Settings is now the default for new artworks; each artwork has its own switch.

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
