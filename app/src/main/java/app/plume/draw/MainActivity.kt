package app.plume.draw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.plume.draw.ui.editor.EditorScreen
import app.plume.draw.ui.gallery.GalleryScreen
import app.plume.draw.ui.theme.PlumeTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlumeTheme {
                val editor = vm.editor
                if (editor != null) {
                    EditorScreen(
                        c = editor,
                        saving = vm.saving,
                        onClose = { vm.closeEditor() },
                        onExport = { vm.exportCurrent() },
                        onImport = { vm.importIntoCurrent(it) },
                    )
                } else {
                    GalleryScreen(vm)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        vm.autosave()
    }
}
