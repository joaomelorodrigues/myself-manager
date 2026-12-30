package com.myselfmanager.server

import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import java.nio.file.Files
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [S3MediaStore] against the same MinIO the stack runs (Pigsty's fork, `platform/docker-compose.yml`). */
class S3MediaStoreTest {
    private val minio = GenericContainer(IMAGE)
        .withCommand("server", "/data")
        .withEnv("MINIO_ROOT_USER", "myself-manager")
        .withEnv("MINIO_ROOT_PASSWORD", "aGoodLongPassword123")
        .withExposedPorts(9000)
        .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000).withStartupTimeout(Duration.ofMinutes(2)))
        .also { it.start() }

    private fun store(bucket: String = "myself-manager-media") =
        S3MediaStore("http://${minio.host}:${minio.getMappedPort(9000)}", "us-east-1", "myself-manager", "aGoodLongPassword123", bucket)
            .also { it.ensureBucket() }

    @AfterTest
    fun stop() = minio.stop()

    @Test
    fun filesAreKeptReadAndDeletedWithTheirSpace() {
        val store = store()
        // A second start finds the bucket there.
        store()
        val home = (1..3).map { MediaKey("meals", "home", Store.sha256(byteArrayOf(it.toByte()))) }
        val other = MediaKey("lists", "groceries", Store.sha256(byteArrayOf(9)))
        home.forEachIndexed { index, key -> store.put(key, byteArrayOf((index + 1).toByte())) }
        store.put(other, byteArrayOf(9))
        // The same content again changes nothing.
        store.put(home[0], byteArrayOf(1))

        val read = store.open(home[1])!!
        assertEquals(1, read.size)
        assertContentEquals(byteArrayOf(2), read.open().use { it.readBytes() })
        assertNull(store.open(MediaKey("meals", "home", Store.sha256(byteArrayOf(7)))))
        assertEquals((home + other).toSet(), store.keys().toSet())

        store.deleteSpace("meals", "home")
        assertEquals(listOf(other), store.keys())
        assertNull(store.open(home[0]))
    }

    @Test
    fun theCopyBesideTheDumpsWorksWithTheBucket() {
        val store = store()
        val key = MediaKey("meals", "home", Store.sha256(byteArrayOf(1)))
        store.put(key, byteArrayOf(1))
        val dir = Files.createTempDirectory("backups").resolve("media")
        assertEquals(1, MediaBackup(store, dir, Duration.ofDays(14)).copy().copied)
        assertTrue(Files.isRegularFile(dir.resolve(key.path)))

        // A new, empty bucket (MinIO's data lost), and the database still knows the file.
        val empty = store("myself-manager-media-new")
        assertEquals(1, MediaBackup(empty, dir, Duration.ofDays(14)).restore(listOf(key)))
        assertContentEquals(byteArrayOf(1), empty.open(key)!!.open().use { it.readBytes() })
    }

    companion object {
        /** As in platform/docker-compose.yml. */
        const val IMAGE = "pgsty/silo:RELEASE.2026-12-07T07-00-00Z"
    }
}
