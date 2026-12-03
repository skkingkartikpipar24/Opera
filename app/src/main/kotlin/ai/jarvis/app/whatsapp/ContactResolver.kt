package ai.jarvis.app.whatsapp

import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import android.util.Log

class ContactResolver(private val context: Context) {

    data class ResolvedContact(
        val displayName: String,
        val phoneNumber: String?,
        val confidence: Float
    )

    fun resolveContact(query: String): ResolvedContact? {
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isBlank()) return null

        try {
            val cursor: Cursor? = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$cleanQuery%"),
                null
            )

            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val name = if (nameIdx != -1) it.getString(nameIdx) else query
                    val num = if (numIdx != -1) it.getString(numIdx) else null
                    return ResolvedContact(name, num, 0.95f)
                }
            }
        } catch (e: Exception) {
            Log.w("ContactResolver", "Contacts provider query failed: ${e.message}")
        }

        // Fallback: return query as contact name
        return ResolvedContact(query, null, 0.70f)
    }
}
