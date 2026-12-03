package ai.jarvis.app.notification

import java.util.concurrent.ConcurrentHashMap

class NotificationSnapshotManager {

    companion object {
        val instance = NotificationSnapshotManager()
        private const val MAX_SNAPSHOT_AGE_MS = 300_000L // 5 minutes retention
    }

    private val snapshots = ConcurrentHashMap<String, NotificationSnapshot>()
    private var latestSnapshotId: String? = null

    fun saveSnapshot(snapshot: NotificationSnapshot) {
        cleanExpiredSnapshots()
        snapshots[snapshot.snapshotId] = snapshot
        latestSnapshotId = snapshot.snapshotId
    }

    fun getSnapshot(id: String): NotificationSnapshot? {
        return snapshots[id]
    }

    fun getLatestSnapshot(): NotificationSnapshot? {
        val id = latestSnapshotId ?: return null
        return snapshots[id]
    }

    private fun cleanExpiredSnapshots() {
        val now = System.currentTimeMillis()
        snapshots.entries.removeIf { (now - it.value.timestamp) > MAX_SNAPSHOT_AGE_MS }
    }
}
