package ai.jarvis.app.permission

import android.content.Context
import android.content.SharedPreferences
import ai.jarvis.app.permission.checker.PermissionChecker
import ai.jarvis.app.permission.compatibility.DeviceCompatibilityManager
import ai.jarvis.app.permission.model.DeviceSystemInfo
import ai.jarvis.app.permission.model.JarvisFeature
import ai.jarvis.app.permission.model.JarvisPermission
import ai.jarvis.app.permission.model.PermissionCategory
import ai.jarvis.app.permission.model.PermissionReadiness
import ai.jarvis.app.permission.model.PermissionStatus
import ai.jarvis.app.permission.model.PermissionType
import ai.jarvis.app.permission.repository.PermissionRepository
import ai.jarvis.app.permission.special.SpecialAccessManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PermissionManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("jarvis_permission_prefs", Context.MODE_PRIVATE)

    private val _deviceInfo = MutableStateFlow(DeviceCompatibilityManager.getDeviceSystemInfo())
    val deviceInfo: StateFlow<DeviceSystemInfo> = _deviceInfo.asStateFlow()

    private val _permissions = MutableStateFlow<List<JarvisPermission>>(emptyList())
    val permissions: StateFlow<List<JarvisPermission>> = _permissions.asStateFlow()

    private val _features = MutableStateFlow<List<JarvisFeature>>(emptyList())
    val features: StateFlow<List<JarvisFeature>> = _features.asStateFlow()

    private val _readiness = MutableStateFlow(
        PermissionReadiness(
            scorePercent = 0,
            grantedCount = 0,
            missingCount = 0,
            specialAccessCount = 0,
            unsupportedCount = 0,
            totalEligible = 0
        )
    )
    val readiness: StateFlow<PermissionReadiness> = _readiness.asStateFlow()

    init {
        refresh(context)
    }

    fun refresh(ctx: Context) {
        val rawPermissions = PermissionRepository.getAllPermissions()
        val evaluatedPermissions = rawPermissions.map { perm ->
            val isSupported = PermissionChecker.isPermissionSupported(perm)
            if (!isSupported) {
                perm.copy(
                    status = PermissionStatus.UNSUPPORTED,
                    isSupportedOnDevice = false
                )
            } else {
                val status = PermissionChecker.checkPermissionStatus(ctx, perm)
                val wasRequestedBefore = prefs.getBoolean("requested_${perm.id}", false)
                val isPermDenied = status == PermissionStatus.DENIED && wasRequestedBefore

                perm.copy(
                    status = if (isPermDenied) PermissionStatus.PERMANENTLY_DENIED else status,
                    isPermanentlyDenied = isPermDenied,
                    isSupportedOnDevice = true
                )
            }
        }

        _permissions.value = evaluatedPermissions

        // Update features readiness
        val permMap = evaluatedPermissions.associateBy { it.id }
        val evaluatedFeatures = PermissionRepository.getPlannedFeatures().map { feature ->
            val missing = feature.requiredPermissionIds.filter { reqId ->
                val perm = permMap[reqId]
                perm == null || perm.status != PermissionStatus.GRANTED
            }
            feature.copy(
                isReady = missing.isEmpty(),
                missingPermissions = missing.mapNotNull { permMap[it]?.title }
            )
        }
        _features.value = evaluatedFeatures

        // Update overall readiness statistics
        val eligiblePerms = evaluatedPermissions.filter { it.isSupportedOnDevice }
        val totalEligible = eligiblePerms.size
        val grantedCount = eligiblePerms.count { it.status == PermissionStatus.GRANTED }
        val specialAccessCount = eligiblePerms.count { it.type == PermissionType.SPECIAL_ACCESS }
        val missingCount = totalEligible - grantedCount
        val unsupportedCount = evaluatedPermissions.count { !it.isSupportedOnDevice }

        val score = if (totalEligible > 0) (grantedCount * 100) / totalEligible else 100

        _readiness.value = PermissionReadiness(
            scorePercent = score,
            grantedCount = grantedCount,
            missingCount = missingCount,
            specialAccessCount = specialAccessCount,
            unsupportedCount = unsupportedCount,
            totalEligible = totalEligible
        )

        _deviceInfo.value = DeviceCompatibilityManager.getDeviceSystemInfo()
    }

    fun markPermissionRequested(permissionId: String) {
        prefs.edit().putBoolean("requested_$permissionId", true).apply()
    }

    fun launchSpecialPermission(ctx: Context, permission: JarvisPermission): Boolean {
        return when (permission.id) {
            "PERM_OVERLAY" -> SpecialAccessManager.openOverlaySettings(ctx)
            "PERM_NOTIFICATION_LISTENER" -> SpecialAccessManager.openNotificationListenerSettings(ctx)
            "PERM_ACCESSIBILITY" -> SpecialAccessManager.openAccessibilitySettings(ctx)
            "PERM_EXACT_ALARM" -> SpecialAccessManager.openExactAlarmSettings(ctx)
            "PERM_BATTERY_OPTIMIZATION" -> SpecialAccessManager.openBatteryOptimizationSettings(ctx)
            else -> SpecialAccessManager.openAppSettings(ctx)
        }
    }

    fun launchOppoAutostart(ctx: Context): Boolean {
        return DeviceCompatibilityManager.openOppoAutostartSettings(ctx)
    }

    fun launchAppSettings(ctx: Context): Boolean {
        return SpecialAccessManager.openAppSettings(ctx)
    }

    fun getPermissionsByCategory(category: PermissionCategory): List<JarvisPermission> {
        return _permissions.value.filter { it.category == category }
    }
}
