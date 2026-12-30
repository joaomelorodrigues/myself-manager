package com.myselfmanager.app.testing

import com.myselfmanager.app.platform.fileSystem
import com.myselfmanager.app.platform.systemFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * Points the app's [fileSystem] at a fresh in-memory file system and returns an empty
 * root directory, like JUnit's `TemporaryFolder`. Call [restoreFileSystem] in `@AfterTest`.
 */
fun useFakeFileSystem(): Path {
    val fake = FakeFileSystem()
    fileSystem = fake
    val root = "/data/files".toPath()
    fake.createDirectories(root)
    return root
}

fun restoreFileSystem() {
    fileSystem = systemFileSystem
}
