package app.plume.draw

import app.plume.draw.engine.PsdWriter
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.plume.draw.engine.SignatureStamp
import app.plume.draw.engine.Signature
import app.plume.draw.engine.CanvasFactory
import app.plume.draw.engine.CanvasOps
import app.plume.draw.engine.CanvasSpec
import app.plume.draw.engine.StartNames
import app.plume.draw.engine.Compositor
import app.plume.draw.engine.Document
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.ProjectInfo
import app.plume.draw.engine.SocialShare
import app.plume.draw.ui.editor.ShareKind
import app.plume.draw.ui.editor.ShareOptions
import app.plume.draw.engine.Timelapse
import app.plume.draw.ui.editor.EditorController
import app.plume.draw.ui.editor.HudKind
import app.plume.draw.ui.editor.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What to do with the photo a new canvas starts from. */
enum class PhotoUse(val labelRes: Int) {
    LAYER(R.string.photo_as_layer), REFERENCE(R.string.photo_as_reference), BOTH(R.string.photo_as_both)
}

/** Canvas changes that make a new canvas size. */
sealed interface CanvasChange {
    data class Rotate(val clockwise: Boolean) : CanvasChange
    data class Resize(val w: Int, val h: Int) : CanvasChange
    data class CanvasSize(val w: Int, val h: Int) : CanvasChange
    data object CropToSelection : CanvasChange
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    var projects by mutableStateOf<List<ProjectInfo>>(emptyList())
        private set
    var editor by mutableStateOf<EditorController?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    /** 0..1 while a time-lapse video is being made, otherwise null. */
    var videoProgress by mutableStateOf<Float?>(null)
        private set
    /** Bumped after saves so gallery thumbnails reload. */
    var thumbsVersion by mutableIntStateOf(0)
        private set
    var galleryMessage by mutableStateOf<UiText?>(null)

    private var frameJob: Job? = null
    private var autosaveJob: Job? = null

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            projects = withContext(Dispatchers.IO) { ProjectIO.list(ctx) }
        }
    }

    private fun attach(c: EditorController) {
        editor = c
        c.onCommit = { scheduleFrame(c) }
        autosaveJob?.cancel()
        // Saves every 2 minutes when something changed, so a crash never costs much work.
        autosaveJob = viewModelScope.launch {
            while (true) {
                delay(120_000)
                // Copying the layers takes a moment: wait for a pause in drawing, never mid-stroke.
                while (editor === c && !c.idleFor(4_000)) delay(1_000)
                if (editor === c && c.modified && !c.busy) save(c)
            }
        }
    }

    /** Takes a time-lapse frame shortly after a change (several quick changes make one frame). */
    private fun scheduleFrame(c: EditorController) {
        if (!c.recordTimelapse) return
        frameJob?.cancel()
        frameJob = viewModelScope.launch {
            delay(400)
            // A small copy is enough for a video frame and much quicker than copying the canvas.
            val out = c.compositor.output
            val s = minOf(1f, Timelapse.FRAME_SIDE.toFloat() / maxOf(out.width, out.height))
            val frame = Bitmap.createScaledBitmap(out, (out.width * s).toInt().coerceAtLeast(16), (out.height * s).toInt().coerceAtLeast(16), true)
            withContext(Dispatchers.IO) { runCatching { Timelapse.capture(ctx, c.projectId, frame) } }
            if (frame !== out) frame.recycle()
        }
    }

    /**
     * Creates a canvas from the choices on the new-canvas screen. When [photo] is set, the
     * picture is added as a layer and/or opened as the reference.
     */
    fun create(spec: CanvasSpec, names: StartNames, photo: Uri? = null, photoUse: PhotoUse = PhotoUse.LAYER) {
        val w = spec.width.coerceIn(16, ProjectIO.MAX_SIDE)
        val h = spec.height.coerceIn(16, ProjectIO.MAX_SIDE)
        loading = true
        viewModelScope.launch {
            try {
                val asLayer = photo != null && photoUse != PhotoUse.REFERENCE
                val asReference = photo != null && photoUse != PhotoUse.LAYER
                val layerPhoto = if (asLayer) {
                    withContext(Dispatchers.IO) { runCatching { ProjectIO.decodeImport(ctx, photo!!, w, h) }.getOrNull() }
                } else null
                val refPhoto = if (asReference) {
                    withContext(Dispatchers.IO) { runCatching { ProjectIO.decodeImport(ctx, photo!!, 2048, 2048) }.getOrNull() }
                } else null
                if (photo != null && layerPhoto == null && refPhoto == null) galleryMessage = UiText(R.string.msg_import_failed)
                val doc = withContext(Dispatchers.Default) {
                    CanvasFactory.build(spec.copy(width = w, height = h), names, layerPhoto)
                }
                layerPhoto?.recycle()
                val c = EditorController(doc, ProjectIO.newId(), spec.name.ifBlank { "Untitled" }, viewModelScope)
                if (refPhoto != null) {
                    c.reference = refPhoto
                    c.referenceMode = app.plume.draw.ui.editor.ReferenceMode.FLOATING
                }
                attach(c)
                save(c, force = true)
            } catch (e: OutOfMemoryError) {
                galleryMessage = UiText(R.string.msg_no_memory_size, listOf(w, h))
            } finally {
                loading = false
            }
        }
    }

    fun open(id: String) {
        loading = true
        viewModelScope.launch {
            try {
                val (name, doc) = withContext(Dispatchers.IO) { ProjectIO.load(ctx, id) }
                val c = EditorController(doc, id, name, viewModelScope)
                c.reference = withContext(Dispatchers.IO) { runCatching { ProjectIO.loadReference(ctx, id) }.getOrNull() }
                attach(c)
            } catch (e: Exception) {
                galleryMessage = UiText(R.string.msg_open_failed)
            } catch (e: OutOfMemoryError) {
                galleryMessage = UiText(R.string.msg_no_memory_open)
            } finally {
                loading = false
            }
        }
    }

    private suspend fun save(c: EditorController, force: Boolean = false) {
        if (saving) return
        if (!force && !c.modified) {
            // Names can change without touching pixels.
            withContext(Dispatchers.IO) { runCatching { ProjectIO.rename(ctx, c.projectId, c.name) } }
            return
        }
        saving = true
        try {
            // Copies are quick; the slow file writing then runs while drawing continues.
            val composite = c.flattened()
            val snapshot = c.doc.snapshot()
            val name = c.name
            val reference = c.reference
            c.markSaved()
            withContext(Dispatchers.IO) { ProjectIO.save(ctx, c.projectId, name, snapshot, composite, reference) }
            snapshot.layers.forEach { it.bitmap.recycle(); it.mask?.recycle() }
            composite.recycle()
            thumbsVersion++
        } catch (e: Exception) {
            c.toast(R.string.msg_save_failed, e.message ?: "?")
        } catch (e: OutOfMemoryError) {
            c.toast(R.string.msg_save_failed, "memory")
        } finally {
            saving = false
        }
    }

    /** Called when the app goes to the background. */
    fun autosave() {
        val c = editor ?: return
        viewModelScope.launch { save(c) }
    }

    fun closeEditor() {
        val c = editor ?: return
        if (saving) return
        viewModelScope.launch {
            c.applyTransform()
            c.applyGradient()
            save(c)
            autosaveJob?.cancel()
            editor = null
            refresh()
        }
    }

    /** An export waiting for the user to place the signature. */
    sealed interface PendingExport {
        data class Save(val format: ProjectIO.ImageFormat) : PendingExport
        data class Share(val options: ShareOptions, val onReady: (Uri, String) -> Unit) : PendingExport
    }

    var pendingExport by mutableStateOf<PendingExport?>(null)
        private set

    private fun signing() = AppSettings.signOnExport && Signature.exists(ctx)

    /** Saves the image, first letting the user place the signature when that is turned on. */
    fun requestExport(format: ProjectIO.ImageFormat) {
        if (signing()) pendingExport = PendingExport.Save(format) else exportCurrent(format)
    }

    /** Shares, first letting the user place the signature on images when that is turned on. */
    fun requestShare(o: ShareOptions, onReady: (Uri, String) -> Unit) {
        if (o.kind == ShareKind.IMAGE && signing()) pendingExport = PendingExport.Share(o, onReady) else share(o, null, onReady)
    }

    fun cancelSigned() { pendingExport = null }

    fun confirmSigned(stamp: SignatureStamp) {
        val p = pendingExport ?: return
        pendingExport = null
        AppSettings.updateSignStamp(stamp)
        when (p) {
            is PendingExport.Save -> exportCurrent(p.format, stamp)
            is PendingExport.Share -> share(p.options, stamp, p.onReady)
        }
    }

    /** The flattened artwork with the signature on it, when there is one to place. */
    private fun signed(art: Bitmap, stamp: SignatureStamp?): Bitmap {
        if (stamp == null) return art
        val sig = Signature.load(ctx) ?: return art
        val out = Signature.stamp(art, sig, stamp)
        sig.recycle()
        if (out !== art) art.recycle()
        return out
    }

    fun exportCurrent(format: ProjectIO.ImageFormat, stamp: SignatureStamp? = null) {
        val c = editor ?: return
        viewModelScope.launch {
            val flat = c.flattened()
            val uri = withContext(Dispatchers.IO) {
                val bmp = signed(flat, stamp)
                ProjectIO.exportImage(ctx, bmp, c.name, format).also { bmp.recycle() }
            }
            if (uri != null) c.toast(R.string.msg_saved_to_pictures) else c.toast(R.string.msg_export_failed)
        }
    }

    /**
     * Prepares a file for the share sheet (Instagram, WhatsApp, TikTok…) and hands its link
     * and type to [onReady]. Images are framed for social apps when asked; videos are the time-lapse.
     */
    fun share(o: ShareOptions, stamp: SignatureStamp? = null, onReady: (Uri, String) -> Unit) {
        val c = editor ?: return
        if (o.kind == ShareKind.VIDEO) {
            if (videoProgress != null) return
            if (Timelapse.frameCount(ctx, c.projectId) < 2) { c.toast(R.string.msg_timelapse_empty); return }
            videoProgress = 0f
            viewModelScope.launch {
                val uri = withContext(Dispatchers.Default) {
                    runCatching { Timelapse.shareFile(ctx, c.projectId, c.name) { p -> videoProgress = p } }.getOrNull()
                }
                videoProgress = null
                if (uri != null) onReady(uri, "video/mp4") else c.toast(R.string.msg_export_failed)
            }
            return
        }
        viewModelScope.launch {
            val flat = c.flattened()
            val uri = withContext(Dispatchers.Default) {
                val art = signed(flat, stamp)
                shareImageFile(art, c.name, o).also { art.recycle() }
            }
            if (uri != null) onReady(uri, o.format.mime) else c.toast(R.string.msg_export_failed)
        }
    }

    /** Same as [share], for an artwork in the gallery (images only). */
    fun shareProject(id: String, o: ShareOptions, onReady: (Uri, String) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val (name, doc) = ProjectIO.load(ctx, id)
                    val comp = Compositor(doc.width, doc.height, doc.colorSpace)
                    comp.render(doc.layers, null, { doc.shown(it) }, { doc.effectiveOpacity(it) }) { it.bitmap }
                    shareImageFile(comp.output, name, o)
                }.getOrNull()
            }
            if (uri != null) onReady(uri, o.format.mime) else galleryMessage = UiText(R.string.msg_export_failed)
        }
    }

    private fun shareImageFile(art: Bitmap, name: String, o: ShareOptions): Uri? = runCatching {
        val framed = SocialShare.frame(art, o.framing, o.background)
        val uri = ProjectIO.shareFile(ctx, framed, name, o.format)
        framed.recycle()
        uri
    }.getOrNull()

    fun exportTimelapse() {
        val c = editor ?: return
        if (videoProgress != null) return
        if (Timelapse.frameCount(ctx, c.projectId) < 2) { c.toast(R.string.msg_timelapse_empty); return }
        videoProgress = 0f
        viewModelScope.launch {
            val uri = withContext(Dispatchers.Default) {
                runCatching { Timelapse.export(ctx, c.projectId, c.name) { p -> videoProgress = p } }.getOrNull()
            }
            videoProgress = null
            if (uri != null) c.toast(R.string.msg_video_saved) else c.toast(R.string.msg_export_failed)
        }
    }

    fun importIntoCurrent(uri: Uri) {
        val c = editor ?: return
        viewModelScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) { ProjectIO.decodeImport(ctx, uri, c.doc.width, c.doc.height) }
                c.importImage(bmp)
                bmp.recycle()
            } catch (e: Exception) {
                c.toast(R.string.msg_import_failed)
            }
        }
    }

    /** Loads a picture from the device as the floating reference. */
    fun loadReference(uri: Uri) {
        val c = editor ?: return
        viewModelScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) { ProjectIO.decodeImport(ctx, uri, 2048, 2048) }
                c.reference = bmp
                if (c.referenceMode == app.plume.draw.ui.editor.ReferenceMode.HIDDEN) {
                    c.referenceMode = app.plume.draw.ui.editor.ReferenceMode.FLOATING
                }
                c.markModified()
            } catch (e: Exception) {
                c.toast(R.string.msg_import_failed)
            }
        }
    }

    /**
     * Changes the canvas size. History restarts (these changes are not undoable), so the
     * artwork is saved first; the new canvas keeps the colors, tool and reference.
     */
    fun changeCanvas(change: CanvasChange) {
        val old = editor ?: return
        viewModelScope.launch {
            old.applyTransform()
            old.applyGradient()
            save(old, force = true)
            val src = old.doc
            val newDoc = withContext(Dispatchers.Default) {
                runCatching {
                    when (change) {
                        is CanvasChange.Rotate -> CanvasOps.rotate90(src, change.clockwise)
                        is CanvasChange.Resize -> CanvasOps.resize(src, change.w, change.h)
                        is CanvasChange.CanvasSize -> CanvasOps.canvasSize(src, change.w, change.h)
                        CanvasChange.CropToSelection -> {
                            val r = Rect(old.selection?.bounds ?: return@runCatching null)
                            if (!r.intersect(0, 0, src.width, src.height) || r.width() < 2 || r.height() < 2) null
                            else CanvasOps.crop(src, r)
                        }
                    }
                }.getOrNull()
            }
            if (newDoc == null) { old.toast(R.string.msg_canvas_change_failed); return@launch }
            val c = EditorController(newDoc, old.projectId, old.name, viewModelScope)
            c.primaryColor = old.primaryColor
            c.secondaryColor = old.secondaryColor
            c.recentColors.addAll(old.recentColors)
            c.reference = old.reference
            c.referenceMode = old.referenceMode
            c.brushSize = old.brushSize
            c.brushOpacity = old.brushOpacity
            attach(c)
            old.release()
            c.markModified()
            save(c, force = true)
            c.showHud(HudKind.DONE, R.string.hud_canvas_changed, newDoc.width, newDoc.height)
        }
    }

    fun exportProject(id: String, format: ProjectIO.ImageFormat = ProjectIO.ImageFormat.PNG) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val (name, doc) = ProjectIO.load(ctx, id)
                    val comp = Compositor(doc.width, doc.height, doc.colorSpace)
                    comp.render(doc.layers, null, { doc.shown(it) }, { doc.effectiveOpacity(it) }) { it.bitmap }
                    ProjectIO.exportImage(ctx, comp.output, name, format) != null
                }.getOrDefault(false)
            }
            galleryMessage = UiText(if (ok) R.string.msg_saved_to_pictures else R.string.msg_export_failed)
        }
    }

    fun rename(id: String, name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { ProjectIO.rename(ctx, id, name) } }
            refresh()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ProjectIO.delete(ctx, id) }
            AppSettings.forgetAtelierPick(id)
            refresh()
        }
    }

    /** Saves the open artwork as a layered Photoshop file (.psd) where the user chose. */
    fun exportCurrentPsd(uri: Uri) {
        val c = editor ?: return
        viewModelScope.launch {
            val composite = c.flattened()
            val snapshot = c.doc.snapshot()
            val ok = withContext(Dispatchers.IO) { writePsd(uri, snapshot, composite) }
            snapshot.layers.forEach { it.bitmap.recycle(); it.mask?.recycle() }
            composite.recycle()
            c.toast(if (ok) R.string.msg_psd_saved else R.string.msg_export_failed)
        }
    }

    /** Same as [exportCurrentPsd], for an artwork in the gallery. */
    fun exportProjectPsd(id: String, uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val (_, doc) = ProjectIO.load(ctx, id)
                    val comp = Compositor(doc.width, doc.height, doc.colorSpace)
                    comp.render(doc.layers, null, { doc.shown(it) }, { doc.effectiveOpacity(it) }) { it.bitmap }
                    writePsd(uri, doc, comp.output).also { doc.layers.forEach { l -> l.bitmap.recycle(); l.mask?.recycle() } }
                }.getOrDefault(false)
            }
            galleryMessage = UiText(if (ok) R.string.msg_psd_saved else R.string.msg_export_failed)
        }
    }

    /** Writes the .psd; on any failure (also running out of memory) the half-written file is removed. */
    private fun writePsd(uri: Uri, doc: Document, composite: Bitmap): Boolean {
        val ok = runCatching {
            ctx.contentResolver.openOutputStream(uri, "wt")?.use {
                PsdWriter.write(doc, composite, it, java.io.File(ctx.cacheDir, "psd"))
            } != null
        }.getOrDefault(false)
        if (!ok) runCatching { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, uri) }
        return ok
    }

    /** Saves the whole artwork as a .plume file where the user chose (Drive, Files, …). */
    fun exportProjectFile(id: String, uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { ProjectIO.exportProjectFile(ctx, id, it) } != null
                }.getOrDefault(false)
            }
            galleryMessage = UiText(if (ok) R.string.msg_project_exported else R.string.msg_export_failed)
        }
    }

    /** Opens a .plume file as a new artwork in the gallery. */
    fun importProjectFile(uri: Uri) {
        loading = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { ProjectIO.importProjectFile(ctx, it) } != null
                }.getOrDefault(false)
            }
            loading = false
            galleryMessage = UiText(if (ok) R.string.msg_project_imported else R.string.msg_project_import_failed)
            refresh()
        }
    }

    /** Hangs a work in the atelier or takes it down; says so when the wall is full. */
    fun toggleAtelierPick(id: String) {
        if (!AppSettings.toggleAtelierPick(id)) galleryMessage = UiText(R.string.msg_atelier_full, listOf(ATELIER_WALL))
    }
}
