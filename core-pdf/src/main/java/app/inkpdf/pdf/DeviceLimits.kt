package app.inkpdf.pdf

import android.app.ActivityManager
import android.content.Context

/** How much page memory to use, scaled to the device. */
data class DeviceLimits(val cachedPages: Int, val pageWidth: Float, val low: Boolean) {
    companion object {
        fun of(context: Context): DeviceLimits {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
            val low = manager.isLowRamDevice || memory.totalMem < 3_500_000_000L
            return if (low) DeviceLimits(3, 1200f, true) else DeviceLimits(6, 2000f, false)
        }
    }
}
