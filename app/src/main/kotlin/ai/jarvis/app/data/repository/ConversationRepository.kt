package ai.jarvis.app.data.repository

import ai.jarvis.app.data.local.dao.ConversationDao
import ai.jarvis.app.data.local.dao.MessageDao
import ai.jarvis.app.data.local.entity.ConversationEntity
import ai.jarvis.app.data.local.entity.MessageEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ConversationRepository(
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao
) {

    fun getConversations(): Flow<List<ConversationEntity>> =
        conversationDao.getAllConversations()

    fun getMessages(conversationId: String): Flow<List<MessageEntity>> =
        messageDao.getMessagesForConversation(conversationId)

    suspend fun getMessagesSync(conversationId: String): List<MessageEntity> =
        messageDao.getMessagesSync(conversationId)

    suspend fun getAllMessages(): List<MessageEntity> =
        messageDao.getAllMessages()

    suspend fun ensureConversationExists(
        conversationId: String,
        title: String = "Neural Link Session",
        modelId: String? = null
    ): ConversationEntity {
        val existing = conversationDao.getConversationById(conversationId)
        if (existing != null) return existing

        val now = System.currentTimeMillis()
        val newConv = ConversationEntity(
            id = conversationId,
            title = title,
            createdAt = now,
            updatedAt = now,
            modelId = modelId
        )
        conversationDao.insertConversation(newConv)
        return newConv
    }

    suspend fun createNewConversation(
        title: String = "Directive Session",
        modelId: String? = null
    ): ConversationEntity {
        val now = System.currentTimeMillis()
        val conversation = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
            modelId = modelId
        )
        conversationDao.insertConversation(conversation)
        return conversation
    }

    suspend fun addMessage(
        conversationId: String,
        isUser: Boolean,
        content: String,
        tokensGenerated: Int? = null,
        tokensPerSecond: Float? = null
    ): MessageEntity {
        val now = System.currentTimeMillis()
        // Ensure conversation exists in DB before adding message
        ensureConversationExists(conversationId)

        val message = MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            isUser = isUser,
            content = content,
            timestamp = now,
            tokensGenerated = tokensGenerated,
            tokensPerSecond = tokensPerSecond
        )
        messageDao.insertMessage(message)
        // Update conversation timestamp
        conversationDao.getConversationById(conversationId)?.let { conv ->
            conversationDao.updateConversation(conv.copy(updatedAt = now))
        }
        return message
    }

    suspend fun renameConversation(conversationId: String, newTitle: String) {
        conversationDao.updateTitle(conversationId, newTitle, System.currentTimeMillis())
    }

    suspend fun deleteConversation(conversationId: String) {
        conversationDao.deleteConversation(conversationId)
    }

    suspend fun clearConversation(conversationId: String) {
        messageDao.deleteMessagesForConversation(conversationId)
    }

    suspend fun clearAll() {
        conversationDao.clearAll()
    }
}
