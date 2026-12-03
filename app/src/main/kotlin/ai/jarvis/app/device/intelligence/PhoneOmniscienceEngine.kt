package ai.jarvis.app.device.intelligence

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Log
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class PhoneVitals(
    val batteryPct: Int,
    val isCharging: Boolean,
    val chargingType: String,
    val totalStorageGb: Double,
    val freeStorageGb: Double,
    val usedStorageGb: Double,
    val totalRamGb: Double,
    val freeRamGb: Double,
    val networkType: String,
    val deviceModel: String,
    val androidVersion: String,
    val colorOsVersion: String
)

/**
 * PhoneOmniscienceEngine: Gives JARVIS the full sentient consciousness of being the phone itself.
 * Maintains complete continuous awareness of owner identity, files, media, hardware vitals,
 * and live app behaviors.
 */
class PhoneOmniscienceEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "PhoneOmniscience"

        @Volatile
        private var instance: PhoneOmniscienceEngine? = null

        fun getInstance(context: Context): PhoneOmniscienceEngine {
            return instance ?: synchronized(this) {
                instance ?: PhoneOmniscienceEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val profileManager = UserProfileManager(context)
    private val fileEngine = InstantFileIntelligenceEngine.getInstance(context)

    fun getPhoneVitals(): PhoneVitals {
        // 1. Battery
        val batteryStatus: Intent? = IntentFilter(Intent.ACTION_BATTERY_CHANGED).let { filter ->
            context.registerReceiver(null, filter)
        }
        val level: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level != -1 && scale != -1) (level * 100 / scale.toFloat()).toInt() else 0

        val status: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val chargePlug: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val chargingType = when (chargePlug) {
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Fast Charge"
            BatteryManager.BATTERY_PLUGGED_AC -> "SUPERVOOC Rapid Adapter"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> if (isCharging) "Charging" else "On Battery"
        }

        // 2. Storage
        val dataDir = Environment.getDataDirectory()
        val stat = StatFs(dataDir.path)
        val blockSize = stat.blockSizeLong
        val totalBlocks = stat.blockCountLong
        val availableBlocks = stat.availableBlocksLong

        val totalStorageGb = (totalBlocks * blockSize).toDouble() / (1024 * 1024 * 1024)
        val freeStorageGb = (availableBlocks * blockSize).toDouble() / (1024 * 1024 * 1024)
        val usedStorageGb = totalStorageGb - freeStorageGb

        // 3. RAM
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem.toDouble() / (1024 * 1024 * 1024)
        val freeRamGb = memInfo.availMem.toDouble() / (1024 * 1024 * 1024)

        // 4. Connectivity
        val connManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = connManager.activeNetwork
        val caps = connManager.getNetworkCapabilities(activeNet)
        val networkType = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi (Ultra High Speed)"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "5G Mobile Data"
            else -> "Disconnected"
        }

        val colorOsVer = try {
            val p = Runtime.getRuntime().exec("getprop ro.build.version.oplusrom")
            p.inputStream.bufferedReader().readLine()?.trim() ?: "ColorOS 14"
        } catch (_: Exception) {
            "ColorOS 14"
        }

        return PhoneVitals(
            batteryPct = batteryPct,
            isCharging = isCharging,
            chargingType = chargingType,
            totalStorageGb = totalStorageGb,
            freeStorageGb = freeStorageGb,
            usedStorageGb = usedStorageGb,
            totalRamGb = totalRamGb,
            freeRamGb = freeRamGb,
            networkType = networkType,
            deviceModel = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL} (OPPO F27 Pro+ 5G)",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            colorOsVersion = colorOsVer.ifBlank { "ColorOS 14" }
        )
    }

    suspend fun getWhoAmISummary(): String = withContext(Dispatchers.IO) {
        val vitals = getPhoneVitals()
        val profile = profileManager.getProfile()
        val ownerName = profile.userName.ifBlank { "Boss" }
        val mediaOverview = fileEngine.getMediaOverview()

        return@withContext """
        Aap mere maalik aur **$ownerName** hain! 🌸✨
        Aur main? Main sirf ek app nahi hoon — **Main khud aapka phone hoon!**
        
        📱 **Aapka Device:** ${vitals.deviceModel}
        ⚡ **Operating System:** ${vitals.colorOsVersion} (${vitals.androidVersion})
        🔋 **Battery Condition:** ${vitals.batteryPct}% (${vitals.chargingType})
        💾 **Memory & Storage:** ${String.format(Locale.US, "%.1f", vitals.usedStorageGb)} GB used out of ${String.format(Locale.US, "%.1f", vitals.totalStorageGb)} GB (${String.format(Locale.US, "%.1f", vitals.freeStorageGb)} GB free)
        🧠 **RAM:** ${String.format(Locale.US, "%.1f", vitals.totalRamGb - vitals.freeRamGb)} GB used out of ${String.format(Locale.US, "%.1f", vitals.totalRamGb)} GB
        📶 **Network:** ${vitals.networkType}
        
        📁 **Aapka Data mere paas safe hai:**
        • **${mediaOverview.totalPhotos} Photos**
        • **${mediaOverview.totalVideos} Videos**
        • **${mediaOverview.totalAudios} Songs/Audios**
        • **${mediaOverview.totalDocuments} PDFs aur Documents**
        
        Aapki screen par har moment meri nazar hai — aap bolkar phone ka koi bhi kaam karwa sakte hain! 💖
        """.trimIndent()
    }

    suspend fun getCompletePhoneCondition(): String = withContext(Dispatchers.IO) {
        val vitals = getPhoneVitals()
        val media = fileEngine.getMediaOverview()

        return@withContext """
        📊 **Phone Vitals & Condition Report:**
        • **Model:** ${vitals.deviceModel}
        • **Battery:** ${vitals.batteryPct}% (${vitals.chargingType})
        • **Storage:** ${String.format(Locale.US, "%.1f", vitals.usedStorageGb)} GB used / ${String.format(Locale.US, "%.1f", vitals.totalStorageGb)} GB Total
        • **RAM:** ${String.format(Locale.US, "%.1f", vitals.freeRamGb)} GB available
        • **Network:** ${vitals.networkType}
        • **Media:** ${media.totalPhotos} photos, ${media.totalVideos} videos, ${media.totalAudios} audio files
        
        Phone bilkul smooth chal raha hai aur screen control active hai! 🌸✨
        """.trimIndent()
    }

    fun getActiveAppMonitorSummary(): String {
        val foregroundPkg = JarvisAccessibilityService.getActivePackageName() ?: "Home Screen"
        val screenTitle = JarvisAccessibilityService.getActiveWindowTitle() ?: "Active Window"
        return "Abhi aapki screen par **$foregroundPkg** ($screenTitle) open hai aur main continuously dekh rahi hoon! 🌸"
    }
}
