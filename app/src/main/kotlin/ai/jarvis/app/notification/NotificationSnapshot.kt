package ai.jarvis.app.notification

data class NotificationItem(
    val id: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val subText: String = "",
    val timestamp: Long,
    val isGroupSummary: Boolean = false,
    val isOngoing: Boolean = false,
    val category: String = ""
)

data class NotificationSnapshot(
    val snapshotId: String,
    val timestamp: Long,
    val totalCount: Int,
    val appCounts: Map<String, Int>, // "WhatsApp" to 4, "Instagram" to 2
    val notifications: List<NotificationItem>,
    val countingMethod: String = "ACTIVE_STATUS_BAR_DEDUPLICATED"
)

data class NotificationQueryResult(
    val snapshotId: String,
    val count: Int,
    val appBreakdown: Map<String, Int>,
    val items: List<NotificationItem>,
    val formattedSummary: String
)
