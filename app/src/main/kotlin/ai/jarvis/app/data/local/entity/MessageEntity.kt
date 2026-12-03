package ai.jarvis.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey
    val id: String,
    val conversationId: String,
    val isUser: Boolean,
    val content: String,
    val timestamp: Long,
    val tokensGenerated: Int? = null,
    val tokensPerSecond: Float? = null
)
