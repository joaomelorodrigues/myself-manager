package com.myself.app.ui

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NasKeyboardsTest {
    @Test
    fun loginFieldsNeverCapitaliseOrAutocorrect() {
        // "Https://…" from a capitalised first letter was refused by the NAS check.
        val fields = mapOf(
            "address" to NasKeyboards.address(),
            "user" to NasKeyboards.user(),
            "password" to NasKeyboards.password(),
            "folder" to NasKeyboards.folder(),
            "code" to NasKeyboards.code(),
        )
        for ((name, options) in fields) {
            assertEquals(KeyboardCapitalization.None, options.capitalization, name)
            assertFalse(options.autoCorrectEnabled ?: true, name)
        }
        assertEquals(KeyboardType.Uri, NasKeyboards.address().keyboardType)
        assertEquals(KeyboardType.Ascii, NasKeyboards.user().keyboardType)
        assertEquals(KeyboardType.Password, NasKeyboards.password().keyboardType)
        assertEquals(KeyboardType.Uri, NasKeyboards.folder().keyboardType)
        assertEquals(KeyboardType.Number, NasKeyboards.code().keyboardType)
        assertEquals(ImeAction.Next, NasKeyboards.address().imeAction)
    }

    @Test
    fun deviceNameKeepsCapitalWords() {
        assertEquals(KeyboardCapitalization.Words, NasKeyboards.device().capitalization)
        assertEquals(ImeAction.Done, NasKeyboards.device().imeAction)
    }
}
