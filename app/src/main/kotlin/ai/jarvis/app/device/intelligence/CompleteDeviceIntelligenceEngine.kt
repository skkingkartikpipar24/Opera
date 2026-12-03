package ai.jarvis.app.device.intelligence

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * CompleteDeviceIntelligenceEngine: Continuously updated, permission-aware knowledge model
 * of the physical device, hardware features, OS and OEM attributes.
 * Fulfills Section 1 of Step 13.11.
 */
class CompleteDeviceIntelligenceEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "CompleteDeviceIntel"

        @Volatile
        private var instance: CompleteDeviceIntelligenceEngine? = null

        fun getInstance(context: Context): CompleteDeviceIntelligenceEngine {
            return instance ?: synchronized(this) {
                instance ?: CompleteDeviceIntelligenceEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    val appRegistry: DynamicApplicationRegistry = DynamicApplicationRegistry.getInstance(context)
    val permissionEngine: DevicePermissionAwarenessEngine = DevicePermissionAwarenessEngine.getInstance(context)

    private val _deviceProfile = MutableStateFlow<DeviceProfile?>(null)
    val deviceProfile: StateFlow<DeviceProfile?> = _deviceProfile.asStateFlow()

    private val packageUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            Log.i(TAG, "Package or system event received: $action. Refreshing device intelligence.")
            appRegistry.refreshRegistry()
            permissionEngine.auditPermissions()
            refreshProfile()
        }
    }

    init {
        registerSystemReceivers()
        refreshProfile()
    }

    private fun registerSystemReceivers() {
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            context.registerReceiver(packageUpdateReceiver, filter)
        } catch (e: Exception) {
            Log.w(TAG, "Could not register package change broadcast receiver", e)
        }
    }

    /**
     * Refreshes the hardware and software profile of the device.
     */
    fun refreshProfile(): DeviceProfile {
        val manufacturer = Build.MANUFACTURER.uppercase()
        val model = Build.MODEL
        val device = Build.DEVICE
        val product = Build.PRODUCT
        val androidVersion = Build.VERSION.RELEASE
        val apiLevel = Build.VERSION.SDK_INT
        val buildId = Build.ID

        val colorOsVersion = detectColorOsVersion()
        val isColorOs = (manufacturer.contains("OPPO") || manufacturer.contains("ONEPLUS") || manufacturer.contains("REALME") || colorOsVersion != null)

        // Memory info
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager?.getMemoryInfo(memInfo)
        val totalMem = memInfo.totalMem
        val availMem = memInfo.availMem

        // Storage info
        val (totalStorage, availStorage) = try {
            val stat = StatFs(Environment.getDataDirectory().path)
            Pair(stat.totalBytes, stat.availableBytes)
        } catch (_: Exception) {
            Pair(0L, 0L)
        }

        // Display info
        val displayMetrics = context.resources.displayMetrics
        val widthPixels = displayMetrics.widthPixels
        val heightPixels = displayMetrics.heightPixels
        val densityDpi = displayMetrics.densityDpi

        // Hardware features
        val pm = context.packageManager
        val features = mutableListOf<String>()
        if (pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) features.add("Camera")
        if (pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) features.add("Flashlight")
        if (pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) features.add("Bluetooth LE")
        if (pm.hasSystemFeature(PackageManager.FEATURE_NFC)) features.add("NFC")
        if (pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) features.add("Fingerprint")
        if (pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) features.add("Microphone")
        if (pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) features.add("Telephony")
        if (pm.hasSystemFeature(PackageManager.FEATURE_WIFI)) features.add("WiFi")

        val profile = DeviceProfile(
            manufacturer = manufacturer,
            model = model,
            deviceName = device,
            product = product,
            androidVersion = androidVersion,
            apiLevel = apiLevel,
            colorOsVersion = colorOsVersion,
            buildId = buildId,
            isColorOs = isColorOs,
            totalMemoryBytes = totalMem,
            availableMemoryBytes = availMem,
            internalStorageTotalBytes = totalStorage,
            internalStorageAvailableBytes = availStorage,
            displayWidthPixels = widthPixels,
            displayHeightPixels = heightPixels,
            displayDensityDpi = densityDpi,
            supportedHardwareFeatures = features
        )

        _deviceProfile.value = profile
        return profile
    }

    private fun detectColorOsVersion(): String? {
        val keys = listOf(
            "ro.build.version.opporom",
            "ro.build.version.oplusrom",
            "ro.build.version.coloros",
            "ro.rom.version"
        )
        for (k in keys) {
            val v = getSystemProperty(k)
            if (!v.isNullOrBlank()) return v
        }
        return if (Build.MANUFACTURER.equals("OPPO", ignoreCase = true)) "ColorOS 14 (Android 14)" else null
    }

    private fun getSystemProperty(key: String): String? {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val getMethod = clazz.getMethod("get", String::class.java)
            val result = getMethod.invoke(null, key) as? String
            if (result.isNullOrBlank()) null else result
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Inspects connected audio output and input devices.
     */
    fun getAudioCapabilities(): Map<String, List<String>> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyMap()
        val inputs = mutableListOf<String>()
        val outputs = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_ALL)
            for (d in devices) {
                val name = "${d.productName} (${d.type})"
                if (d.isSource) inputs.add(name)
                if (d.isSink) outputs.add(name)
            }
        }
        return mapOf("Inputs" to inputs, "Outputs" to outputs)
    }
}
