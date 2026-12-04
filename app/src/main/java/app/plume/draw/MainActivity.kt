package app.plume.draw

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import app.plume.draw.engine.BrushStore
import app.plume.draw.engine.CanvasPresetStore
import app.plume.draw.engine.MemoryBudget
import app.plume.draw.ui.hints.HoverHintHost
import app.plume.draw.engine.PaletteStore
import app.plume.draw.ui.editor.EditorScreen
import app.plume.draw.ui.gallery.GalleryScreen
import app.plume.draw.ui.theme.PlumeTheme

/** AppCompatActivity so the in-app language choice works on every supported Android version. */
class MainActivity : AppCompatActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.init(applicationContext)
        BrushStore.init(applicationContext)
        PaletteStore.init(applicationContext)
        CanvasPresetStore.init(applicationContext)
        MemoryBudget.init(applicationContext)
        if (savedInstanceState == null) {
            AppSettings.beginLaunch()
            window.decorView.postDelayed({ AppSettings.launchSucceeded() }, 8_000)
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Files handed to the share sheet are temporary; remove leftovers from earlier sessions.
        java.io.File(cacheDir, "share").deleteRecursively()
        setContent {
            // Privacy option: keep the art out of screenshots, recordings and the recent-apps preview.
            val secure = AppSettings.blockScreenshots
            LaunchedEffect(secure) {
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!secure)
            }
            // Wide color only while an artwork made in Display P3 is open, and only on screens that can show it.
            val wide = vm.editor?.doc?.wideColor == true
            LaunchedEffect(wide) {
                window.colorMode = if (wide && resources.configuration.isScreenWideColorGamut) ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
                else ActivityInfo.COLOR_MODE_DEFAULT
            }
            PlumeTheme {
                // Names of buttons appear while the pen hovers over them.
                HoverHintHost {
                    // Only one screen exists at a time: while drawing, the atelier and its
                    // animations are gone entirely, so all the work goes to the canvas.
                    val editor = vm.editor
                    if (editor != null) {
                        EditorScreen(editor, vm)
                    } else {
                        GalleryScreen(vm)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        AppSettings.launchSucceeded()
        // Not during a language change: the screen is only being rebuilt.
        if (!isChangingConfigurations) vm.autosave()
    }
}
