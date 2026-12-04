package app.plume.draw.engine

import android.app.ActivityManager
import android.content.Context

/**
 * How much memory undo may keep, based on the device. Large canvases make each undo step
 * big, and a phone or tablet with less memory must not be pushed until the system closes
 * the app.
 */
object MemoryBudget {
    var historyBytes: Long = 256L * 1024 * 1024
        private set

    fun init(context: Context) {
        val am = context.getSystemService(ActivityManager::class.java) ?: return
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        // About 1/24 of the device memory, between 96 and 256 MB (64 MB on low-memory devices).
        historyBytes = if (am.isLowRamDevice) 64L shl 20 else (info.totalMem / 24).coerceIn(96L shl 20, 256L shl 20)
    }
}
