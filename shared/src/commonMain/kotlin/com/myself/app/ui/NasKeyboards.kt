package com.myself.app.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/**
 * Keyboards for the NAS fields, in onboarding and in Definições. Address, user,
 * password and folder get no capital letters and no autocorrect: a phone that turns
 * "https://" into "Https://" or "nas" into "NAS" breaks the login. Only the device
 * name, which DSM shows to people, keeps capitals on words.
 */
internal object NasKeyboards {
    fun address(ime: ImeAction = ImeAction.Next) = plain(KeyboardType.Uri, ime)

    fun user(ime: ImeAction = ImeAction.Next) = plain(KeyboardType.Ascii, ime)

    fun password(ime: ImeAction = ImeAction.Next) = plain(KeyboardType.Password, ime)

    fun folder(ime: ImeAction = ImeAction.Next) = plain(KeyboardType.Uri, ime)

    fun device(ime: ImeAction = ImeAction.Done) = KeyboardOptions(
        capitalization = KeyboardCapitalization.Words,
        keyboardType = KeyboardType.Text,
        imeAction = ime,
    )

    /** The DSM one-time code: digits only, nothing to correct. */
    fun code(ime: ImeAction = ImeAction.Done) = plain(KeyboardType.Number, ime)

    private fun plain(type: KeyboardType, ime: ImeAction) = KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = type,
        imeAction = ime,
    )
}
