package com.myself.app.migration

/*
 * The app's base folder on the NAS was called MyHealth until December 2026, and is called Myself
 * now. The folder was renamed on the NAS by hand; a base folder saved on the phone, or in a backup,
 * from before still names the old one, and is read through here. Once no phone or backup has it
 * any more, this file and its callers can go.
 */

private const val OLD_BASE = "MyHealth"
private const val NEW_BASE = "Myself"

/**
 * [baseFolder] with its last part renamed, when that part is the old name: `/MyHealth` becomes
 * `/Myself`, `/share/MyHealth/` becomes `/share/Myself`. Null when it names another folder.
 */
fun renamedBaseFolder(baseFolder: String): String? {
    val path = baseFolder.trim().trimEnd('/')
    if (path.substringAfterLast('/') != OLD_BASE) return null
    return path.substringBeforeLast('/', missingDelimiterValue = "") + "/" + NEW_BASE
}
