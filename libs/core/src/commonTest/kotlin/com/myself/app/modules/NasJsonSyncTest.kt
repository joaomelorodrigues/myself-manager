package com.myself.app.modules

import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.UploadOneResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * One module file kept the same on the phone and on the NAS: what goes up, what comes down, and
 * what is kept aside when both changed or the NAS copy can't be read.
 */
class NasJsonSyncTest {
    @Serializable
    data class Shopping(val items: List<String> = emptyList())

    /** A NAS folder in memory. */
    private class Folder(val files: MutableMap<String, String> = linkedMapOf()) : NasUploadSession {
        override val deviceId: String? = null
        override suspend fun upload(file: NamedBytes): UploadOneResult {
            files[file.fileName] = file.bytes.decodeToString()
            return UploadOneResult(file.fileName, success = true)
        }
        override suspend fun listNames(): List<String> = files.keys.toList()
        override suspend fun download(name: String): String = files.getValue(name)
        override suspend fun close() {}
    }

    private val codec = NasJsonCodec(Shopping.serializer())
    private val name = "shopping.json"
    private val now = Instant.parse("2026-12-14T11:42:00Z")
    private val folder = Folder()

    private suspend fun sync(local: Shopping, agreed: JsonAgreement?, changedAt: Instant? = now - 5.minutes) =
        syncJsonFile(folder, name, codec, local, changedAt, agreed, now, { it.items.isEmpty() }, { "${it.items.size} items" })

    private fun nas() = codec.decode(folder.files.getValue(name))!!

    private fun agreedOn(data: Shopping, revision: Int) = JsonAgreement(revision, codec.hash(data))

    @Test
    fun theFirstSyncSendsThePhonesCopyAsRevisionOneWithItsDate() = runTest {
        val phone = Shopping(listOf("Milk", "Bread"))
        val result = sync(phone, agreed = null)
        assertEquals(agreedOn(phone, 1), result.agreement)
        assertNull(result.take)
        assertEquals("Revision 1 sent: 2 items.", result.message)
        // On the NAS: revision and date first, then its own fields, laid out to be edited by hand.
        val text = folder.files.getValue(name)
        assertTrue(text.startsWith("{\n  \"revision\": 1,\n  \"updatedAt\": \"2026-12-14T11:42:00Z\",\n  \"items\": ["), text)
        assertEquals(NasJsonCopy(phone, 1, now), nas())
    }

    @Test
    fun nothingChangedOnEitherSideDoesNothing() = runTest {
        val phone = Shopping(listOf("Milk"))
        folder.files[name] = codec.encode(phone, 4, now - 60.minutes)
        val result = sync(phone, agreedOn(phone, 4))
        assertEquals(agreedOn(phone, 4), result.agreement)
        assertNull(result.message)
        assertEquals(4, nas().revision)
    }

    @Test
    fun aChangeOnThePhoneGoesUpOneRevisionOn() = runTest {
        val before = Shopping(listOf("Milk"))
        folder.files[name] = codec.encode(before, 4, now - 60.minutes)
        val phone = Shopping(listOf("Milk", "Eggs"))
        val result = sync(phone, agreedOn(before, 4))
        assertEquals(agreedOn(phone, 5), result.agreement)
        assertEquals(NasJsonCopy(phone, 5, now), nas())
    }

    @Test
    fun aChangeOnTheNasComesDownEvenWithoutItsRevisionRaised() = runTest {
        val before = Shopping(listOf("Milk"))
        // Edited on the NAS: an item added, the revision and date raised.
        val edited = Shopping(listOf("Milk", "Coffee beans"))
        folder.files[name] = codec.encode(edited, 5, now - 1.minutes)
        val result = sync(before, agreedOn(before, 4))
        assertEquals(edited, result.take)
        assertEquals(agreedOn(edited, 5), result.agreement)
        assertEquals("Revision 5 taken from the NAS: 2 items.", result.message)
        // Edited by hand without touching revision or date: still taken.
        val again = Shopping(listOf("Milk", "Coffee beans", "Rice"))
        folder.files[name] = folder.files.getValue(name).replace("\"Coffee beans\"", "\"Coffee beans\", \"Rice\"")
        val second = sync(edited, agreedOn(edited, 5))
        assertEquals(again, second.take)
        assertEquals(agreedOn(again, 5), second.agreement)
    }

    @Test
    fun changedOnBothSidesTheNewerWinsAndTheOtherIsKeptBesideIt() = runTest {
        val before = Shopping(listOf("Milk"))
        val phone = Shopping(listOf("Milk", "Eggs"))
        val nasEdit = Shopping(listOf("Milk", "Rice"))

        // The NAS's is newer: the phone takes it, and its own goes beside it.
        folder.files[name] = codec.encode(nasEdit, 5, now - 1.minutes)
        val nasWins = sync(phone, agreedOn(before, 4), changedAt = now - 10.minutes)
        assertEquals(nasEdit, nasWins.take)
        assertEquals(agreedOn(nasEdit, 5), nasWins.agreement)
        val phoneAside = "shopping.conflict-20261214-114200.json"
        assertEquals(phone, codec.decode(folder.files.getValue(phoneAside))!!.data)
        assertEquals(nasEdit, nas().data)
        assertTrue(nasWins.message!!.contains(phoneAside))

        // The phone's is newer: it goes up, and the NAS's goes beside it.
        folder.files.clear()
        folder.files[name] = codec.encode(nasEdit, 5, now - 10.minutes)
        val phoneWins = sync(phone, agreedOn(before, 4), changedAt = now - 1.minutes)
        assertNull(phoneWins.take)
        assertEquals(agreedOn(phone, 6), phoneWins.agreement)
        assertEquals(NasJsonCopy(phone, 6, now), nas())
        assertEquals(nasEdit, codec.decode(folder.files.getValue("shopping.conflict-20261214-114200.json"))!!.data)
    }

    @Test
    fun aNasCopyThatCantBeReadIsKeptAsideAndThePhonesGoesUp() = runTest {
        val phone = Shopping(listOf("Milk"))
        // A field the module doesn't know (a typo) is not dropped quietly: the copy is unreadable.
        for (broken in listOf("{ \"items\": [\"Milk\", ", """{"revision": 5, "itemz": ["Milk", "Rice"]}""")) {
            folder.files.clear()
            folder.files[name] = broken
            val result = sync(phone, agreedOn(phone, 4))
            assertNull(result.take)
            assertEquals(agreedOn(phone, 5), result.agreement)
            assertEquals(broken, folder.files.getValue("shopping.invalid-20261214-114200.json"))
            assertEquals(phone, nas().data)
        }
    }

    @Test
    fun anEmptiedNasCopyNeverEmptiesThePhone() = runTest {
        val phone = Shopping(listOf("Milk"))
        folder.files[name] = codec.encode(Shopping(), 5, now)
        val result = sync(phone, agreedOn(phone, 4))
        assertNull(result.take)
        assertEquals(phone, nas().data)
        assertEquals(6, nas().revision)
    }

    @Test
    fun aCopySentBeforeRevisionsIsReplacedByThePhones() = runTest {
        // What the app sent when the NAS only kept a copy: no revision, no date.
        val old = Shopping(listOf("Milk"))
        folder.files[name] = Json.encodeToString(Shopping.serializer(), old)
        val phone = Shopping(listOf("Milk", "Eggs"))
        val result = sync(phone, agreed = null)
        assertNull(result.take)
        assertEquals(NasJsonCopy(phone, 1, now), nas())
        // The same content: it only gains its revision.
        folder.files[name] = Json.encodeToString(Shopping.serializer(), phone)
        val same = sync(phone, agreed = null)
        assertNull(same.message)
        assertEquals(1, Json.parseToJsonElement(folder.files.getValue(name)).jsonObject["revision"]!!.jsonPrimitive.int)
    }

    @Test
    fun aNewPhoneTakesWhatTheNasHas() = runTest {
        val nasCopy = Shopping(listOf("Milk", "Rice"))
        folder.files[name] = codec.encode(nasCopy, 9, now - 60.minutes)
        val result = sync(Shopping(), agreed = null, changedAt = null)
        assertEquals(nasCopy, result.take)
        assertEquals(agreedOn(nasCopy, 9), result.agreement)
    }

    @Test
    fun nothingAnywhereSendsNothing() = runTest {
        val result = sync(Shopping(), agreed = null, changedAt = null)
        assertNull(result.message)
        assertTrue(folder.files.isEmpty())
    }
}
