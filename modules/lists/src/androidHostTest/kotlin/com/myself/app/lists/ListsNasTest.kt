package com.myself.app.lists

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.myself.app.modules.NasJsonCodec
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.UploadOneResult
import com.myself.app.platform.deleteRecursively
import com.myself.app.platform.filesPath
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Instant

/**
 * Lists' file on the NAS, end to end: the phone's goes up, an edit made on the NAS (as an
 * assistant would) comes down to the page where it is open, and the phone's next change goes up
 * one revision on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class ListsNasTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** The Lists folder on the NAS, in memory. */
    private val folder = object : NasUploadSession {
        val files = linkedMapOf<String, String>()
        override val deviceId: String? = null
        override suspend fun upload(file: NamedBytes): UploadOneResult {
            files[file.fileName] = file.bytes.decodeToString()
            return UploadOneResult(file.fileName, success = true)
        }
        override suspend fun listNames(): List<String> = files.keys.toList()
        override suspend fun download(name: String): String = files.getValue(name)
        override suspend fun close() {}
    }
    private val codec = NasJsonCodec(ListsFile.serializer())

    private fun sync(at: String) = runBlocking { ListsNas.syncWith(app, Instant.parse(at)) { block -> block(folder) } }

    private fun nas() = codec.decode(folder.files.getValue(LISTS_NAS_FILE))!!

    @Before
    fun setUp() {
        (app.filesPath / "lists").deleteRecursively()
        ListsStore(app.filesPath).write(
            ListsFile(lists = listOf(UserList("shopping", "Shopping")), items = listOf(Item("milk", "shopping", "Milk"))),
        )
    }

    @Test
    fun theFileGoesUpComesDownWhenEditedOnTheNasAndGoesUpAgain() {
        val model = ListsViewModel(app, today = { "2026-12-14" }, newId = { "eggs" })
        model.open("shopping")

        assertEquals("Revision 1 sent: 1 list, 1 item.", sync("2026-12-14T10:00:00Z")?.message)
        assertEquals(1, nas().revision)

        // On the NAS, as an assistant would: an item added, the revision and the date raised.
        val edited = nas().data.let { it.copy(items = it.items + Item("coffee", "shopping", "Coffee beans")) }
        folder.files[LISTS_NAS_FILE] = codec.encode(edited, 2, Instant.parse("2026-12-14T10:05:00Z"))
        assertEquals("Revision 2 taken from the NAS: 1 list, 2 items.", sync("2026-12-14T10:06:00Z")?.message)
        assertEquals(listOf("Milk", "Coffee beans"), ListsStore(app.filesPath).read().items.map { it.title })
        // The open list shows it, and stays open.
        waitUntil { model.ui.value.items.size == 2 }
        assertEquals(listOf(ListsPage.OpenList("shopping")), model.ui.value.stack)

        // Nothing new on either side: nothing to say.
        assertNull(sync("2026-12-14T10:07:00Z"))
        assertEquals(false, ListsNas.changedHere(app))

        // The phone's next change goes up one revision on.
        model.addText("Eggs")
        assertEquals(true, ListsNas.changedHere(app))
        assertEquals("Revision 3 sent: 1 list, 3 items.", sync("2026-12-14T10:08:00Z")?.message)
        assertEquals(listOf("Milk", "Coffee beans", "Eggs"), nas().data.items.map { it.title })
        assertEquals(Instant.parse("2026-12-14T10:08:00Z"), nas().updatedAt)
    }

    /** Lets the model's coroutines run on the main looper until [done], or fails after ~4 s. */
    private fun waitUntil(done: () -> Boolean) {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        fail("the model never caught up")
    }
}
