package com.myselfmanager.server

import org.slf4j.LoggerFactory
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.Delete
import software.amazon.awssdk.services.s3.model.NoSuchBucketException
import software.amazon.awssdk.services.s3.model.ObjectIdentifier
import software.amazon.awssdk.services.s3.model.S3Exception
import java.net.URI
import java.time.Duration

/**
 * Files in an S3 bucket, one object per file at its [MediaKey.path]: MinIO in the stack, or any
 * S3 there is. Path-style addresses (`<endpoint>/<bucket>/<key>`), as MinIO wants, and checksums
 * only where S3 itself asks for them, so a server other than Amazon's takes every request.
 */
class S3MediaStore(
    endpoint: String,
    region: String,
    accessKey: String,
    secretKey: String,
    private val bucket: String,
) : MediaStore {
    private val log = LoggerFactory.getLogger(S3MediaStore::class.java)

    private val s3: S3Client = S3Client.builder()
        .endpointOverride(URI(endpoint))
        .region(Region.of(region))
        .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
        .forcePathStyle(true)
        .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
        .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
        .httpClient(UrlConnectionHttpClient.builder().connectionTimeout(Duration.ofSeconds(5)).socketTimeout(Duration.ofMinutes(2)).build())
        .build()

    /**
     * The bucket, made when there is none. At start the object store may still be starting: it
     * tries for about [patience], then gives up with the last error.
     */
    fun ensureBucket(patience: Duration = Duration.ofMinutes(2)) {
        val until = System.nanoTime() + patience.toNanos()
        while (true) {
            try {
                try {
                    s3.headBucket { it.bucket(bucket) }
                } catch (e: S3Exception) {
                    if (e !is NoSuchBucketException && e.statusCode() != 404) throw e
                    s3.createBucket { it.bucket(bucket) }
                    log.info("Made the bucket {}", bucket)
                }
                return
            } catch (e: Exception) {
                if (System.nanoTime() > until) throw IllegalStateException("The object store doesn't answer: ${e.message}", e)
                Thread.sleep(2_000)
            }
        }
    }

    override fun put(key: MediaKey, bytes: ByteArray) {
        if (exists(key)) return
        s3.putObject({ it.bucket(bucket).key(key.path).contentLength(bytes.size.toLong()) }, RequestBody.fromBytes(bytes))
    }

    override fun open(key: MediaKey): StoredFile? {
        val size = try {
            s3.headObject { it.bucket(bucket).key(key.path) }.contentLength()
        } catch (e: S3Exception) {
            if (e.statusCode() == 404) return null
            throw e
        }
        return StoredFile(size) { s3.getObject { it.bucket(bucket).key(key.path) } }
    }

    override fun deleteSpace(module: String, spaceId: String) {
        val prefix = "${checkPart(module)}/${checkPart(spaceId)}/"
        // At most 1,000 at a time, as S3 takes them; each page is one batch.
        s3.listObjectsV2Paginator { it.bucket(bucket).prefix(prefix) }.forEach { page ->
            val objects = page.contents().map { ObjectIdentifier.builder().key(it.key()).build() }
            if (objects.isNotEmpty()) {
                // S3 answers 200 even when some stay: each one that did is in the errors.
                val errors = s3.deleteObjects { it.bucket(bucket).delete(Delete.builder().objects(objects).quiet(true).build()) }.errors()
                check(errors.isEmpty()) { "${errors.size} files of $prefix were not deleted: ${errors.first().message()}" }
            }
        }
    }

    override fun keys(): List<MediaKey> =
        s3.listObjectsV2Paginator { it.bucket(bucket) }.contents().mapNotNull { MediaKey.parse(it.key()) }

    private fun exists(key: MediaKey): Boolean = try {
        s3.headObject { it.bucket(bucket).key(key.path) }
        true
    } catch (e: S3Exception) {
        if (e.statusCode() == 404) false else throw e
    }
}
