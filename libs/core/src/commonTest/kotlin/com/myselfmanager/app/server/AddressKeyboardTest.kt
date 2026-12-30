package com.myselfmanager.app.server

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AddressKeyboardTest {
    @Test
    fun theAddressNeverCapitalisesOrAutocorrects() {
        // "Https://…" from a capitalised first letter is not an address.
        assertEquals(KeyboardCapitalization.None, AddressKeyboard.capitalization)
        assertFalse(AddressKeyboard.autoCorrectEnabled ?: true)
        assertEquals(KeyboardType.Uri, AddressKeyboard.keyboardType)
        assertEquals(ImeAction.Next, AddressKeyboard.imeAction)
    }
}
