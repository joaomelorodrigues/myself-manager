package com.myselfmanager.app.network

import android.Manifest
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import com.myselfmanager.app.platform.PlatformContext

actual object PhoneContacts {
    /** WhatsApp and WhatsApp Business keep a contacts account with these types. */
    private val WHATSAPP_ACCOUNTS = arrayOf("com.whatsapp", "com.whatsapp.w4b")

    actual val detectsWhatsApp: Boolean = true

    actual fun hasAccess(context: PlatformContext): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    actual fun read(context: PlatformContext): List<PhoneContact> {
        val resolver = context.contentResolver
        val whatsApp = HashSet<Long>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID),
            "${RawContacts.ACCOUNT_TYPE} IN (?, ?) AND ${RawContacts.DELETED} = 0",
            WHATSAPP_ACCOUNTS,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) whatsApp += cursor.getLong(0)
        }

        val names = LinkedHashMap<Long, String>()
        val phones = HashMap<Long, LinkedHashSet<String>>()
        val emails = HashMap<Long, LinkedHashSet<String>>()
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME_PRIMARY, Data.MIMETYPE, Data.DATA1),
            "${Data.MIMETYPE} IN (?, ?)",
            arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE),
            "${Data.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1)?.trim().orEmpty()
                val value = cursor.getString(3)?.trim().orEmpty()
                if (name.isEmpty() || value.isEmpty()) continue
                names.getOrPut(id) { name }
                when (cursor.getString(2)) {
                    Phone.CONTENT_ITEM_TYPE -> phones.getOrPut(id) { LinkedHashSet() } += value
                    Email.CONTENT_ITEM_TYPE -> emails.getOrPut(id) { LinkedHashSet() } += value
                }
            }
        }
        return names.map { (id, name) ->
            PhoneContact(
                id = id.toString(),
                name = name,
                phones = phones[id].orEmpty().toList(),
                emails = emails[id].orEmpty().toList(),
                hasWhatsApp = id in whatsApp,
            )
        }
    }
}

@Composable
actual fun rememberContactsAccessRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onResult(granted)
    }
    return remember(launcher) { { launcher.launch(Manifest.permission.READ_CONTACTS) } }
}
