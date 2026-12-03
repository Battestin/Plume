package app.plume.draw

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import app.plume.draw.engine.BrushStore
import app.plume.draw.ui.editor.EditorScreen
import app.plume.draw.ui.gallery.GalleryScreen
import app.plume.draw.ui.theme.PlumeTheme

/** AppCompatActivity so the in-app language choice works on every supported Android version. */
class MainActivity : AppCompatActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.init(applicationContext)
        BrushStore.init(applicationContext)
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
        // Not during a language change: the screen is only being rebuilt.
        if (!isChangingConfigurations) vm.autosave()
    }
}
