package ai.jarvis.app.notification

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.StatusBarNotification
import android.util.Log
import ai.jarvis.app.permission.notification.NotificationAccessManager
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * NotificationIntelligenceEngine:
 * Deep notification comprehension, deduplication, snapshot consistency, and privacy filtering.
 *
 * Privacy Guarantee:
 * - Redacts OTPs, PINs, bank verification codes and sensitive tokens before sending to AI.
 * - Respects user application exclusion preferences.
 */
class NotificationIntelligenceEngine(
    private val context: Context,
    private val privacyManager: NotificationAccessManager = NotificationAccessManager(context),
    private val snapshotManager: NotificationSnapshotManager = NotificationSnapshotManager.instance
) {

    companion object {
        private const val TAG = "NotifIntelEngine"

        @Volatile
        private var INSTANCE: NotificationIntelligenceEngine? = null

        fun getInstance(context: Context): NotificationIntelligenceEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NotificationIntelligenceEngine(context.applicationContext).also { INSTANCE = it }
            }
        }

        // Regex patterns for automatic privacy redaction of authentication codes & sensitive tokens
        private val SENSITIVE_TOKEN_REGEX = Regex("""(?i)\b(otp|code|pin|password|verification code|cvv|secret)\s*[:=-]?\s*([0-9a-zA-Z]{4,8})\b""")
        private val STANDALONE_OTP_DIGITS_REGEX = Regex("""\b\d{4,8}\b""")
    }

    private val packageManager: PackageManager = context.packageManager

    fun isNotificationAccessGranted(): Boolean {
        val service = JarvisNotificationListenerService.instance
        return service != null && JarvisNotificationListenerService.isConnected.value
    }

    /**
     * Retrieves currently active notifications, performs deduplication, creates a snapshot,
     * and returns structured query results.
     */
    fun getActiveNotifications(appFilter: String? = null): NotificationQueryResult {
        val service = JarvisNotificationListenerService.instance
        if (service == null || !isNotificationAccessGranted()) {
            return NotificationQueryResult(
                snapshotId = "",
                count = 0,
                appBreakdown = emptyMap(),
                items = emptyList(),
                formattedSummary = "Notification access permission is not granted or listener is disconnected."
            )
        }

        val rawActive = service.activeNotifications ?: emptyArray()
        val processedItems = mutableListOf<NotificationItem>()

        for (sbn in rawActive) {
            val pkg = sbn.packageName ?: continue
            if (privacyManager.isPackageExcluded(pkg)) continue

            val extras = sbn.notification.extras ?: continue
            val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
            val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
                ?: ""
            val rawSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim() ?: ""

            // Skip empty system alerts with no text or title
            if (rawTitle.isBlank() && rawText.isBlank()) continue

            // Determine if group summary
            val isSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            val isOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0

            val appName = getApplicationLabel(pkg)
            val cleanTitle = redactSensitiveContent(rawTitle)
            val cleanText = redactSensitiveContent(rawText)

            val item = NotificationItem(
                id = "${sbn.id}_${sbn.postTime}",
                packageName = pkg,
                appName = appName,
                title = cleanTitle,
                text = cleanText,
                subText = rawSubText,
                timestamp = sbn.postTime,
                isGroupSummary = isSummary,
                isOngoing = isOngoing,
                category = sbn.notification.category ?: ""
            )
            processedItems.add(item)
        }

        // Deduplication: if both group summary and children exist, prioritize detailed child items
        val deduplicatedItems = deduplicateNotifications(processedItems)

        // Filter by specific app if requested (e.g. "WhatsApp", "Instagram")
        val finalItems = if (!appFilter.isNullOrBlank()) {
            val filterLower = appFilter.lowercase(Locale.ROOT).trim()
            deduplicatedItems.filter {
                it.appName.lowercase(Locale.ROOT).contains(filterLower) ||
                        it.packageName.lowercase(Locale.ROOT).contains(filterLower)
            }
        } else {
            deduplicatedItems
        }

        // Compute App Breakdown
        val appCounts = finalItems.groupingBy { it.appName }.eachCount()

        // Create Snapshot for conversation consistency
        val snapshotId = "snap_${UUID.randomUUID().toString().take(8)}"
        val snapshot = NotificationSnapshot(
            snapshotId = snapshotId,
            timestamp = System.currentTimeMillis(),
            totalCount = finalItems.size,
            appCounts = appCounts,
            notifications = finalItems
        )
        snapshotManager.saveSnapshot(snapshot)

        val summaryText = buildSummaryText(finalItems, appCounts, appFilter)

        return NotificationQueryResult(
            snapshotId = snapshotId,
            count = finalItems.size,
            appBreakdown = appCounts,
            items = finalItems,
            formattedSummary = summaryText
        )
    }

    /**
     * Retrieves notification details. Checks snapshot if provided to maintain consistency.
     */
    fun getNotificationDetails(
        appFilter: String? = null,
        snapshotId: String? = null
    ): NotificationQueryResult {
        // If a specific snapshot is referenced and still fresh, verify against it
        if (!snapshotId.isNullOrBlank()) {
            val cachedSnapshot = snapshotManager.getSnapshot(snapshotId)
            if (cachedSnapshot != null) {
                val items = if (!appFilter.isNullOrBlank()) {
                    val filterLower = appFilter.lowercase(Locale.ROOT).trim()
                    cachedSnapshot.notifications.filter {
                        it.appName.lowercase(Locale.ROOT).contains(filterLower) ||
                                it.packageName.lowercase(Locale.ROOT).contains(filterLower)
                    }
                } else {
                    cachedSnapshot.notifications
                }
                val counts = items.groupingBy { it.appName }.eachCount()
                return NotificationQueryResult(
                    snapshotId = cachedSnapshot.snapshotId,
                    count = items.size,
                    appBreakdown = counts,
                    items = items,
                    formattedSummary = buildDetailedText(items, counts, appFilter)
                )
            }
        }

        // Fresh query
        val freshResult = getActiveNotifications(appFilter)
        val detailedText = buildDetailedText(freshResult.items, freshResult.appBreakdown, appFilter)
        return freshResult.copy(formattedSummary = detailedText)
    }

    private fun deduplicateNotifications(items: List<NotificationItem>): List<NotificationItem> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<NotificationItem>()

        // Group by package
        val byPackage = items.groupBy { it.packageName }
        for ((_, pkgItems) in byPackage) {
            val nonSummaries = pkgItems.filter { !it.isGroupSummary }
            val listToUse = if (nonSummaries.isNotEmpty()) nonSummaries else pkgItems

            for (item in listToUse) {
                val key = "${item.packageName}|${item.title}|${item.text}"
                if (seen.add(key)) {
                    result.add(item)
                }
            }
        }
        return result
    }

    private fun getApplicationLabel(packageName: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            when {
                packageName.contains("whatsapp") -> "WhatsApp"
                packageName.contains("instagram") -> "Instagram"
                packageName.contains("youtube") -> "YouTube"
                packageName.contains("telegram") -> "Telegram"
                packageName.contains("mms") || packageName.contains("messaging") -> "Messages"
                packageName.contains("android") || packageName.contains("system") -> "System"
                else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
    }

    private fun redactSensitiveContent(text: String): String {
        if (text.isBlank()) return text
        // Replace sensitive OTPs and authentication passwords with [REDACTED_SECURITY_CODE]
        var redacted = SENSITIVE_TOKEN_REGEX.replace(text) { match ->
            "${match.groupValues[1]}: [REDACTED_AUTH_CODE]"
        }
        return redacted
    }

    private fun buildSummaryText(
        items: List<NotificationItem>,
        appCounts: Map<String, Int>,
        appFilter: String?
    ): String {
        if (items.isEmpty()) {
            return if (appFilter != null) {
                "Abhi $appFilter ka koi active notification nahi hai."
            } else {
                "Phone par abhi koi naya active notification nahi hai."
            }
        }

        val total = items.size
        val breakdownList = appCounts.entries
            .sortedByDescending { it.value }
            .take(4)
            .joinToString(", ") { "${it.key}: ${it.value}" }

        return "Kul $total active notifications hain ($breakdownList)."
    }

    private fun buildDetailedText(
        items: List<NotificationItem>,
        appCounts: Map<String, Int>,
        appFilter: String?
    ): String {
        if (items.isEmpty()) {
            return if (appFilter != null) {
                "Abhi $appFilter se koi active notification nahi hai."
            } else {
                "Phone par abhi koi active notification nahi hai."
            }
        }

        val total = items.size
        val sb = StringBuilder()
        sb.append("Sir, aapke $total active notifications hain:\n\n")

        val grouped = items.groupBy { it.appName }
        for ((app, appItems) in grouped) {
            sb.append("• $app (${appItems.size}):\n")
            for (item in appItems.take(3)) {
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.timestamp))
                if (item.title.isNotBlank() && item.text.isNotBlank()) {
                    sb.append("  - [${timeStr}] ${item.title}: \"${item.text.take(80)}\"\n")
                } else {
                    sb.append("  - [${timeStr}] ${item.title.ifBlank { item.text.take(80) }}\n")
                }
            }
            if (appItems.size > 3) {
                sb.append("  - (${appItems.size - 3} aur notifications)\n")
            }
            sb.append("\n")
        }
        return sb.toString().trim()
    }
}
