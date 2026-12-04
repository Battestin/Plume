package app.plume.draw.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable

/**
 * The parts of the screen that belong to the system: the status bar, the navigation bar
 * (gesture line or buttons, at the bottom or at a side) and the camera cutout.
 *
 * The app draws edge to edge, so art and backgrounds may run under them, but nothing you can
 * tap or need to read is ever placed there: every control keeps clear of these insets.
 * Full-screen layers are drawn in the app's own window (not in a separate dialog window), where
 * these insets are always reported.
 */
object SafeArea {
    /** Every side. */
    val all: WindowInsets
        @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    /** For things at the top: the top, plus the left and right sides. */
    val top: WindowInsets
        @Composable get() = all.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

    /** For things at the bottom: the bottom, plus the left and right sides. */
    val bottom: WindowInsets
        @Composable get() = all.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    /** For things along the left or right edge. */
    val sides: WindowInsets
        @Composable get() = all.only(WindowInsetsSides.Horizontal)

    /** For things that can sit anywhere vertically, like a rail. */
    val vertical: WindowInsets
        @Composable get() = all.only(WindowInsetsSides.Vertical)
}
