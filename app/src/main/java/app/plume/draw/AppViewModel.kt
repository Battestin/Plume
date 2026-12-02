package app.plume.draw

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.plume.draw.engine.Compositor
import app.plume.draw.engine.Document
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.ProjectInfo
import app.plume.draw.ui.editor.EditorController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    /** Bumped after saves so gallery thumbnails reload. */
    var thumbsVersion by mutableIntStateOf(0)
        private set
    var galleryMessage by mutableStateOf<String?>(null)

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            projects = withContext(Dispatchers.IO) { ProjectIO.list(ctx) }
        }
    }

    fun create(name: String, width: Int, height: Int) {
        val w = width.coerceIn(16, ProjectIO.MAX_SIDE)
        val h = height.coerceIn(16, ProjectIO.MAX_SIDE)
        loading = true
        viewModelScope.launch {
            try {
                val doc = withContext(Dispatchers.Default) { Document.blank(w, h) }
                val c = EditorController(doc, ProjectIO.newId(), name.ifBlank { "Untitled" }, viewModelScope)
                editor = c
                save(c, force = true)
            } catch (e: OutOfMemoryError) {
                galleryMessage = "Not enough memory for a $w × $h canvas. Try a smaller size."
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
                editor = EditorController(doc, id, name, viewModelScope)
            } catch (e: Exception) {
                galleryMessage = "Could not open this artwork."
            } catch (e: OutOfMemoryError) {
                galleryMessage = "Not enough memory to open this artwork."
            } finally {
                loading = false
            }
        }
    }

    private suspend fun save(c: EditorController, force: Boolean = false) {
        if (!force && !c.modified) {
            // Names can change without touching pixels.
            withContext(Dispatchers.IO) { runCatching { ProjectIO.rename(ctx, c.projectId, c.name) } }
            return
        }
        saving = true
        try {
            c.applyTransform()
            val composite = c.flattened()
            withContext(Dispatchers.IO) { ProjectIO.save(ctx, c.projectId, c.name, c.doc, composite) }
            composite.recycle()
            c.markSaved()
            thumbsVersion++
        } catch (e: Exception) {
            c.toast("Saving failed: ${e.message ?: "unknown error"}")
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
            save(c)
            editor = null
            refresh()
        }
    }

    fun exportCurrent() {
        val c = editor ?: return
        viewModelScope.launch {
            val bmp = c.flattened()
            val uri = withContext(Dispatchers.IO) { ProjectIO.exportPng(ctx, bmp, c.name) }
            bmp.recycle()
            c.toast(if (uri != null) "Saved to Pictures/Plume" else "Export failed")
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
                c.toast("Could not import that image")
            }
        }
    }

    fun exportProject(id: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val (name, doc) = ProjectIO.load(ctx, id)
                    val comp = Compositor(doc.width, doc.height)
                    comp.render(doc.layers, null) { it.bitmap }
                    ProjectIO.exportPng(ctx, comp.output, name) != null
                }.getOrDefault(false)
            }
            galleryMessage = if (ok) "Saved to Pictures/Plume" else "Export failed"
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
            refresh()
        }
    }
}
