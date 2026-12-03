package ai.jarvis.app.runtime

import android.app.ActivityManager
import android.content.Context
import android.os.Build

class ModelResourceController(private val context: Context) {

    data class MemorySnapshot(
        val totalMemMb: Long,
        val availMemMb: Long,
        val isLowMemory: Boolean,
        val thresholdMb: Long,
        val recommendedThreads: Int
    )

    fun getMemorySnapshot(): MemorySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalMb = memInfo.totalMem / (1024 * 1024)
        val availMb = memInfo.availMem / (1024 * 1024)
        val threshMb = memInfo.threshold / (1024 * 1024)

        // For MediaTek Dimensity 7050 (8 cores: 2x Cortex-A78 @ 2.6GHz, 6x Cortex-A55 @ 2.0GHz)
        val threads = if (availMb < 1024 || memInfo.lowMemory) {
            2
        } else if (availMb < 2048) {
            4
        } else {
            6
        }

        return MemorySnapshot(
            totalMemMb = totalMb,
            availMemMb = availMb,
            isLowMemory = memInfo.lowMemory,
            thresholdMb = threshMb,
            recommendedThreads = threads
        )
    }

    fun isUnderMemoryPressure(): Boolean {
        val snapshot = getMemorySnapshot()
        return snapshot.isLowMemory || snapshot.availMemMb < 600
    }
}
